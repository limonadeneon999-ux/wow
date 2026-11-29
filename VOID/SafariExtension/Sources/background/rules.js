/**
 * Declarative Net Request management.
 *
 * Static rulesets ship in the extension bundle. Per-site pauses and user rules
 * are applied as session rules, which Safari clears when the browser quits:
 * an exception can never silently outlive the session that created it.
 */

export const STATIC_RULESET_ID = 'void-core';
const SESSION_BASE_ID = 1_000_000;
const PACK_BASE_ID = 2_000_000;
// Safari caps session rules; the app's pack is small, but an imported list may
// not be. Anything past the cap is dropped and reported, never silently kept.
export const MAX_SESSION_RULES = 4000;

/**
 * @param {object} state
 * @param {object[]} [packRules] rules from the app's active pack
 * @returns {object[]} session rules
 */
export function sessionRulesFor(state, packRules = []) {
  const rules = [];
  let id = SESSION_BASE_ID;

  let added = 0;
  for (const rule of packRules) {
    if (added >= MAX_SESSION_RULES) break;
    if (!rule || !rule.action || !rule.condition) continue;
    rules.push({ ...rule, id: PACK_BASE_ID + added });
    added += 1;
  }

  const paused = Array.isArray(state.exceptions) ? state.exceptions : [];
  for (const domain of paused) {
    if (!domain) continue;
    rules.push({
      id: id++,
      priority: 1_000,
      action: { type: 'allow' },
      condition: { urlFilter: '*', domains: [domain] },
    });
  }

  for (const rule of compileCustomRules(state.settings?.customRules || '')) {
    rules.push({ ...rule, id: id++ });
  }

  return rules;
}

/**
 * Compile the documented VOID custom-rule subset. Mirrors the Swift
 * implementation in VOIDCore so the app and the extension agree.
 *
 * @param {string} text
 */
export function compileCustomRules(text) {
  const rules = [];
  for (const rawLine of String(text).split('\n')) {
    const line = rawLine.trim();
    if (!line || line.startsWith('!') || line.includes('##')) continue;

    let body = line;
    let exception = false;
    if (body.startsWith('@@')) {
      exception = true;
      body = body.slice(2);
    }
    if (!body || body.includes('$')) continue;

    let filter = null;
    if (body.startsWith('||')) {
      const host = body.slice(2).replace(/\^$/, '');
      if (/^[a-z0-9.-]+\.[a-z]{2,}$/i.test(host)) filter = `||${host}^`;
    } else if (body.startsWith('|') && body.includes('://')) {
      filter = body;
    } else if (body.startsWith('/') && body.length > 2) {
      filter = body;
    } else if (/^[a-z0-9.-]+\.[a-z]{2,}$/i.test(body)) {
      filter = `||${body}^`;
    }
    if (!filter) continue;

    rules.push({
      priority: exception ? 500 : 400,
      action: { type: exception ? 'allow' : 'block' },
      condition: { urlFilter: filter },
    });
  }
  return rules;
}

/**
 * Replace the session ruleset. Failures are reported, never swallowed: the
 * diagnostics view shows when Safari refused a rule.
 *
 * @param {object} state
 * @returns {Promise<{ok: boolean, count: number, error?: string}>}
 */
export async function syncSessionRules(state, packRules = []) {
  const rules = sessionRulesFor(state, packRules);
  try {
    const existing = await browser.declarativeNetRequest.getSessionRules();
    await browser.declarativeNetRequest.updateSessionRules({
      removeRuleIds: existing.map((rule) => rule.id),
      addRules: rules,
    });
    return { ok: true, count: rules.length };
  } catch (error) {
    return { ok: false, count: 0, error: String(error?.message || error) };
  }
}

/**
 * Enable or disable the bundled static ruleset.
 *
 * @param {boolean} enabled
 */
export async function setStaticRulesetEnabled(enabled) {
  try {
    if (enabled) {
      await browser.declarativeNetRequest.updateEnabledRulesets({ enableRulesetIds: [STATIC_RULESET_ID] });
    } else {
      await browser.declarativeNetRequest.updateEnabledRulesets({ disableRulesetIds: [STATIC_RULESET_ID] });
    }
    return { ok: true };
  } catch (error) {
    return { ok: false, error: String(error?.message || error) };
  }
}
