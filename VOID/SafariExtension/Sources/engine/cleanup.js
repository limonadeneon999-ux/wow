/**
 * Container cleanup.
 *
 * After an ad is hidden, its wrapper often keeps its height, leaving a blank
 * gap. This module collapses a wrapper only when it is provably empty: no
 * remaining visible children, no meaningful text, and not a semantic landmark.
 */

import { PROTECTED_TAGS } from '../core/constants.js';

const MAX_LEVELS = 3;
const MIN_MEANINGFUL_TEXT = 40;

/**
 * @param {Element} element  the element that was just hidden
 * @param {{maxLevels?: number}} [options]
 * @returns {number} number of collapsed wrappers
 */
export function cleanupAround(element, options = {}) {
  const maxLevels = options.maxLevels ?? MAX_LEVELS;
  let collapsed = 0;
  let current = element.parentElement;

  for (let level = 0; level < maxLevels && current; level += 1) {
    if (!canCollapse(current)) break;
    if (!isEffectivelyEmpty(current)) break;
    current.setAttribute('data-void-collapsed', '1');
    if (current.style && current.style.setProperty) {
      current.style.setProperty('display', 'none', 'important');
    }
    collapsed += 1;
    current = current.parentElement;
  }

  return collapsed;
}

/**
 * @param {Element} element
 */
export function canCollapse(element) {
  if (!element || !element.tagName) return false;
  if (PROTECTED_TAGS.has(element.tagName)) return false;
  if (element === element.ownerDocument?.documentElement) return false;
  if (element.getAttribute('role') === 'main' || element.getAttribute('role') === 'navigation') return false;
  if (element.hasAttribute && element.hasAttribute('data-void-collapsed')) return false;
  return true;
}

/**
 * True when nothing a reader would miss remains inside the element.
 *
 * @param {Element} element
 */
export function isEffectivelyEmpty(element) {
  const text = (element.textContent || '').replace(/\s+/g, ' ').trim();
  if (text.length >= MIN_MEANINGFUL_TEXT) return false;

  const children = Array.from(element.children || []);
  for (const child of children) {
    if (child.getAttribute && child.getAttribute('data-void-hidden') === '1') continue;
    if (child.getAttribute && child.getAttribute('data-void-collapsed') === '1') continue;
    if (isMeaningful(child)) return false;
  }

  // Interactive controls left behind mean the container is functional.
  if (element.querySelector && element.querySelector('input, textarea, select, button[type="submit"], video, audio')) {
    return false;
  }

  return true;
}

/**
 * @param {Element} element
 */
function isMeaningful(element) {
  const tag = element.tagName;
  if (PROTECTED_TAGS.has(tag)) return true;
  if (tag === 'IMG' || tag === 'VIDEO' || tag === 'IFRAME' || tag === 'CANVAS') return true;
  if (element.querySelector && element.querySelector('img, video, iframe, canvas, form')) return true;
  const text = (element.textContent || '').replace(/\s+/g, ' ').trim();
  return text.length >= MIN_MEANINGFUL_TEXT;
}
