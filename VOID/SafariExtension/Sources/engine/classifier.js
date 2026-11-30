/**
 * Element scoring engine.
 *
 * The classifier answers one question: "is this element an advertisement, and
 * how sure am I?" It returns a score in [0, 1] plus the reasons behind it, so
 * every decision VOID makes is explainable in the app's diagnostics view.
 *
 * Design rules:
 *  - Pure function of the element: no globals, no timers, no I/O.
 *  - Positive and negative signals both count; real content wins ties.
 *  - A single weak signal is never enough. Only known ad hosts and data-ad
 *    attributes act as hard markers.
 */

import {
  AD_HOSTS,
  AD_PATH_PATTERNS,
  AD_TOKENS,
  CONTENT_TOKENS,
  SPONSORED_TEXT,
} from '../core/constants.js';

const MAX_TEXT_LENGTH_FOR_AD = 400;
const MIN_TEXT_LENGTH_FOR_CONTENT = 600;
// Read one character past the "long text" threshold so both text signals can be
// decided without materialising the text of a whole container.
const TEXT_SCAN_LIMIT = MIN_TEXT_LENGTH_FOR_CONTENT + 1;
const MAX_SCANNED_CHILDREN = 12;

/**
 * Tokens that name an advertising construct explicitly. A match is strong
 * evidence on its own; generic words such as "sponsor" are weaker because
 * editorial content uses them too.
 */
const STRONG_AD_TOKENS = new Set([
  'advertisement', 'adsbygoogle', 'ad-slot', 'ad_slot', 'adslot', 'adunit',
  'ad-unit', 'adcontainer', 'ad-container', 'ad-wrapper', 'adwrapper',
  'ad-banner', 'adbanner', 'ad-leaderboard', 'ad-rectangle', 'ad-skyscraper',
  'ad-placeholder', 'dfp-ad', 'gpt-ad', 'div-gpt-ad', 'adzone', 'ad-zone',
  'adserver', 'taboola', 'outbrain', 'zergnet', 'revcontent', 'native-ad',
  'partner-content', 'paid-content',
]);

/**
 * @typedef {Object} Score
 * @property {number} score
 * @property {string[]} reasons
 * @property {boolean} hardMarker
 */

/**
 * @param {Element} element
 * @returns {Score}
 */
export function scoreElement(element) {
  if (!element || !element.tagName) return { score: 0, reasons: ['no-element'], hardMarker: false };

  const reasons = [];
  let score = 0;
  let negative = 0;
  let hardMarker = false;

  const tokens = new Set(identityTokens(element));
  const tag = element.tagName.toLowerCase();

  const adToken = AD_TOKENS.find((token) => tokens.has(token) || tokens.has(token.replace(/-/g, '')));
  if (adToken) {
    score += STRONG_AD_TOKENS.has(adToken) ? 0.7 : 0.45;
    reasons.push(`token:${adToken}`);
  }

  if (hasAdDataAttribute(element)) {
    score += 0.55;
    hardMarker = true;
    reasons.push('data-ad-attribute');
  }

  if (tag === 'iframe') {
    const src = element.getAttribute('src') || '';
    const host = hostOf(src);
    if (host && AD_HOSTS.some((ad) => host === ad || host.endsWith(`.${ad}`))) {
      score += 0.75;
      hardMarker = true;
      reasons.push(`iframe-host:${host}`);
    } else if (AD_PATH_PATTERNS.some((path) => src.includes(path))) {
      score += 0.55;
      reasons.push('iframe-path');
    }
  }

  if (tag === 'img') {
    const src = element.getAttribute('src') || '';
    const width = Number(element.getAttribute('width'));
    const height = Number(element.getAttribute('height'));
    if ((width === 1 && height === 1) || /(^|\/)(1x1|pixel|beacon|track|spacer|clear)\.(gif|png|jpe?g)/i.test(src)) {
      score += 0.85;
      hardMarker = true;
      reasons.push('pixel-pattern');
    }
  }

  const inlineStyle = (element.getAttribute('style') || '').toLowerCase();
  if (/position\s*:\s*(fixed|sticky)/.test(inlineStyle)) {
    score += 0.1;
    reasons.push('positioned-overlay');
  }
  if (tokens.has('sticky') || tokens.has('floating') || tokens.has('fixed')) {
    score += 0.08;
    reasons.push('floating-token');
  }

  const label = `${element.getAttribute('aria-label') || ''} ${element.getAttribute('title') || ''}`.toLowerCase();
  if (label.trim() && SPONSORED_TEXT.some((word) => label.includes(word))) {
    score += 0.4;
    reasons.push('aria-label-sponsored');
  }

  const text = boundedText(element, TEXT_SCAN_LIMIT);
  if (text.length > 0 && text.length < MAX_TEXT_LENGTH_FOR_AD) {
    const lowered = text.text.toLowerCase();
    if (SPONSORED_TEXT.some((word) => lowered.startsWith(word) || lowered.includes(`${word}:`))) {
      score += 0.25;
      reasons.push('sponsored-text');
    }
  }

  // Subtree queries only run when the element already carries ad evidence: an
  // element that cannot reach the threshold is not worth scanning, and this is
  // what keeps the pass linear on deep pages.
  if (score > 0 && (element.childElementCount || 0) <= MAX_SCANNED_CHILDREN) {
    const links = element.querySelectorAll('a[href]').length;
    const images = element.querySelectorAll('img').length;
    if (images === 1 && links === 1 && text.length < 80) {
      score += 0.08;
      reasons.push('single-image-link');
    }
  }
  if (parentHasAdToken(element)) {
    score += 0.2;
    reasons.push('ad-parent');
  }

  if (CONTENT_TOKENS.some((token) => tokens.has(token))) {
    negative += 0.25;
    reasons.push('content-token');
  }
  if (text.length > MIN_TEXT_LENGTH_FOR_CONTENT) {
    negative += 0.3;
    reasons.push('long-text');
  }
  if (score > 0 && element.querySelector('article, main, video[controls], form')) {
    negative += 0.35;
    reasons.push('contains-primary-content');
  }
  if (['main', 'article', 'nav', 'header', 'footer'].includes(tag)) {
    negative += 0.5;
    reasons.push('semantic-tag');
  }
  if (score > 0 && element.querySelector('input, textarea, select')) {
    negative += 0.15;
    reasons.push('contains-form-controls');
  }

  const finalScore = Math.max(0, Math.min(1, score - negative));
  return {
    score: Number(finalScore.toFixed(3)),
    reasons,
    hardMarker: hardMarker && negative < 0.5,
  };
}

/**
 * Decide whether an element should be hidden.
 *
 * @param {Element} element
 * @param {number} threshold
 * @returns {{hide: boolean, score: number, reasons: string[], hardMarker: boolean}}
 */
export function classify(element, threshold) {
  const result = scoreElement(element);
  const hide = result.hardMarker ? result.score >= 0.5 : result.score >= threshold;
  return { ...result, hide };
}

export function identityTokens(element) {
  let parts = `${element.id || ''} ${typeof element.className === 'string' ? element.className : ''}`;

  const attributes = typeof element.getAttributeNames === 'function' ? element.getAttributeNames() : [];
  for (const attribute of attributes) {
    if (attribute.startsWith('data-') && attribute !== 'data-testid') {
      parts += ` ${attribute.slice(5)}`;
    }
  }

  const tokens = parts.toLowerCase().split(/[\s_:]+/).filter(Boolean);
  // Class names are often compound ("ad-banner"): index both the whole token
  // and its hyphenated segments so either spelling can match.
  for (const token of [...tokens]) {
    if (token.includes('-')) {
      for (const segment of token.split('-')) {
        if (segment) tokens.push(segment);
      }
    }
  }
  return tokens;
}

function hasAdDataAttribute(element) {
  if (typeof element.hasAttribute !== 'function') return false;
  return [
    'data-ad',
    'data-ads',
    'data-ad-slot',
    'data-ad-client',
    'data-ad-unit',
    'data-ad-unit-path',
    'data-advertisement',
    'data-adzone',
    'data-google-query-id',
    'data-ad-region',
    'data-ad-position',
  ].some((attribute) => element.hasAttribute(attribute));
}

function parentHasAdToken(element) {
  const parent = element.parentElement;
  if (!parent) return false;
  const tokens = new Set(identityTokens(parent));
  return AD_TOKENS.some((token) => tokens.has(token));
}

/**
 * Read at most `limit` characters of text from a subtree.
 *
 * `element.textContent` allocates the whole text of a container, which is the
 * most expensive part of classifying a large wrapper. Walking text nodes stops
 * as soon as the answer is known.
 *
 * @param {Element} element
 * @param {number} limit
 * @returns {{text: string, length: number}}
 */
export function boundedText(element, limit = TEXT_SCAN_LIMIT) {
  const document = element.ownerDocument;
  if (!document || typeof document.createTreeWalker !== 'function') {
    const fallback = element.textContent || '';
    return { text: fallback.slice(0, limit), length: fallback.length };
  }

  const walker = document.createTreeWalker(element, 4 /* NodeFilter.SHOW_TEXT */, null);
  let collected = '';
  let length = 0;
  let node = walker.nextNode();
  while (node) {
    const value = node.nodeValue;
    if (value) {
      length += value.length;
      if (collected.length < limit) collected += value;
      if (length > limit) break;
    }
    node = walker.nextNode();
  }

  return { text: collected.slice(0, limit).replace(/\s+/g, ' ').trim(), length };
}

function hostOf(url) {
  try {
    return new URL(url, 'https://placeholder.invalid').hostname.toLowerCase();
  } catch {
    return '';
  }
}
