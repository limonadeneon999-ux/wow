/**
 * Bridge to the containing macOS app.
 *
 * The app is the long-term store for statistics and the place where rule packs
 * are installed. Native messaging is best effort: when the app is not running
 * (or the build is unsigned), the extension keeps working and queues nothing.
 */

import { MESSAGE } from '../core/constants.js';

const APP_IDENTIFIER = 'com.void.adblock';

export async function sendToApp(message) {
  try {
    if (!browser.runtime || typeof browser.runtime.sendNativeMessage !== 'function') {
      return { ok: false, reason: 'unsupported' };
    }
    const reply = await browser.runtime.sendNativeMessage(APP_IDENTIFIER, message);
    return { ok: true, reply };
  } catch (error) {
    return { ok: false, reason: String(error?.message || error) };
  }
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
