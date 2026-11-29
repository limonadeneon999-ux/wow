/**
 * Page controller: wires the cosmetic engine, the heuristic classifier, the
 * cleanup pass and the scan scheduler into one object per frame.
 *
 * Everything here is bounded: the number of elements inspected per mutation
 * batch, the number of sweeps after load, and the rate of scans per second.
 * A page that mutates constantly degrades to "less filtering", never to
 * "browser feels slow".
 */

import { HEURISTIC_THRESHOLDS } from '../core/constants.js';
import { classify } from './classifier.js';
import { applySelectors, ensureStylesheet, hideElement, selectorsForHost, shouldSkip } from './cosmetic.js';
import { cleanupAround } from './cleanup.js';
import { ScanScheduler } from './scheduler.js';

const SWEEP_DELAYS = [600, 2000, 5000, 12000];
const MAX_CHILDREN_PER_CANDIDATE = 12;
const MAX_SCROLL_SWEEPS = 12;

export class VoidEngine {
  /**
   * @param {{
   *   document: Document,
   *   hostname: string,
   *   settings: object,
   *   cosmeticRules?: Array<object>,
   *   customSelectors?: string[],
   *   onEvents?: (events: object[]) => void,
   *   now?: () => number,
   * }} options
   */
  constructor(options) {
    this.document = options.document;
    this.hostname = options.hostname;
    this.settings = options.settings || {};
    this.cosmeticRules = options.cosmeticRules || [];
    this.customSelectors = options.customSelectors || [];
    this.onEvents = options.onEvents || (() => {});
    this.now = options.now || (() => Date.now());

    this.threshold = HEURISTIC_THRESHOLDS[this.settings.aggressiveness] ?? HEURISTIC_THRESHOLDS.balanced;
    this.selectors = [];
    this.seenSelectors = new Set();
    this.pendingEvents = [];
    this.timers = [];
    this.scrollSweeps = 0;
    this.running = false;
    this.counters = { cosmetic: 0, heuristic: 0, collapsed: 0, inspected: 0 };
    this.scheduler = null;
  }

  start() {
    if (this.running) return;
    this.running = true;

    if (this.settings.cosmeticFilteringEnabled !== false) {
      ensureStylesheet(this.document);
      const { selectors } = selectorsForHost(this.cosmeticRules, this.hostname);
      this.selectors = [...selectors, ...this.customSelectors];
      this.applyKnownSelectors(this.document);
    }

    this.scheduler = new ScanScheduler({
      document: this.document,
      onBatch: (nodes) => this.scanBatch(nodes),
      maxNodesPerBatch: 250,
      maxScansPerSecond: 8,
    });
    this.scheduler.start();

    if (this.settings.heuristicDetectionEnabled !== false) {
      this.sweepInitialDocument();
      for (const delay of SWEEP_DELAYS) {
        this.timers.push(setTimeout(() => this.sweepViewport(), delay));
      }
      this.attachScrollListener();
    }

    this.flushEvents();
  }

  stop() {
    this.running = false;
    this.scheduler?.stop();
    this.scheduler = null;
    for (const timer of this.timers) clearTimeout(timer);
    this.timers = [];
    this.document.removeEventListener?.('scroll', this.scrollHandler);
  }

  applyKnownSelectors(root) {
    if (!this.selectors.length) return;
    const { hidden, matchedSelectors } = applySelectors(root, this.selectors, this.seenSelectors);
    if (hidden > 0) {
      this.counters.cosmetic += hidden;
      for (const selector of matchedSelectors) {
        this.queueEvent('cosmetic', 1, `selector:${selector}`);
      }
      if (this.settings.cleanupContainersEnabled !== false) {
        for (const selector of matchedSelectors) {
          let matches = [];
          try {
            matches = root.querySelectorAll(selector);
          } catch {
            continue;
          }
          for (const element of matches) {
            if (element.getAttribute('data-void-hidden') === '1') {
              this.counters.collapsed += cleanupAround(element);
            }
          }
        }
      }
    }
  }

  sweepInitialDocument() {
    const roots = ['body', 'main', 'article'];
    for (const selector of roots) {
      const element = this.document.querySelector(selector);
      if (element) this.scanBatch([element], { deep: true });
    }
  }

  sweepViewport() {
    if (!this.running || this.document.hidden) return;
    this.scanBatch([this.document.body].filter(Boolean), { deep: true });
    this.flushEvents();
  }

  attachScrollListener() {
    const view = this.document.defaultView;
    if (!view) return;
    this.scrollHandler = () => {
      if (this.scrollSweeps >= MAX_SCROLL_SWEEPS) return;
      this.scrollSweeps += 1;
      setTimeout(() => this.sweepViewport(), 250);
    };
    view.addEventListener('scroll', this.scrollHandler, { passive: true });
  }

  /**
   * Inspect a batch of newly added nodes.
   *
   * @param {Element[]} nodes
   * @param {{deep?: boolean}} [options]
   */
  scanBatch(nodes, options = {}) {
    if (!this.running) return;
    if (this.settings.cosmeticFilteringEnabled !== false) {
      for (const node of nodes) this.applyKnownSelectors(node);
    }
    if (this.settings.heuristicDetectionEnabled === false) return;

    let inspected = 0;
    for (const node of nodes) {
      if (!node || node.nodeType !== 1) continue;
      const candidates = options.deep ? this.expandCandidates(node) : [node, ...Array.from(node.children || []).slice(0, MAX_CHILDREN_PER_CANDIDATE)];
      for (const candidate of candidates) {
        if (inspected >= 400) break;
        inspected += 1;
        this.inspect(candidate);
      }
    }
    this.counters.inspected += inspected;
    this.flushEvents();
  }

  expandCandidates(root) {
    const candidates = [root];
    if (!root.querySelectorAll) return candidates;
    // Only walk one level deep for every descendant: enough for injected
    // ad blocks, cheap enough to stay inside the per-batch budget.
    const children = root.querySelectorAll('*');
    const limit = Math.min(children.length, 120);
    for (let i = 0; i < limit; i += 1) candidates.push(children[i]);
    return candidates;
  }

  /**
   * @param {Element} element
   */
  inspect(element) {
    if (!element || element.getAttribute?.('data-void-hidden') === '1') return;
    if (shouldSkip(element)) return;
    if (!isVisibleCandidate(element)) return;

    const verdict = classify(element, this.threshold);
    if (!verdict.hide) return;

    hideElement(element);
    this.counters.heuristic += 1;
    this.queueEvent('heuristic', 1, verdict.reasons.join('+') || 'heuristic');

    if (this.settings.cleanupContainersEnabled !== false) {
      this.counters.collapsed += cleanupAround(element);
    }
  }

  queueEvent(kind, count, reason) {
    this.pendingEvents.push({ kind, count, reason, domain: this.hostname });
    if (this.pendingEvents.length >= 50) this.flushEvents();
  }

  flushEvents() {
    if (!this.pendingEvents.length) return;
    const events = this.pendingEvents;
    this.pendingEvents = [];
    try {
      this.onEvents(events);
    } catch {
      // Reporting must never break filtering.
    }
  }

  updateSettings(settings) {
    const wasHeuristic = this.settings.heuristicDetectionEnabled !== false;
    this.settings = settings;
    this.threshold = HEURISTIC_THRESHOLDS[settings.aggressiveness] ?? HEURISTIC_THRESHOLDS.balanced;

    if (settings.protectionEnabled === false) {
      this.stop();
      return;
    }
    if (!this.running) {
      this.start();
      return;
    }
    if (!wasHeuristic && settings.heuristicDetectionEnabled !== false) {
      this.sweepInitialDocument();
    }
  }

  stats() {
    return { ...this.counters, scheduler: this.scheduler?.stats() ?? null };
  }
}

/**
 * Cheap pre-filter: skip elements that cannot be advertisements because they
 * are empty, invisible, or far too small to render an ad.
 *
 * @param {Element} element
 */
export function isVisibleCandidate(element) {
  const tag = element.tagName;
  if (tag === 'SCRIPT' || tag === 'STYLE' || tag === 'LINK' || tag === 'META' || tag === 'NOSCRIPT') return false;

  const rect = typeof element.getBoundingClientRect === 'function' ? element.getBoundingClientRect() : null;
  if (rect && rect.width === 0 && rect.height === 0) {
    // jsdom and hidden containers both report 0x0. Keep elements that carry an
    // explicit ad identity so tests and pre-layout pages still work.
    const identity = `${element.id || ''} ${typeof element.className === 'string' ? element.className : ''}`;
    if (!/ad|sponsor|promo|banner/i.test(identity)) return false;
  }
  return true;
}
