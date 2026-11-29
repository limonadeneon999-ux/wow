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
 * Apply a selector list to a root node. Returns the number of hidden elements
 * and the selectors that matched, which the caller reports as statistics.
 *
 * @param {ParentNode} root
 * @param {string[]} selectors
 * @param {Set<string>} [seen] selectors already applied in this document
 * @returns {{hidden: number, matchedSelectors: string[]}}
 */
export function applySelectors(root, selectors, seen = new Set()) {
  let hidden = 0;
  const matchedSelectors = [];

  for (const selector of selectors) {
    if (seen.has(selector)) continue;
    let elements;
    try {
      elements = root.querySelectorAll(selector);
    } catch {
      seen.add(selector);
      continue;
    }
    seen.add(selector);

    let matched = false;
    for (const element of elements) {
      if (shouldSkip(element)) continue;
      hideElement(element);
      matched = true;
      hidden += 1;
    }
    if (matched) matchedSelectors.push(selector);
  }

  return { hidden, matchedSelectors };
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
  // An element holding the page's only video player is not an ad slot.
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
