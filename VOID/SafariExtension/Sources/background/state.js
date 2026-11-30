/**
 * Storage layer for the background service worker.
 *
 * Everything lives in browser.storage.local. There is no remote endpoint, no
 * account and no identifier: the extension cannot leak what it never collects.
 */

import { DEFAULT_SETTINGS } from '../core/constants.js';

const KEY = 'void.state.v1';

export function emptyState() {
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
      lastEventAt: null,
    },
    networkStats: {
      supported: null,
      lastPollAt: null,
      matched: 0,
      activeVersion: null,
      timestamped: null,
      watermarks: {},
    },
    activePackVersion: null,
    lastUpdated: null,
  };
}

export async function loadState() {
  try {
    const stored = await browser.storage.local.get(KEY);
    const value = stored?.[KEY];
    if (!value) return emptyState();
    return mergeState(emptyState(), value);
  } catch {
    return emptyState();
  }
}

export function mergeState(base, stored) {
  return {
    settings: { ...base.settings, ...(stored.settings || {}) },
    exceptions: Array.isArray(stored.exceptions) ? stored.exceptions.filter((d) => typeof d === 'string') : [],
    stats: {
      ...base.stats,
      ...(stored.stats || {}),
      days: { ...(stored.stats?.days || {}) },
      sites: { ...(stored.stats?.sites || {}) },
    },
    networkStats: { ...base.networkStats, ...(stored.networkStats || {}) },
    lastUpdated: stored.lastUpdated ?? null,
  };
}

export async function saveState(state) {
  state.lastUpdated = new Date().toISOString();
  await browser.storage.local.set({ [KEY]: state });
}

/**
 * Fold content-script events into the aggregate.
 *
 * @param {object} state
 * @param {{kind: string, count?: number}[]} events
 * @param {string} domain
 */
export function applyEvents(state, events, domain) {
  const day = new Date().toISOString().slice(0, 10);
  state.stats.days[day] = state.stats.days[day] || { network: 0, cosmetic: 0, heuristic: 0, tracker: 0 };
  const bucket = state.stats.days[day];
  const site = state.stats.sites[domain] || { total: 0, lastSeen: null };

  for (const event of Array.isArray(events) ? events : []) {
    const kind = ['network', 'cosmetic', 'heuristic', 'tracker'].includes(event.kind) ? event.kind : null;
    if (!kind) continue;
    const count = Math.min(Math.max(1, Number(event.count) || 1), 1000);
    state.stats[kind] += count;
    bucket[kind] += count;
    site.total += count;
  }

  site.lastSeen = new Date().toISOString();
  state.stats.sites[domain] = site;
  state.stats.firstEventAt = state.stats.firstEventAt || site.lastSeen;
  state.stats.lastEventAt = site.lastSeen;

  // Keep the site map bounded; the popup only shows the top entries.
  const entries = Object.entries(state.stats.sites);
  if (entries.length > 500) {
    entries.sort((a, b) => b[1].total - a[1].total);
    state.stats.sites = Object.fromEntries(entries.slice(0, 500));
  }

  const cutoff = new Date(Date.now() - 90 * 24 * 3600 * 1000).toISOString().slice(0, 10);
  for (const key of Object.keys(state.stats.days)) {
    if (key < cutoff) delete state.stats.days[key];
  }
}

export function totalBlocked(state) {
  const { stats } = state;
  return stats.network + stats.cosmetic + stats.heuristic + stats.tracker;
}

export function isPaused(state, domain) {
  const host = String(domain || '').toLowerCase();
  return state.exceptions.some((entry) => host === entry || host.endsWith(`.${entry}`));
}
