/**
 * Background service worker.
 *
 * Responsibilities:
 *  - own the persisted state (settings, exceptions, statistics),
 *  - keep DNR session rules in sync with that state,
 *  - answer content scripts with the rules and settings they need,
 *  - attribute network blocks reported by Safari to the right site,
 *  - forward aggregates to the macOS app.
 *
 * It never reads page content and never contacts a network endpoint.
 */

import { MESSAGE } from '../core/constants.js';
import { collectMatchedRules } from './network-stats.js';
import { reportActivePack, reportEvents, reportIssue, sendToApp } from './native.js';
import { setStaticRulesetEnabled, syncSessionRules } from './rules.js';
import {
  applyEvents,
  isPaused,
  loadState,
  saveState,
  totalBlocked,
} from './state.js';

const ALARM_NAME = 'void-maintenance';
const COSMETIC_CACHE_MS = 60 * 60 * 1000;

let state = null;
let stateReady = null;
let cosmeticCache = null;
let cosmeticCacheAt = 0;
let lastTabCounts = new Map();
let nativeAvailable = null;
let packRules = [];
let packCosmeticRules = null;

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
      await browser.action.setBadgeText({ text: '' });
      return;
    }
    const today = new Date().toISOString().slice(0, 10);
    const bucket = state.stats.days[today];
    const count = bucket ? bucket.network + bucket.cosmetic + bucket.heuristic + bucket.tracker : 0;
    const text = count === 0 ? '' : count > 9999 ? '9k+' : count > 999 ? `${Math.floor(count / 1000)}k` : String(count);
    await browser.action.setBadgeText({ text });
    if (browser.action.setBadgeBackgroundColor) {
      await browser.action.setBadgeBackgroundColor({ color: '#111114' });
    }
  } catch {
    // Badge support differs between Safari versions.
  }
}

/**
 * Adopt the app's active rule pack when the app answers.
 *
 * The bundled static ruleset stays enabled as a baseline, so a missing app
 * (first launch, unsigned build, app not running) never leaves the user
 * unprotected.
 */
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

/**
 * Load css-display-none rules once per hour.
 *
 * @returns {Promise<Array<object>>}
 */
async function cosmeticRules() {
  if (packCosmeticRules) return packCosmeticRules;
  if (cosmeticCache && Date.now() - cosmeticCacheAt < COSMETIC_CACHE_MS) return cosmeticCache;
  try {
    const response = await fetch(browser.runtime.getURL('rules/void-content-blocker.json'));
    const rules = await response.json();
    cosmeticCache = rules.filter((rule) => rule?.action?.type === 'css-display-none');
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
      browser.tabs.sendMessage(tab.id, message).catch(() => {});
    }
  });
}

async function handleMessage(message, sender) {
  await ensureState();
  const domain = message?.domain || hostOf(sender?.tab?.url) || hostOf(sender?.url) || '';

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
          tracker: state.stats.tracker,
        },
        activeVersion: state.networkStats.activeVersion || null,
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
      const target = String(message.domain || domain || '').toLowerCase();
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
        cosmeticRules: await cosmeticRules(),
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

    case 'void:get-stats': {
      return {
        stats: state.stats,
        networkStats: state.networkStats,
        settings: state.settings,
        exceptions: state.exceptions,
      };
    }

    case 'void:update-settings': {
      state.settings = { ...state.settings, ...(message.settings || {}) };
      await setStaticRulesetEnabled(state.settings.protectionEnabled !== false);
      await syncSessionRules(state, packRules);
      await persist();
      await updateBadge();
      broadcast({
        type: MESSAGE.settingsChanged,
        settings: state.settings,
        paused: false,
        cosmeticRules: await cosmeticRules(),
      });
      return { ok: true };
    }

    case 'void:clear-stats': {
      state.stats = { network: 0, cosmetic: 0, heuristic: 0, tracker: 0, days: {}, sites: {}, firstEventAt: null, lastEventAt: null };
      state.networkStats.matched = 0;
      state.networkStats.watermarks = {};
      lastTabCounts = new Map();
      await persist();
      await updateBadge();
      return { ok: true };
    }

    case 'void:sync-native': {
      const result = await sendToApp({ action: 'totals' });
      nativeAvailable = result.ok;
      return result;
    }

    default:
      return { ok: false, reason: 'unknown-message' };
  }
}

function forwardToApp(domain, events) {
  const sanitized = events
    .filter((event) => ['network', 'cosmetic', 'heuristic', 'tracker'].includes(event.kind))
    .map((event) => ({
      kind: event.kind,
      count: Math.min(Math.max(1, Number(event.count) || 1), 1000),
      domain,
      resourceHost: event.resourceHost || null,
      timestamp: event.timestamp || new Date().toISOString(),
    }));
  reportEvents(domain, sanitized).then((result) => {
    nativeAvailable = result.ok;
  });
}

/**
 * Attribute DNR matches to sites.
 *
 * Timestamped entries are filtered against a persisted per-tab watermark, so a
 * service-worker restart cannot re-count history. Versions that return entries
 * without timestamps fall back to cumulative deltas for the lifetime of the
 * worker.
 */
async function pollNetworkStats() {
  await ensureState();
  if (state.settings.protectionEnabled === false || state.settings.networkFilteringEnabled === false) return;

  const watermarks = state.networkStats.watermarks || {};
  const result = await collectMatchedRules(watermarks);
  state.networkStats.supported = result.supported;
  state.networkStats.lastPollAt = new Date().toISOString();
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
    const delta = result.timestamped
      ? match.count
      : Math.max(0, match.count - (lastTabCounts.get(match.tabId) || 0));
    if (!result.timestamped) lastTabCounts.set(match.tabId, match.count);
    if (match.latest) watermarks[String(match.tabId)] = match.latest;
    if (!delta) continue;

    // Attribute to the page, not to the ad network: "top sites" must mean
    // "sites you visit", and a blocked host is not a site you visited.
    let host = '';
    try {
      const tab = await browser.tabs.get(match.tabId);
      host = hostOf(tab?.url) || '';
    } catch {
      host = '';
    }
    if (!host) host = match.host || '';
    if (!host) continue;

    applyEvents(state, [{ kind: 'network', count: delta, resourceHost: match.host }], host);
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
    if (newestHost) forwardToApp(newestHost, [{ kind: 'network', count: newestDelta }]);
  }
}

function hostOf(url) {
  try {
    return new URL(url).hostname.toLowerCase();
  } catch {
    return '';
  }
}

browser.runtime.onMessage.addListener((message, sender) => {
  if (!message || typeof message !== 'object' || typeof message.type !== 'string') return undefined;
  if (!message.type.startsWith('void:')) return undefined;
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
    return pollNetworkStats().catch(() => {});
  });
}

if (browser.tabs && browser.tabs.onRemoved) {
  browser.tabs.onRemoved.addListener((tabId) => {
    lastTabCounts.delete(tabId);
    if (state?.networkStats?.watermarks) delete state.networkStats.watermarks[String(tabId)];
  });
}

ensureState().then(() => updateBadge());
