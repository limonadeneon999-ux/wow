/**
 * Content script entry point.
 *
 * Runs at document_start in every frame. It asks the background service worker
 * for the current state (settings, per-site pause, compiled cosmetic rules),
 * then starts the engine. If the extension is paused or disabled, it does
 * nothing at all: no observer, no timers.
 */

import { MESSAGE } from './core/constants.js';
import { VoidEngine } from './engine/controller.js';

const BATCH_INTERVAL_MS = 1500;

let engine = null;
let settings = null;
let paused = false;
let outbox = [];
let flushTimer = null;
let cosmeticRules = [];

function hostname() {
  return location.hostname.toLowerCase();
}

function send(message) {
  try {
    return browser.runtime.sendMessage(message);
  } catch {
    return Promise.resolve(null);
  }
}

function flushEvents() {
  if (!outbox.length) return;
  const events = outbox;
  outbox = [];
  send({
    type: MESSAGE.recordEvents,
    domain: hostname(),
    events: events.map((event) => ({
      kind: event.kind,
      count: event.count,
      resourceHost: null,
      reason: event.reason,
      timestamp: new Date().toISOString(),
    })),
  });
}

function enqueue(events) {
  outbox.push(...events);
  if (outbox.length > 200) outbox = outbox.slice(-200);
  if (flushTimer) return;
  flushTimer = setTimeout(() => {
    flushTimer = null;
    flushEvents();
  }, BATCH_INTERVAL_MS);
}

function startEngine() {
  if (engine) return;
  engine = new VoidEngine({
    document,
    hostname: hostname(),
    settings,
    cosmeticRules,
    customSelectors: parseCustomSelectors(settings?.customRules || ''),
    onEvents: enqueue,
  });
  engine.start();
}

function stopEngine() {
  if (!engine) return;
  engine.stop();
  engine = null;
}

function parseCustomSelectors(text) {
  const selectors = [];
  for (const rawLine of text.split('\n')) {
    const line = rawLine.trim();
    if (!line || line.startsWith('!') || line.startsWith('||') || line.startsWith('@@') || line.startsWith('/')) continue;
    const index = line.indexOf('##');
    if (index === -1) continue;
    const domainPart = line.slice(0, index).trim();
    const selector = line.slice(index + 2).trim();
    if (!selector) continue;
    if (domainPart) {
      const domains = domainPart.split(',').map((entry) => entry.trim().replace(/^~/, '')).filter(Boolean);
      if (!domains.some((domain) => hostname() === domain || hostname().endsWith(`.${domain}`))) continue;
    }
    selectors.push(selector);
  }
  return selectors;
}

async function initialise() {
  const state = await send({ type: MESSAGE.getState, domain: hostname() });
  settings = state?.settings ?? null;
  paused = Boolean(state?.paused);
  cosmeticRules = state?.cosmeticRules ?? [];

  if (!settings || settings.protectionEnabled === false || paused) return;
  if (settings.cosmeticFilteringEnabled === false && settings.heuristicDetectionEnabled === false) return;
  startEngine();
}

browser.runtime.onMessage.addListener((message) => {
  if (!message || typeof message !== 'object') return undefined;

  if (message.type === MESSAGE.settingsChanged || message.type === MESSAGE.state) {
    settings = message.settings ?? settings;
    paused = Boolean(message.paused);
    cosmeticRules = message.cosmeticRules ?? cosmeticRules;
    if (paused || settings?.protectionEnabled === false) {
      stopEngine();
    } else {
      if (engine) engine.updateSettings(settings);
      else startEngine();
    }
  }

  if (message.type === 'void:ping') {
    return Promise.resolve({ ok: true, running: Boolean(engine), stats: engine?.stats() ?? null });
  }

  return undefined;
});

document.addEventListener('visibilitychange', () => {
  if (document.hidden) flushEvents();
});

window.addEventListener('pagehide', flushEvents, { capture: true });

initialise().catch(() => {
  // A failure here must never surface to the page.
});
