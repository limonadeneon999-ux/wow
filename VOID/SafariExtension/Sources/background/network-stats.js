/**
 * Network statistics.
 *
 * Safari exposes matched-rule information through getMatchedRules. When it is
 * available, VOID reports what the network engine actually blocked. When it is
 * not, VOID says so instead of inventing numbers.
 */

let ruleHostIndex = null;

/**
 * Build an id → host index from the bundled DNR ruleset so a matched rule can
 * be attributed to a blocked host.
 *
 * @returns {Promise<Map<number, string>>}
 */
export async function loadRuleHostIndex() {
  if (ruleHostIndex) return ruleHostIndex;
  const index = new Map();
  try {
    const url = browser.runtime.getURL('rules/void-dnr.json');
    const response = await fetch(url);
    const rules = await response.json();
    for (const rule of rules) {
      const filter = rule?.condition?.urlFilter || '';
      const match = /^\|\|([a-z0-9.-]+)\^?/i.exec(filter);
      if (match) index.set(rule.id, match[1]);
    }
  } catch {
    // Missing ruleset: network attribution simply stays unavailable.
  }
  ruleHostIndex = index;
  return index;
}

/**
 * Poll matched rules and return per-tab aggregates.
 *
 * @returns {Promise<{supported: boolean, matches: {tabId: number, host: string|null, count: number}[], error?: string}>}
 */
export async function collectMatchedRules() {
  const api = browser.declarativeNetRequest;
  if (!api || typeof api.getMatchedRules !== 'function') {
    return { supported: false, matches: [] };
  }

  try {
    const result = await api.getMatchedRules({});
    const index = await loadRuleHostIndex();
    const byTab = new Map();
    for (const info of result?.rulesMatchedInfo || []) {
      const entry = byTab.get(info.tabId) || { tabId: info.tabId, hosts: new Map(), count: 0 };
      const host = index.get(info.rule?.ruleId) || null;
      if (host) entry.hosts.set(host, (entry.hosts.get(host) || 0) + 1);
      entry.count += 1;
      byTab.set(info.tabId, entry);
    }

    const matches = [];
    for (const entry of byTab.values()) {
      const host = [...entry.hosts.entries()].sort((a, b) => b[1] - a[1])[0]?.[0] ?? null;
      matches.push({ tabId: entry.tabId, host, count: entry.count });
    }
    return { supported: true, matches };
  } catch (error) {
    return { supported: false, matches: [], error: String(error?.message || error) };
  }
}
