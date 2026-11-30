(() => {
  // VOID/SafariExtension/Sources/core/constants.js
  var MESSAGE = {
    getState: "void:get-state",
    state: "void:state",
    recordEvents: "void:record-events",
    setPaused: "void:set-paused",
    reportIssue: "void:report-issue",
    refreshRules: "void:refresh-rules",
    statsUpdate: "void:stats-update",
    settingsChanged: "void:settings-changed"
  };
  var DEFAULT_SETTINGS = {
    protectionEnabled: true,
    cosmeticFilteringEnabled: true,
    heuristicDetectionEnabled: true,
    cleanupContainersEnabled: true,
    aggressiveness: "balanced",
    hideNotificationBadge: false,
    customRules: "",
    pausedDomains: [],
    networkFilteringEnabled: true
  };

  // VOID/SafariExtension/Sources/background/network-stats.js
  var ruleHostIndex = null;
  async function loadRuleHostIndex() {
    if (ruleHostIndex) return ruleHostIndex;
    const index = /* @__PURE__ */ new Map();
    try {
      const url = browser.runtime.getURL("rules/void-dnr.json");
      const response = await fetch(url);
      const rules = await response.json();
      for (const rule of rules) {
        const filter = rule?.condition?.urlFilter || "";
        const match = /^\|\|([a-z0-9.-]+)\^?/i.exec(filter);
        if (match) index.set(rule.id, match[1]);
      }
    } catch {
    }
    ruleHostIndex = index;
    return index;
  }
  function hostForRule(ruleId) {
    return ruleHostIndex?.get(ruleId) ?? null;
  }
  function entriesOf(result) {
    if (!result) return [];
    if (Array.isArray(result)) return result;
    return result.rulesMatchedInfo || result.matchedRules || [];
  }
  async function readMatchedRules() {
    const api = browser.declarativeNetRequest;
    if (!api || typeof api.getMatchedRules !== "function") {
      return { ok: false, entries: [], error: "getMatchedRules unavailable" };
    }
    try {
      const result = await api.getMatchedRules({});
      return { ok: true, entries: entriesOf(result) };
    } catch (firstError) {
      try {
        const tabs = await browser.tabs.query({});
        const entries = [];
        for (const tab of tabs || []) {
          if (!tab?.id) continue;
          try {
            const result = await api.getMatchedRules({ tabId: tab.id });
            for (const entry of entriesOf(result)) entries.push({ ...entry, tabId: entry.tabId ?? tab.id });
          } catch {
          }
        }
        return { ok: true, entries };
      } catch (secondError) {
        return {
          ok: false,
          entries: [],
          error: String(secondError?.message || firstError?.message || firstError)
        };
      }
    }
  }
  async function collectMatchedRules(watermarks = {}) {
    const read = await readMatchedRules();
    if (!read.ok) return { supported: false, timestamped: false, matches: [], error: read.error };
    await loadRuleHostIndex();
    const byTab = /* @__PURE__ */ new Map();
    let timestamped = 0;
    let untimed = 0;
    for (const info of read.entries) {
      if (!info || typeof info !== "object") continue;
      const tabId = Number(info.tabId);
      if (!Number.isFinite(tabId) || tabId < 0) continue;
      const ruleId = info.rule?.ruleId ?? info.ruleId ?? null;
      const stamp = typeof info.timeStamp === "string" ? info.timeStamp : null;
      const watermark = watermarks[String(tabId)] || null;
      if (stamp) {
        timestamped += 1;
        if (watermark && stamp <= watermark) continue;
      } else {
        untimed += 1;
      }
      const entry = byTab.get(tabId) || { tabId, hosts: /* @__PURE__ */ new Map(), count: 0, latest: null };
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
      matches
    };
  }

  // VOID/SafariExtension/Sources/background/native.js
  var APP_IDENTIFIER = "com.void.adblock";
  var NATIVE_TIMEOUT_MS = 4e3;
  function withTimeout(promise, ms = NATIVE_TIMEOUT_MS) {
    let timer;
    const timeout = new Promise((resolve) => {
      timer = setTimeout(() => resolve({ ok: false, reason: "timeout" }), ms);
    });
    return Promise.race([
      promise.then(
        (value) => ({ ok: true, reply: value }),
        (error) => ({ ok: false, reason: String(error?.message || error) })
      ),
      timeout
    ]).finally(() => clearTimeout(timer));
  }
  async function sendToApp(message) {
    if (!browser.runtime || typeof browser.runtime.sendNativeMessage !== "function") {
      return { ok: false, reason: "unsupported" };
    }
    return withTimeout(browser.runtime.sendNativeMessage(APP_IDENTIFIER, message));
  }
  async function reportEvents(domain, events) {
    if (!events.length) return { ok: false, reason: "empty" };
    return sendToApp({
      action: "recordEvents",
      domain,
      events: events.slice(0, 200)
    });
  }
  async function reportIssue(domain, note) {
    return sendToApp({ action: "reportIssue", domain, note: note || null });
  }
  async function reportActivePack() {
    const result = await sendToApp({ action: "activePack" });
    if (!result.ok || !result.reply?.ok) {
      return { ok: false, reason: result.reason || result.reply?.message || "unavailable" };
    }
    try {
      return {
        ok: true,
        version: result.reply.activeVersion || null,
        dnrRules: JSON.parse(result.reply.dnrRulesJSON || "[]"),
        cosmeticRules: JSON.parse(result.reply.cosmeticRulesJSON || "[]")
      };
    } catch (error) {
      return { ok: false, reason: `malformed pack: ${String(error?.message || error)}` };
    }
  }

  // VOID/SafariExtension/Sources/core/custom-rules.js
  var MAX_SELECTOR_LENGTH = 512;
  function compileCustomRules(text) {
    const dnr = [];
    const cosmetic = [];
    const issues = [];
    const lines = String(text ?? "").split("\n");
    for (let index = 0; index < lines.length; index += 1) {
      const line = lines[index].trim();
      if (!line || line.startsWith("!")) continue;
      if (line.includes("##") || line.includes("#@#")) {
        const parsed2 = parseCosmetic(line);
        if (typeof parsed2 === "string") issues.push({ line: index + 1, message: parsed2 });
        else cosmetic.push(parsed2);
        continue;
      }
      if (line.includes("$")) {
        issues.push({ line: index + 1, message: "rule options ($) are not supported" });
        continue;
      }
      const parsed = parseNetwork(line);
      if (typeof parsed === "string") issues.push({ line: index + 1, message: parsed });
      else dnr.push(parsed);
    }
    return { dnr, cosmetic, issues };
  }
  function parseNetwork(line) {
    let body = line;
    let exception = false;
    if (body.startsWith("@@")) {
      exception = true;
      body = body.slice(2);
    }
    if (!body) return "empty rule";
    let filter = null;
    if (body.startsWith("||")) {
      const host = body.slice(2).replace(/\^$/, "").toLowerCase();
      if (!isHost(host)) return "not a valid host";
      filter = `||${host}^`;
    } else if (body.startsWith("|")) {
      const url = body.slice(1);
      if (!url.includes("://")) return "a | rule needs a full URL";
      filter = `|${url}`;
    } else if (body.startsWith("/")) {
      if (body.length <= 2) return "empty path rule";
      if (body.endsWith("/")) return "regular expressions are not supported";
      filter = body;
    } else if (isHost(body.toLowerCase())) {
      filter = `||${body.toLowerCase()}^`;
    } else if (body.length >= 3 && body.includes(".")) {
      filter = body;
    } else {
      return "unrecognised rule syntax";
    }
    return {
      priority: exception ? 500 : 400,
      action: { type: exception ? "allow" : "block" },
      condition: { urlFilter: filter }
    };
  }
  function parseCosmetic(line) {
    const marker = line.includes("#@#") ? "#@#" : "##";
    const at = line.indexOf(marker);
    if (at === -1) return "not a cosmetic rule";
    const domainPart = line.slice(0, at).trim();
    const selector = line.slice(at + marker.length).trim();
    const exception = marker === "#@#" || domainPart.startsWith("@@");
    if (!selector) return "missing selector";
    if (selector.length > MAX_SELECTOR_LENGTH) return "selector too long";
    if (!isBalancedSelector(selector)) return "unbalanced selector";
    const domains = [];
    const exclude = [];
    const cleaned = domainPart.replace(/^@@/, "");
    for (const entry of cleaned.split(",")) {
      const domain = entry.trim().toLowerCase();
      if (!domain) continue;
      if (domain.startsWith("~")) exclude.push(domain.slice(1));
      else domains.push(domain);
    }
    return { selector, domains, exclude, exception };
  }
  function isHost(value) {
    if (!value || value.length > 253 || !value.includes(".")) return false;
    return /^[a-z0-9.-]+$/.test(value);
  }
  function isBalancedSelector(selector) {
    if (selector.includes("\n")) return false;
    let depth = 0;
    let quote = null;
    for (const character of selector) {
      if (quote) {
        if (character === quote) quote = null;
        continue;
      }
      if (character === '"' || character === "'") quote = character;
      else if (character === "[" || character === "(") depth += 1;
      else if (character === "]" || character === ")") {
        depth -= 1;
        if (depth < 0) return false;
      }
    }
    return depth === 0 && quote === null;
  }

  // VOID/SafariExtension/Sources/background/rules.js
  var STATIC_RULESET_ID = "void-core";
  var SESSION_BASE_ID = 1e6;
  var PACK_BASE_ID = 2e6;
  var MAX_SESSION_RULES = 4e3;
  function sessionRulesFor(state2, packRules2 = []) {
    const rules = [];
    let id = SESSION_BASE_ID;
    let added = 0;
    for (const rule of packRules2) {
      if (added >= MAX_SESSION_RULES) break;
      if (!rule || !rule.action || !rule.condition) continue;
      rules.push({ ...rule, id: PACK_BASE_ID + added });
      added += 1;
    }
    const paused = Array.isArray(state2.exceptions) ? state2.exceptions : [];
    for (const domain of paused) {
      if (!domain) continue;
      rules.push({
        id: id++,
        priority: 1e3,
        action: { type: "allow" },
        condition: { urlFilter: "*", domains: [domain] }
      });
    }
    for (const rule of compileCustomRules(state2.settings?.customRules || "").dnr) {
      rules.push({ ...rule, id: id++ });
    }
    return rules;
  }
  async function syncSessionRules(state2, packRules2 = []) {
    const rules = sessionRulesFor(state2, packRules2);
    try {
      const existing = await browser.declarativeNetRequest.getSessionRules();
      await browser.declarativeNetRequest.updateSessionRules({
        removeRuleIds: existing.map((rule) => rule.id),
        addRules: rules
      });
      return { ok: true, count: rules.length };
    } catch (error) {
      return { ok: false, count: 0, error: String(error?.message || error) };
    }
  }
  async function setStaticRulesetEnabled(enabled) {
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

  // VOID/SafariExtension/Sources/background/state.js
  var KEY = "void.state.v1";
  function emptyState() {
    return {
      settings: { ...DEFAULT_SETTINGS },
      exceptions: [],
      stats: {
        network: 0,
        cosmetic: 0,
        heuristic: 0,
        tracker: 0,
        days: {},
        sites: {},
        firstEventAt: null,
        lastEventAt: null
      },
      networkStats: {
        supported: null,
        lastPollAt: null,
        matched: 0,
        activeVersion: null,
        timestamped: null,
        watermarks: {}
      },
      activePackVersion: null,
      lastUpdated: null
    };
  }
  async function loadState() {
    try {
      const stored = await browser.storage.local.get(KEY);
      const value = stored?.[KEY];
      if (!value) return emptyState();
      return mergeState(emptyState(), value);
    } catch {
      return emptyState();
    }
  }
  function mergeState(base, stored) {
    return {
      settings: { ...base.settings, ...stored.settings || {} },
      exceptions: Array.isArray(stored.exceptions) ? stored.exceptions.filter((d) => typeof d === "string") : [],
      stats: {
        ...base.stats,
        ...stored.stats || {},
        days: { ...stored.stats?.days || {} },
        sites: { ...stored.stats?.sites || {} }
      },
      networkStats: { ...base.networkStats, ...stored.networkStats || {} },
      lastUpdated: stored.lastUpdated ?? null
    };
  }
  async function saveState(state2) {
    state2.lastUpdated = (/* @__PURE__ */ new Date()).toISOString();
    await browser.storage.local.set({ [KEY]: state2 });
  }
  function applyEvents(state2, events, domain) {
    const day = (/* @__PURE__ */ new Date()).toISOString().slice(0, 10);
    state2.stats.days[day] = state2.stats.days[day] || { network: 0, cosmetic: 0, heuristic: 0, tracker: 0 };
    const bucket = state2.stats.days[day];
    const site = state2.stats.sites[domain] || { total: 0, lastSeen: null };
    for (const event of Array.isArray(events) ? events : []) {
      const kind = ["network", "cosmetic", "heuristic", "tracker"].includes(event.kind) ? event.kind : null;
      if (!kind) continue;
      const count = Math.min(Math.max(1, Number(event.count) || 1), 1e3);
      state2.stats[kind] += count;
      bucket[kind] += count;
      site.total += count;
    }
    site.lastSeen = (/* @__PURE__ */ new Date()).toISOString();
    state2.stats.sites[domain] = site;
    state2.stats.firstEventAt = state2.stats.firstEventAt || site.lastSeen;
    state2.stats.lastEventAt = site.lastSeen;
    const entries = Object.entries(state2.stats.sites);
    if (entries.length > 500) {
      entries.sort((a, b) => b[1].total - a[1].total);
      state2.stats.sites = Object.fromEntries(entries.slice(0, 500));
    }
    const cutoff = new Date(Date.now() - 90 * 24 * 3600 * 1e3).toISOString().slice(0, 10);
    for (const key of Object.keys(state2.stats.days)) {
      if (key < cutoff) delete state2.stats.days[key];
    }
  }
  function totalBlocked(state2) {
    const { stats } = state2;
    return stats.network + stats.cosmetic + stats.heuristic + stats.tracker;
  }
  function isPaused(state2, domain) {
    const host = String(domain || "").toLowerCase();
    return state2.exceptions.some((entry) => host === entry || host.endsWith(`.${entry}`));
  }

  // VOID/SafariExtension/Sources/background/service.js
  var ALARM_NAME = "void-maintenance";
  var COSMETIC_CACHE_MS = 60 * 60 * 1e3;
  var state = null;
  var stateReady = null;
  var cosmeticCache = null;
  var cosmeticCacheAt = 0;
  var lastTabCounts = /* @__PURE__ */ new Map();
  var nativeAvailable = null;
  var packRules = [];
  var packCosmeticRules = null;
  async function ensureState() {
    if (state) return state;
    if (!stateReady) {
      stateReady = (async () => {
        state = await loadState();
        await loadActivePack();
        await syncSessionRules(state, packRules);
        await setStaticRulesetEnabled(state.settings.protectionEnabled !== false);
        return state;
      })();
    }
    return stateReady;
  }
  async function persist() {
    await saveState(state);
  }
  async function updateBadge() {
    try {
      if (!browser.action || !browser.action.setBadgeText) return;
      if (state.settings.hideNotificationBadge || state.settings.protectionEnabled === false) {
        await browser.action.setBadgeText({ text: "" });
        return;
      }
      const today = (/* @__PURE__ */ new Date()).toISOString().slice(0, 10);
      const bucket = state.stats.days[today];
      const count = bucket ? bucket.network + bucket.cosmetic + bucket.heuristic + bucket.tracker : 0;
      const text = count === 0 ? "" : count > 9999 ? "9k+" : count > 999 ? `${Math.floor(count / 1e3)}k` : String(count);
      await browser.action.setBadgeText({ text });
      if (browser.action.setBadgeBackgroundColor) {
        await browser.action.setBadgeBackgroundColor({ color: "#111114" });
      }
    } catch {
    }
  }
  async function loadActivePack() {
    const result = await reportActivePack();
    if (!result.ok) {
      packRules = [];
      packCosmeticRules = null;
      return;
    }
    packRules = Array.isArray(result.dnrRules) ? result.dnrRules : [];
    packCosmeticRules = Array.isArray(result.cosmeticRules) ? result.cosmeticRules : null;
    state.networkStats.activeVersion = result.version;
    if (result.version) {
      state.activePackVersion = result.version;
      await persist();
    }
  }
  async function cosmeticRules() {
    if (packCosmeticRules) return packCosmeticRules;
    if (cosmeticCache && Date.now() - cosmeticCacheAt < COSMETIC_CACHE_MS) return cosmeticCache;
    try {
      const response = await fetch(browser.runtime.getURL("rules/void-content-blocker.json"));
      const rules = await response.json();
      cosmeticCache = rules.filter((rule) => rule?.action?.type === "css-display-none");
      cosmeticCacheAt = Date.now();
    } catch {
      cosmeticCache = cosmeticCache || [];
    }
    return cosmeticCache;
  }
  function broadcast(message) {
    browser.tabs.query({}, (tabs) => {
      for (const tab of tabs || []) {
        if (!tab.id) continue;
        browser.tabs.sendMessage(tab.id, message).catch(() => {
        });
      }
    });
  }
  async function handleMessage(message, sender) {
    await ensureState();
    const domain = message?.domain || hostOf(sender?.tab?.url) || hostOf(sender?.url) || "";
    switch (message?.type) {
      case MESSAGE.getState:
        return {
          settings: state.settings,
          paused: domain ? isPaused(state, domain) : false,
          cosmeticRules: await cosmeticRules(),
          totals: {
            blocked: totalBlocked(state),
            network: state.stats.network,
            cosmetic: state.stats.cosmetic,
            heuristic: state.stats.heuristic,
            tracker: state.stats.tracker
          },
          activeVersion: state.networkStats.activeVersion || null
        };
      case MESSAGE.recordEvents: {
        if (!domain) return { ok: false };
        const events = Array.isArray(message.events) ? message.events : [];
        applyEvents(state, events, domain);
        await persist();
        await updateBadge();
        forwardToApp(domain, events);
        return { ok: true, total: totalBlocked(state) };
      }
      case MESSAGE.setPaused: {
        const target = String(message.domain || domain || "").toLowerCase();
        if (!target) return { ok: false };
        const paused = Boolean(message.paused);
        state.exceptions = state.exceptions.filter((entry) => entry !== target);
        if (paused) state.exceptions.push(target);
        const result = await syncSessionRules(state, packRules);
        await persist();
        broadcast({
          type: MESSAGE.state,
          settings: state.settings,
          paused,
          cosmeticRules: await cosmeticRules()
        });
        return { ok: result.ok, paused, error: result.error };
      }
      case MESSAGE.reportIssue: {
        await reportIssue(String(message.domain || domain), message.note);
        return { ok: true };
      }
      case MESSAGE.refreshRules: {
        cosmeticCache = null;
        await loadActivePack();
        await setStaticRulesetEnabled(state.settings.protectionEnabled !== false);
        await syncSessionRules(state, packRules);
        broadcast({ type: MESSAGE.state, settings: state.settings, paused: false, cosmeticRules: await cosmeticRules() });
        return { ok: true };
      }
      case "void:get-stats": {
        return {
          stats: state.stats,
          networkStats: state.networkStats,
          settings: state.settings,
          exceptions: state.exceptions
        };
      }
      case "void:update-settings": {
        state.settings = { ...state.settings, ...message.settings || {} };
        await setStaticRulesetEnabled(state.settings.protectionEnabled !== false);
        await syncSessionRules(state, packRules);
        await persist();
        await updateBadge();
        broadcast({
          type: MESSAGE.settingsChanged,
          settings: state.settings,
          paused: false,
          cosmeticRules: await cosmeticRules()
        });
        return { ok: true };
      }
      case "void:clear-stats": {
        state.stats = { network: 0, cosmetic: 0, heuristic: 0, tracker: 0, days: {}, sites: {}, firstEventAt: null, lastEventAt: null };
        state.networkStats.matched = 0;
        state.networkStats.watermarks = {};
        lastTabCounts = /* @__PURE__ */ new Map();
        await persist();
        await updateBadge();
        return { ok: true };
      }
      case "void:sync-native": {
        const result = await sendToApp({ action: "totals" });
        nativeAvailable = result.ok;
        return result;
      }
      default:
        return { ok: false, reason: "unknown-message" };
    }
  }
  function forwardToApp(domain, events) {
    const sanitized = events.filter((event) => ["network", "cosmetic", "heuristic", "tracker"].includes(event.kind)).map((event) => ({
      kind: event.kind,
      count: Math.min(Math.max(1, Number(event.count) || 1), 1e3),
      domain,
      resourceHost: event.resourceHost || null,
      timestamp: event.timestamp || (/* @__PURE__ */ new Date()).toISOString()
    }));
    reportEvents(domain, sanitized).then((result) => {
      nativeAvailable = result.ok;
    });
  }
  async function pollNetworkStats() {
    await ensureState();
    if (state.settings.protectionEnabled === false || state.settings.networkFilteringEnabled === false) return;
    const watermarks = state.networkStats.watermarks || {};
    const result = await collectMatchedRules(watermarks);
    state.networkStats.supported = result.supported;
    state.networkStats.lastPollAt = (/* @__PURE__ */ new Date()).toISOString();
    state.networkStats.timestamped = result.timestamped;
    if (result.error) state.networkStats.error = result.error;
    if (!result.supported) {
      await persist();
      return;
    }
    let changed = 0;
    let newestHost = null;
    let newestDelta = 0;
    for (const match of result.matches) {
      const delta = result.timestamped ? match.count : Math.max(0, match.count - (lastTabCounts.get(match.tabId) || 0));
      if (!result.timestamped) lastTabCounts.set(match.tabId, match.count);
      if (match.latest) watermarks[String(match.tabId)] = match.latest;
      if (!delta) continue;
      let host = "";
      try {
        const tab = await browser.tabs.get(match.tabId);
        host = hostOf(tab?.url) || "";
      } catch {
        host = "";
      }
      if (!host) host = match.host || "";
      if (!host) continue;
      applyEvents(state, [{ kind: "network", count: delta, resourceHost: match.host }], host);
      state.networkStats.matched += delta;
      changed += delta;
      if (delta > newestDelta) {
        newestDelta = delta;
        newestHost = host;
      }
    }
    state.networkStats.watermarks = watermarks;
    await persist();
    if (changed) {
      await updateBadge();
      if (newestHost) forwardToApp(newestHost, [{ kind: "network", count: newestDelta }]);
    }
  }
  function hostOf(url) {
    try {
      return new URL(url).hostname.toLowerCase();
    } catch {
      return "";
    }
  }
  browser.runtime.onMessage.addListener((message, sender) => {
    if (!message || typeof message !== "object" || typeof message.type !== "string") return void 0;
    if (!message.type.startsWith("void:")) return void 0;
    return handleMessage(message, sender).catch((error) => ({ ok: false, reason: String(error?.message || error) }));
  });
  browser.runtime.onInstalled.addListener(() => {
    ensureState().then(() => updateBadge());
  });
  browser.runtime.onStartup.addListener(() => {
    ensureState().then(() => updateBadge());
  });
  if (browser.alarms) {
    browser.alarms.create(ALARM_NAME, { periodInMinutes: 1 });
    browser.alarms.onAlarm.addListener((alarm) => {
      if (alarm.name !== ALARM_NAME) return;
      return pollNetworkStats().catch(() => {
      });
    });
  }
  if (browser.tabs && browser.tabs.onRemoved) {
    browser.tabs.onRemoved.addListener((tabId) => {
      lastTabCounts.delete(tabId);
      if (state?.networkStats?.watermarks) delete state.networkStats.watermarks[String(tabId)];
    });
  }
  ensureState().then(() => updateBadge());
})();
