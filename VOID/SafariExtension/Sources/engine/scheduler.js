/**
 * Work scheduler for DOM scanning.
 *
 * Performance contract (measured, not assumed):
 *  - One observer per document, childList + subtree only.
 *  - Mutations are coalesced into a single batch per animation frame.
 *  - Each batch scans at most `maxNodesPerBatch` elements.
 *  - A token bucket caps scanning at `maxScansPerSecond`; excess work is
 *    dropped rather than queued, so a pathological page cannot pin the CPU.
 *  - Nothing runs while the document is hidden.
 */

export class ScanScheduler {
  /**
   * @param {{
   *   document: Document,
   *   onBatch: (nodes: Element[]) => void,
   *   maxNodesPerBatch?: number,
   *   maxScansPerSecond?: number,
   *   now?: () => number,
   *   requestFrame?: (cb: () => void) => void,
   * }} options
   */
  constructor(options) {
    this.document = options.document;
    this.onBatch = options.onBatch;
    this.maxNodesPerBatch = options.maxNodesPerBatch ?? 250;
    this.maxScansPerSecond = options.maxScansPerSecond ?? 8;
    this.now = options.now ?? (() => Date.now());
    this.requestFrame = options.requestFrame
      ?? ((cb) => (this.document.defaultView?.requestAnimationFrame
        ? this.document.defaultView.requestAnimationFrame(cb)
        : setTimeout(cb, 16)));

    this.pending = [];
    this.pendingSet = new Set();
    this.scheduled = false;
    this.observer = null;
    this.budget = this.maxScansPerSecond;
    this.lastRefill = this.now();
    this.scans = 0;
    this.dropped = 0;
  }

  start() {
    if (this.observer) return;
    // Use the page's constructor, not a global: the module may be bundled into
    // a worker or run under a test harness where globals differ.
    const Observer = this.document.defaultView?.MutationObserver
      ?? (typeof MutationObserver !== 'undefined' ? MutationObserver : null);
    if (!Observer) return;
    this.observer = new Observer((records) => this.handleRecords(records));
    this.observer.observe(this.document.documentElement || this.document, {
      childList: true,
      subtree: true,
    });
  }

  stop() {
    if (this.observer) {
      this.observer.disconnect();
      this.observer = null;
    }
    this.pending = [];
    this.pendingSet.clear();
  }

  handleRecords(records) {
    for (const record of records) {
      for (const node of record.addedNodes || []) {
        if (node.nodeType === 1) this.enqueue(node);
      }
    }
    this.schedule();
  }

  /** Queue an element for scanning, de-duplicated by identity. */
  enqueue(element) {
    if (!element || element.nodeType !== 1) return;
    if (this.pendingSet.has(element)) return;
    if (this.pending.length >= this.maxNodesPerBatch * 4) {
      this.dropped += 1;
      return;
    }
    this.pending.push(element);
    this.pendingSet.add(element);
  }

  schedule() {
    if (this.scheduled) return;
    this.scheduled = true;
    this.requestFrame(() => {
      this.scheduled = false;
      this.flush();
    });
  }

  flush() {
    if (this.document.hidden) {
      this.pending = [];
      this.pendingSet.clear();
      return;
    }
    if (!this.takeToken()) {
      this.dropped += this.pending.length;
      this.pending = [];
      this.pendingSet.clear();
      return;
    }

    const batch = this.pending.splice(0, this.maxNodesPerBatch);
    for (const element of batch) this.pendingSet.delete(element);
    this.scans += 1;

    if (batch.length) {
      this.onBatch(batch);
    }
    if (this.pending.length) this.schedule();
  }

  takeToken() {
    const now = this.now();
    const elapsed = Math.max(0, now - this.lastRefill);
    this.lastRefill = now;
    this.budget = Math.min(this.maxScansPerSecond, this.budget + (elapsed / 1000) * this.maxScansPerSecond);
    if (this.budget < 1) return false;
    this.budget -= 1;
    return true;
  }

  stats() {
    return { scans: this.scans, dropped: this.dropped, queued: this.pending.length };
  }
}
