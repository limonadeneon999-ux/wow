/**
 * Cosmetic filtering engine.
 *
 * Applies selector lists from the compiled filter pack plus the user's custom
 * selectors, and hides matches. Hiding is reversible: VOID sets a data
 * attribute and a stylesheet rule rather than deleting nodes, unless the
 * cleanup engine proves a container is empty.
 */

import { PROTECTED_TAGS } from '../core/constants.js';

const STYLE_ID = 'void-cosmetic-style';

/**
 * @param {Document} document
 */
export function ensureStylesheet(document) {
  if (document.getElementById(STYLE_ID)) return;
  const style = document.createElement('style');
  style.id = STYLE_ID;
  style.textContent = `
    [data-void-hidden="1"] {
      display: none !important;
      visibility: hidden !important;
      pointer-events: none !important;
    }
    [data-void-collapsed="1"] {
      display: none !important;
      margin: 0 !important;
      padding: 0 !important;
      border: 0 !important;
      min-height: 0 !important;
    }
  `;
  (document.head || document.documentElement).appendChild(style);
}

/**
 * Parse a compiled cosmetic ruleset into selectors usable on this page.
 *
 * @param {Array<{trigger: object, action: object}>} rules
 * @param {string} hostname
 * @returns {{selectors: string[], excluded: string[]}}
 */
export function selectorsForHost(rules, hostname) {
  const selectors = [];
  const excluded = [];
  if (!Array.isArray(rules)) return { selectors, excluded };

  for (const rule of rules) {
    if (!rule || !rule.action || rule.action.type !== 'css-display-none') continue;
    const selector = rule.action.selector;
    if (!selector) continue;
    const ifDomain = rule.trigger?.['if-domain'] ?? rule.trigger?.ifDomain;
    const unlessDomain = rule.trigger?.['unless-domain'] ?? rule.trigger?.unlessDomain;
    if (Array.isArray(ifDomain) && !ifDomain.some((domain) => matchDomain(hostname, domain))) continue;
    if (Array.isArray(unlessDomain) && unlessDomain.some((domain) => matchDomain(hostname, domain))) continue;
    selectors.push(selector);
  }

  return { selectors, excluded };
}

/**
 * Safari content blocker domains use a leading "*" ("*example.com").
 *
 * @param {string} hostname
 * @param {string} pattern
 */
export function matchDomain(hostname, pattern) {
  const domain = String(pattern).toLowerCase().replace(/^\*/, '');
  const host = hostname.toLowerCase();
  return host === domain || host.endsWith(`.${domain}`);
}

/**
 * Index selectors by a token that must appear in an element for the selector to
 * have any chance of matching.
 *
 * Applying 150+ selectors to every mutation batch with querySelectorAll is too
 * expensive, so VOID first collects the identity of a subtree once (id, class,
 * attribute names) and only runs the selectors whose token is present. A
 * selector without a usable token is "generic" and always runs.
 *
 * @param {string[]} selectors
 */
export function buildSelectorIndex(selectors) {
  const byHint = new Map();
  const generic = [];
  for (const selector of selectors) {
    const hint = hintOf(selector);
    if (!hint) {
      generic.push(selector);
      continue;
    }
    const list = byHint.get(hint);
    if (list) list.push(selector);
    else byHint.set(hint, [selector]);
  }
  return { byHint, generic };
}

/**
 * First class, id or attribute name in a selector, lowercased.
 *
 * @param {string} selector
 */
export function hintOf(selector) {
  const match = /[.#]([A-Za-z0-9_-]+)|\[\s*([A-Za-z0-9_-]+)/.exec(String(selector));
  if (!match) return null;
  return (match[1] || match[2] || '').toLowerCase() || null;
}

/**
 * Concatenate the identity of a subtree: ids, class names and attribute names.
 * Bounded so a pathological subtree cannot stall the caller.
 *
 * @param {Element} root
 * @param {number} [limit]
 */
export function collectIdentity(root, limit = 4000) {
  let text = '';
  let visited = 0;
  const pending = [];
  if (root && root.nodeType === 1) {
    pending.push(root);
  } else if (root?.children) {
    // Document and DocumentFragment are not elements but their children are.
    for (const child of root.children) pending.push(child);
  }
  while (pending.length && visited < limit) {
    const element = pending.pop();
    if (!element || element.nodeType !== 1) continue;
    visited += 1;
    text += ` ${element.id || ''} ${typeof element.className === 'string' ? element.className : ''}`;
    if (typeof element.getAttributeNames === 'function') {
      for (const name of element.getAttributeNames()) text += ` ${name}`;
    }
    const children = element.children;
    if (children) {
      for (let i = children.length - 1; i >= 0; i -= 1) pending.push(children[i]);
    }
  }
  return text.toLowerCase();
}

/**
 * Selectors worth running against a subtree, given its identity.
 *
 * @param {string} identity
 * @param {{byHint: Map<string, string[]>, generic: string[]}} index
 * @returns {string[]}
 */
export function selectorsMatching(identity, index) {
  const result = index.generic.slice();
  for (const [hint, selectors] of index.byHint) {
    if (identity.includes(hint)) result.push(...selectors);
  }
  return result;
}

/**
 * Apply a selector list to a root node. Returns the number of hidden elements,
 * the selectors that matched and the elements that were hidden, so the caller
 * can run cleanup without querying the document a second time.
 *
 * @param {ParentNode} root
 * @param {string[]} selectors
 * @returns {{hidden: number, matchedSelectors: string[], hiddenElements: Element[]}}
 */
export function applySelectors(root, selectors) {
  let hidden = 0;
  const matchedSelectors = [];
  const hiddenElements = [];

  for (const selector of selectors) {
    let elements;
    try {
      elements = root.querySelectorAll(selector);
    } catch {
      continue;
    }

    let matched = false;
    // querySelectorAll never matches the root itself, but a node inserted by a
    // mutation record is often the element the selector targets.
    if (root.nodeType === 1 && typeof root.matches === 'function' && root.matches(selector)) {
      if (!shouldSkip(root) && root.getAttribute('data-void-hidden') !== '1') {
        hideElement(root);
        hiddenElements.push(root);
        hidden += 1;
        matched = true;
      }
    }
    for (const element of elements) {
      if (shouldSkip(element)) continue;
      if (element.getAttribute('data-void-hidden') === '1') continue;
      hideElement(element);
      hiddenElements.push(element);
      matched = true;
      hidden += 1;
    }
    if (matched) matchedSelectors.push(selector);
  }

  return { hidden, matchedSelectors, hiddenElements };
}

/**
 * Never hide structural or interactive elements, even if a list says so.
 *
 * @param {Element} element
 */
export function shouldSkip(element) {
  if (!element || !element.tagName) return true;
  if (PROTECTED_TAGS.has(element.tagName)) return true;
  if (element.tagName === 'IFRAME') {
    const src = element.getAttribute('src') || '';
    if (!src) return true;
  }
  if (element.getAttribute('role') === 'main' || element.getAttribute('role') === 'navigation') return true;
  // An element holding a video or audio player is not an ad slot: hiding it
  // would remove playback, and the network engine already blocks its ads.
  if (element.querySelector('video, audio')) return true;
  return false;
}

/**
 * @param {Element} element
 */
export function hideElement(element) {
  element.setAttribute('data-void-hidden', '1');
  if (element.style && element.style.setProperty) {
    element.style.setProperty('display', 'none', 'important');
  }
}
