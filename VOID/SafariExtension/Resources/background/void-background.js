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
  async function collectMatchedRules() {
    const api = browser.declarativeNetRequest;
    if (!api || typeof api.getMatchedRules !== "function") {
      return { supported: false, matches: [] };
    }
    try {
      const result = await api.getMatchedRules({});
      const index = await loadRuleHostIndex();
      const byTab = /* @__PURE__ */ new Map();
      for (const info of result?.rulesMatchedInfo || []) {
        const entry = byTab.get(info.tabId) || { tabId: info.tabId, hosts: /* @__PURE__ */ new Map(), count: 0 };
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
    for (const rule of compileCustomRules(state2.settings?.customRules || "")) {
      rules.push({ ...rule, id: id++ });
    }
    return rules;
  }
  function compileCustomRules(text) {
    const rules = [];
    for (const rawLine of String(text).split("\n")) {
      const line = rawLine.trim();
      if (!line || line.startsWith("!") || line.includes("##")) continue;
      let body = line;
      let exception = false;
      if (body.startsWith("@@")) {
        exception = true;
        body = body.slice(2);
      }
      if (!body || body.includes("$")) continue;
      let filter = null;
      if (body.startsWith("||")) {
        const host = body.slice(2).replace(/\^$/, "");
        if (/^[a-z0-9.-]+\.[a-z]{2,}$/i.test(host)) filter = `||${host}^`;
      } else if (body.startsWith("|") && body.includes("://")) {
        filter = body;
      } else if (body.startsWith("/") && body.length > 2) {
        filter = body;
      } else if (/^[a-z0-9.-]+\.[a-z]{2,}$/i.test(body)) {
        filter = `||${body}^`;
      }
      if (!filter) continue;
      rules.push({
        priority: exception ? 500 : 400,
        action: { type: exception ? "allow" : "block" },
        condition: { urlFilter: filter }
      });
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
      networkStats: { supported: null, lastPollAt: null, matched: 0, activeVersion: null },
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
    const result = await collectMatchedRules();
    state.networkStats.supported = result.supported;
    state.networkStats.lastPollAt = (/* @__PURE__ */ new Date()).toISOString();
    if (result.error) state.networkStats.error = result.error;
    if (!result.supported) {
      await persist();
      return;
    }
    let changed = false;
    for (const match of result.matches) {
      const previous = lastTabCounts.get(match.tabId) || 0;
      const delta = Math.max(0, match.count - previous);
      lastTabCounts.set(match.tabId, match.count);
      if (!delta) continue;
      let host = match.host;
      if (!host) {
        try {
          const tab = await browser.tabs.get(match.tabId);
          host = hostOf(tab?.url) || "";
        } catch {
          host = "";
        }
      }
      if (!host) continue;
      applyEvents(state, [{ kind: "network", count: delta }], host);
      state.networkStats.matched += delta;
      changed = true;
    }
    if (changed) {
      await persist();
      await updateBadge();
      const domain = [...state.stats.sites.entries()].sort((a, b) => (b[1].lastSeen || "").localeCompare(a[1].lastSeen || ""))[0]?.[0];
      if (domain) forwardToApp(domain, [{ kind: "network", count: 1 }]);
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
      pollNetworkStats().catch(() => {
      });
    });
  }
  if (browser.tabs && browser.tabs.onRemoved) {
    browser.tabs.onRemoved.addListener((tabId) => lastTabCounts.delete(tabId));
  }
  ensureState().then(() => updateBadge());
})();
