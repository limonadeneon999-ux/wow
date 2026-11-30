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
import {
  applySelectors,
  buildSelectorIndex,
  collectIdentity,
  ensureStylesheet,
  hideElement,
  selectorsForHost,
  selectorsMatching,
  shouldSkip,
} from './cosmetic.js';
import { cleanupAround } from './cleanup.js';
import { ScanScheduler } from './scheduler.js';

const SWEEP_DELAYS = [600, 2000, 5000, 12000];
const MAX_CHILDREN_PER_CANDIDATE = 12;
const MAX_SCROLL_SWEEPS = 12;
// A page walk inspects elements in small chunks so a 10 000-node document can
// never block the main thread: 600 nodes or 8 ms per chunk, whichever comes
// first, and 20 000 nodes per walk in total.
const WALK_CHUNK = 600;
const WALK_TIME_BUDGET_MS = 8;
const MAX_WALKED_ELEMENTS = 20000;
// A burst keeps scheduling idle chunks until the document is covered, but never
// spends more than this much wall time on one pass. Progress is memoised, so the
// next sweep resumes where this one stopped instead of starting over.
const MAX_BURST_MS = 4000;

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
    this.selectorIndex = null;
    this.pendingEvents = [];
    this.timers = [];
    this.scrollSweeps = 0;
    this.running = false;
    this.counters = { cosmetic: 0, heuristic: 0, collapsed: 0, inspected: 0 };
    this.scheduler = null;
    // element -> childElementCount when it was last judged. Elements whose
    // subtree has not changed since are skipped, so repeated sweeps cost a
    // WeakMap lookup instead of a full classification.
    this.judged = new WeakMap();
    this.walkChunks = 0;
    this.burstStartedAt = 0;
    this.walker = null;
    this.pendingWalkHandle = null;
  }

  start() {
    if (this.running) return;
    this.running = true;
    this.walkChunks = 0;
    this.walker = null;

    if (this.settings.cosmeticFilteringEnabled !== false) {
      ensureStylesheet(this.document);
      const { selectors } = selectorsForHost(this.cosmeticRules, this.hostname);
      this.selectors = [...new Set([...selectors, ...this.customSelectors])];
      this.selectorIndex = buildSelectorIndex(this.selectors);
      this.applyKnownSelectors(this.document, 20000);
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
    this.walker = null;
    if (this.pendingWalkHandle !== null) {
      const view = this.document.defaultView;
      if (typeof view?.cancelIdleCallback === 'function') view.cancelIdleCallback(this.pendingWalkHandle);
      clearTimeout(this.pendingWalkHandle);
      this.pendingWalkHandle = null;
    }
    this.scheduler?.stop();
    this.scheduler = null;
    for (const timer of this.timers) clearTimeout(timer);
    this.timers = [];
    this.document.removeEventListener?.('scroll', this.scrollHandler);
    this.restore();
  }

  /**
   * Undo every change made to the page.
   *
   * Pausing a site has to mean "this page looks like it would without VOID".
   * Without this, a pause left the ads hidden until the user reloaded, which
   * reads as a broken switch.
   */
  restore() {
    const document = this.document;
    if (!document?.querySelectorAll) return;

    for (const element of document.querySelectorAll('[data-void-hidden="1"]')) {
      element.removeAttribute('data-void-hidden');
      element.style?.removeProperty?.('display');
    }
    for (const element of document.querySelectorAll('[data-void-collapsed="1"]')) {
      element.removeAttribute('data-void-collapsed');
      element.style?.removeProperty?.('display');
    }

    this.judged = new WeakMap();
    this.selectorIndex = null;
  }

  /**
   * Hide everything the compiled selector list matches inside `root`.
   *
   * Runs for the document once, then for every subtree the mutation observer
   * reports. The selector index keeps that affordable: only selectors whose
   * token actually appears in the subtree are executed.
   *
   * @param {ParentNode} root
   * @param {number} [identityLimit]
   */
  applyKnownSelectors(root, identityLimit = 800) {
    if (!this.selectors.length) return;
    if (!this.selectorIndex) this.selectorIndex = buildSelectorIndex(this.selectors);

    const identity = collectIdentity(root, identityLimit);
    const candidates = selectorsMatching(identity, this.selectorIndex);
    if (!candidates.length) return;

    const { hidden, matchedSelectors, hiddenElements } = applySelectors(root, candidates);
    if (!hidden) return;

    this.counters.cosmetic += hidden;
    for (const selector of matchedSelectors) {
      this.queueEvent('cosmetic', 1, `selector:${selector}`);
    }
    if (this.settings.cleanupContainersEnabled !== false) {
      for (const element of hiddenElements) {
        this.counters.collapsed += cleanupAround(element);
      }
    }
  }

  sweepInitialDocument() {
    this.walkPage();
  }

  sweepViewport() {
    if (!this.running || this.document.hidden) return;
    // Each scheduled sweep gets a fresh burst budget and a fresh walk, so
    // content added since the last pass is visited again.
    this.walkChunks = 0;
    this.walker = null;
    this.walkPage();
    this.flushEvents();
  }

  /**
   * Walk the document in bounded chunks.
   *
   * Each call starts a fresh tree walk, but elements already judged with an
   * unchanged subtree are skipped, so successive sweeps only pay for new
   * content. This is what lets an ad that appears 8 000 nodes deep still be
   * inspected without ever doing 8 000 classifications in one task.
   */
  walkPage() {
    if (!this.running) return;
    if (this.settings.heuristicDetectionEnabled === false) return;
    const root = this.document.body || this.document.documentElement;
    if (!root || typeof this.document.createTreeWalker !== 'function') return;

    // Resume the same walk across chunks: re-walking from the root every time
    // would make deep pages quadratic.
    if (!this.walker) {
      this.walker = this.document.createTreeWalker(root, 1 /* NodeFilter.SHOW_ELEMENT */, null);
      this.burstStartedAt = this.clock()();
    }
    const walker = this.walker;
    const clock = this.clock();
    const started = clock();
    let visited = 0;
    let inspected = 0;
    let complete = false;

    while (visited < WALK_CHUNK && visited < MAX_WALKED_ELEMENTS) {
      const node = walker.nextNode();
      if (!node) {
        complete = true;
        break;
      }
      visited += 1;
      if (this.isAlreadyJudged(node)) continue;
      // Mark before inspecting: an element that is skipped (protected tag,
      // invisible, no ad signal) must not be re-examined on every sweep.
      this.judged.set(node, node.childElementCount || 0);
      inspected += 1;
      this.inspect(node);
      if (clock() - started > WALK_TIME_BUDGET_MS) break;
    }

    this.counters.inspected += inspected;
    this.flushEvents();

    if (complete) {
      // The walk reached the end of the document.
      this.walker = null;
      return;
    }

    // The chunk ran out of time before the page was covered: continue in the
    // next idle period so deep content is still filtered, without ever holding
    // the main thread for more than one budget.
    if (this.clock()() - this.burstStartedAt < MAX_BURST_MS) {
      this.scheduleWalkChunk();
    } else {
      this.walker = null;
    }
  }

  scheduleWalkChunk() {
    if (this.pendingWalkHandle) return;
    this.walkChunks += 1;
    const view = this.document.defaultView;
    const run = () => {
      this.pendingWalkHandle = null;
      // A hidden tab does not need filtering: stop the burst and let the next
      // sweep start a new one when the user comes back.
      if (this.running && !this.document.hidden) this.walkPage();
    };
    this.pendingWalkHandle = typeof view?.requestIdleCallback === 'function'
      ? view.requestIdleCallback(run, { timeout: 1000 })
      : setTimeout(run, 32);
  }

  /** High-resolution clock when the page provides one, millisecond otherwise. */
  clock() {
    const perf = this.document.defaultView?.performance;
    return perf && typeof perf.now === 'function' ? () => perf.now() : this.now;
  }

  /**
   * @param {Element} element
   * @returns {boolean} true when the element was judged and has not changed
   */
  isAlreadyJudged(element) {
    const previous = this.judged.get(element);
    if (previous === undefined) return false;
    return previous === (element.childElementCount || 0);
  }

  attachScrollListener() {
    const view = this.document.defaultView;
    if (!view) return;
    this.scrollHandler = () => {
      if (this.scrollSweeps >= MAX_SCROLL_SWEEPS) return;
      this.scrollSweeps += 1;
      setTimeout(() => {
        this.walkChunks = 0;
        this.walker = null;
        this.sweepViewport();
      }, 250);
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
        if (this.isAlreadyJudged(candidate)) continue;
        this.judged.set(candidate, candidate.childElementCount || 0);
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

  /**
   * Replace the user's custom selectors and re-apply them to the document.
   * Called when the user edits custom rules while a page is open.
   *
   * @param {string[]} selectors
   */
  setCustomSelectors(selectors) {
    const next = [...new Set(selectors)];
    const unchanged = next.length === this.customSelectors.length
      && next.every((selector, index) => selector === this.customSelectors[index]);
    if (unchanged) return;
    this.customSelectors = next;
    if (!this.running || this.settings.cosmeticFilteringEnabled === false) return;

    const { selectors: compiled } = selectorsForHost(this.cosmeticRules, this.hostname);
    this.selectors = [...new Set([...compiled, ...next])];
    this.selectorIndex = buildSelectorIndex(this.selectors);
    this.applyKnownSelectors(this.document, 20000);
    this.flushEvents();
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
    // explicit ad identity so tests and pre-layout pages still work. Whole
    // tokens only: "header", "shadow" and "loading" are not ad identities.
    if (!hasAdIdentity(element)) return false;
  }
  return true;
}

const AD_IDENTITY_TOKENS = new Set([
  'ad', 'ads', 'adv', 'advert', 'adverts', 'advertisement', 'advertising',
  'adslot', 'adunit', 'adsbygoogle', 'sponsor', 'sponsored', 'promo',
  'promotion', 'promoted', 'banner', 'dfp', 'gpt', 'taboola', 'outbrain',
]);

/**
 * True when the element's id, class list or ad-specific data attributes name
 * an advertising construct. Used only as a pre-filter for 0x0 elements.
 *
 * @param {Element} element
 */
export function hasAdIdentity(element) {
  const parts = `${element.id || ''} ${typeof element.className === 'string' ? element.className : ''}`
    .toLowerCase()
    .split(/[\s_:]+/)
    .filter(Boolean);
  for (const part of parts) {
    if (AD_IDENTITY_TOKENS.has(part)) return true;
    for (const segment of part.split('-')) {
      if (segment && AD_IDENTITY_TOKENS.has(segment)) return true;
    }
  }
  if (typeof element.hasAttribute === 'function') {
    if (element.hasAttribute('data-ad') || element.hasAttribute('data-ad-slot') || element.hasAttribute('data-ad-unit')) {
      return true;
    }
  }
  return false;
}
