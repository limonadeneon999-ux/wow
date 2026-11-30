/**
 * Content script entry point.
 *
 * Runs at document_start in every frame. It asks the background service worker
 * for the current state (settings, per-site pause, compiled cosmetic rules),
 * then starts the engine. If the extension is paused or disabled, it does
 * nothing at all: no observer, no timers.
 */

import { MESSAGE } from './core/constants.js';
import { selectorsForCustomRules } from './core/custom-rules.js';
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
    customSelectors: selectorsForCustomRules(settings?.customRules || '', hostname()),
    onEvents: enqueue,
  });
  engine.start();
}

function stopEngine() {
  if (!engine) return;
  engine.stop();
  engine = null;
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
      if (engine) {
        engine.updateSettings(settings);
        engine.setCustomSelectors(selectorsForCustomRules(settings?.customRules || '', hostname()));
      }
      else startEngine();
    }
  }

  if (message.type === 'void:ping') {
    return Promise.resolve({ ok: true, running: Boolean(engine), stats: engine?.stats() ?? null });
  }

  return undefined;
});

// A batch can still be queued when the user navigates away or hides the tab.
// Without these two hooks the last second of activity is lost on every page.
document.addEventListener('visibilitychange', () => {
  if (document.hidden) flushEvents();
});

window.addEventListener('pagehide', flushEvents, { capture: true });

initialise().catch(() => {
  // A failure here must never surface to the page.
});
