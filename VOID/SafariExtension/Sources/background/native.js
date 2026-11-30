/**
 * Bridge to the containing macOS app.
 *
 * The app is the long-term store for statistics and the place where rule packs
 * are installed. Native messaging is best effort: when the app is not running
 * (or the build is unsigned), the extension keeps working and queues nothing.
 */

import { MESSAGE } from '../core/constants.js';

const APP_IDENTIFIER = 'com.void.adblock';
// A wedged app must never wedge the service worker: startup awaits this bridge.
export const NATIVE_TIMEOUT_MS = 4000;

export function withTimeout(promise, ms = NATIVE_TIMEOUT_MS) {
  let timer;
  const timeout = new Promise((resolve) => {
    timer = setTimeout(() => resolve({ ok: false, reason: 'timeout' }), ms);
  });
  return Promise.race([
    promise.then(
      (value) => ({ ok: true, reply: value }),
      (error) => ({ ok: false, reason: String(error?.message || error) })
    ),
    timeout,
  ]).finally(() => clearTimeout(timer));
}

export async function sendToApp(message) {
  if (!browser.runtime || typeof browser.runtime.sendNativeMessage !== 'function') {
    return { ok: false, reason: 'unsupported' };
  }
  return withTimeout(browser.runtime.sendNativeMessage(APP_IDENTIFIER, message));
}

/**
 * Report aggregate events to the app. Only hosts, kinds and counts are sent.
 *
 * @param {string} domain
 * @param {{kind: string, count: number, resourceHost: string|null}[]} events
 */
export async function reportEvents(domain, events) {
  if (!events.length) return { ok: false, reason: 'empty' };
  return sendToApp({
    action: 'recordEvents',
    domain,
    events: events.slice(0, 200),
  });
}

export async function reportIssue(domain, note) {
  return sendToApp({ action: 'reportIssue', domain, note: note || null });
}

export async function requestStatus(domain) {
  return sendToApp({ action: 'siteStatus', domain });
}

/**
 * Ask the app for the rules of the pack it currently has active.
 *
 * The extension ships a static ruleset so filtering works before the app has
 * ever run, but once the app is there its active pack wins: that is what makes
 * importing, activating and rolling back a pack take effect in Safari.
 *
 * @returns {Promise<{ok: boolean, version?: string, dnrRules?: object[], cosmeticRules?: object[], reason?: string}>}
 */
export async function reportActivePack() {
  const result = await sendToApp({ action: 'activePack' });
  if (!result.ok || !result.reply?.ok) {
    return { ok: false, reason: result.reason || result.reply?.message || 'unavailable' };
  }
  try {
    return {
      ok: true,
      version: result.reply.activeVersion || null,
      dnrRules: JSON.parse(result.reply.dnrRulesJSON || '[]'),
      cosmeticRules: JSON.parse(result.reply.cosmeticRulesJSON || '[]'),
    };
  } catch (error) {
    return { ok: false, reason: `malformed pack: ${String(error?.message || error)}` };
  }
}

export { MESSAGE };
