/**
 * Network statistics.
 *
 * Safari exposes matched-rule information through getMatchedRules. When it is
 * available, VOID reports what the network engine actually blocked. When it is
 * not, VOID says so instead of inventing numbers.
 *
 * Counting strategy:
 *  - Matched entries carry a timestamp. A per-tab watermark (persisted by the
 *    caller) means a service-worker restart cannot re-count history.
 *  - If a Safari version returns entries without timestamps, the caller falls
 *    back to cumulative deltas per tab, which is the best that data allows.
 */

let ruleHostIndex = null;

/**
 * Build an id → host index from a DNR ruleset so a matched rule can be
 * attributed to a blocked host.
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

/** @param {number} ruleId */
export function hostForRule(ruleId) {
  return ruleHostIndex?.get(ruleId) ?? null;
}

function entriesOf(result) {
  if (!result) return [];
  if (Array.isArray(result)) return result;
  return result.rulesMatchedInfo || result.matchedRules || [];
}

/**
 * Read the raw matched-rule list, tolerating both call shapes Safari has used.
 *
 * @returns {Promise<{ok: boolean, entries: object[], error?: string}>}
 */
async function readMatchedRules() {
  const api = browser.declarativeNetRequest;
  if (!api || typeof api.getMatchedRules !== 'function') {
    return { ok: false, entries: [], error: 'getMatchedRules unavailable' };
  }

  try {
    const result = await api.getMatchedRules({});
    return { ok: true, entries: entriesOf(result) };
  } catch (firstError) {
    // Some builds only accept a per-tab query.
    try {
      const tabs = await browser.tabs.query({});
      const entries = [];
      for (const tab of tabs || []) {
        if (!tab?.id) continue;
        try {
          const result = await api.getMatchedRules({ tabId: tab.id });
          for (const entry of entriesOf(result)) entries.push({ ...entry, tabId: entry.tabId ?? tab.id });
        } catch {
          // A single tab failing must not hide the others.
        }
      }
      return { ok: true, entries };
    } catch (secondError) {
      return {
        ok: false,
        entries: [],
        error: String(secondError?.message || firstError?.message || firstError),
      };
    }
  }
}

/**
 * Poll matched rules and return per-tab aggregates, already filtered against the
 * caller's watermarks.
 *
 * @param {Record<string, string>} [watermarks] tab id → ISO timestamp already counted
 * @returns {Promise<{
 *   supported: boolean,
 *   timestamped: boolean,
 *   matches: {tabId: number, host: string|null, count: number, latest: string|null}[],
 *   error?: string,
 * }>}
 */
export async function collectMatchedRules(watermarks = {}) {
  const read = await readMatchedRules();
  if (!read.ok) return { supported: false, timestamped: false, matches: [], error: read.error };

  await loadRuleHostIndex();

  const byTab = new Map();
  let timestamped = 0;
  let untimed = 0;

  for (const info of read.entries) {
    if (!info || typeof info !== 'object') continue;
    const tabId = Number(info.tabId);
    if (!Number.isFinite(tabId) || tabId < 0) continue;

    const ruleId = info.rule?.ruleId ?? info.ruleId ?? null;
    const stamp = typeof info.timeStamp === 'string' ? info.timeStamp : null;
    const watermark = watermarks[String(tabId)] || null;

    if (stamp) {
      timestamped += 1;
      if (watermark && stamp <= watermark) continue;
    } else {
      untimed += 1;
    }

    const entry = byTab.get(tabId) || { tabId, hosts: new Map(), count: 0, latest: null };
    const host = ruleId === null ? null : hostForRule(ruleId);
    if (host) entry.hosts.set(host, (entry.hosts.get(host) || 0) + 1);
    entry.count += 1;
    if (stamp && (!entry.latest || stamp > entry.latest)) entry.latest = stamp;
    byTab.set(tabId, entry);
  }

  const matches = [];
  for (const entry of byTab.values()) {
    const host = [...entry.hosts.entries()].sort((a, b) => b[1] - a[1])[0]?.[0] ?? null;
    matches.push({ tabId: entry.tabId, host, count: entry.count, latest: entry.latest });
  }

  return {
    supported: true,
    timestamped: timestamped > 0 && untimed === 0,
    matches,
  };
}

/** Test hook: forget the cached rule index. */
export function resetRuleHostIndex() {
  ruleHostIndex = null;
}
