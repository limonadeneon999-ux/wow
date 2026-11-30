import assert from 'node:assert/strict';
import { withTimeout } from '../../../SafariExtension/Sources/background/native.js';
import { readFile } from 'node:fs/promises';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { after, before, test } from 'node:test';

const here = path.dirname(fileURLToPath(import.meta.url));
const resources = path.join(here, '../../../SafariExtension/Resources');

/**
 * Minimal stand-in for the Safari `browser` object. It is deliberately small:
 * only the surface the service worker touches, with the same shapes Safari uses
 * (callbacks for tabs.query, promises elsewhere).
 */
function createBrowser() {
  const store = new Map();
  const calls = {
    sessionRules: [],
    rulesets: [],
    badge: [],
    messages: [],
    native: [],
    listeners: [],
    alarmListeners: [],
    matchedRules: [],
  };

  const browser = {
    storage: {
      local: {
        async get(key) {
          if (typeof key === 'string') return { [key]: store.get(key) };
          return Object.fromEntries(store);
        },
        async set(values) {
          for (const [key, value] of Object.entries(values)) store.set(key, value);
        },
      },
    },
    runtime: {
      onMessage: { addListener: (listener) => calls.listeners.push(listener) },
      onInstalled: { addListener: () => {} },
      onStartup: { addListener: () => {} },
      getURL: (relative) => `void-extension://${relative}`,
      sendNativeMessage: async (app, message) => {
        calls.native.push(message);
        if (message.action === 'activePack') return { ok: true, ...packReply() };
        return { ok: true };
      },
    },
    tabs: {
      query: (info, callback) => {
        const tabs = [{ id: 1, url: 'https://news.example/article' }];
        if (typeof callback === 'function') {
          callback(tabs);
          return undefined;
        }
        return Promise.resolve(tabs);
      },
      get: async (id) => ({ id, url: 'https://news.example/article' }),
      sendMessage: async () => ({ ok: true }),
      onRemoved: { addListener: () => {} },
    },
    action: {
      setBadgeText: async (options) => calls.badge.push(options.text),
      setBadgeBackgroundColor: async () => {},
    },
    alarms: {
      create: () => {},
      onAlarm: { addListener: (listener) => calls.alarmListeners.push(listener) },
    },
    declarativeNetRequest: {
      getSessionRules: async () => calls.sessionRules.at(-1)?.addRules ?? [],
      updateSessionRules: async (options) => {
        calls.sessionRules.push(options);
      },
      updateEnabledRulesets: async (options) => {
        calls.rulesets.push(options);
      },
      getMatchedRules: async () => ({ rulesMatchedInfo: calls.matchedRules }),
    },
  };

  return { browser, calls, store };
}

let send;
let calls;
let store;
// The app is optional: these tests run with it answering, and one test proves
// the extension keeps working when it does not.
let appAvailable = true;

function packReply() {
  if (!appAvailable) return { ok: false, message: 'no active rule pack' };
  return {
    ok: true,
    activeVersion: 'pack-7',
    dnrRulesJSON: JSON.stringify([
      { id: 1, priority: 10, action: { type: 'block' }, condition: { urlFilter: '||ads.pack.test^' } },
      { id: 2, priority: 10, action: { type: 'block' }, condition: { urlFilter: '||tracker.pack.test^' } },
    ]),
    cosmeticRulesJSON: JSON.stringify([
      { trigger: { 'url-filter': '.*' }, action: { type: 'css-display-none', selector: '.pack-ad' } },
    ]),
  };
}

before(async () => {
  const harness = createBrowser();
  calls = harness.calls;
  store = harness.store;
  globalThis.browser = harness.browser;
  globalThis.fetch = async (url) => {
    const relative = String(url).replace('void-extension://', '');
    const body = await readFile(path.join(resources, relative), 'utf8');
    return { ok: true, async json() { return JSON.parse(body); } };
  };

  // The module registers its listener at import time, so the stub must exist
  // first; the captured listener is then driven exactly as Safari would.
  await import('../../../SafariExtension/Sources/background/service.js');

  send = async (message, sender = { tab: { url: 'https://news.example/article' } }) => {
    for (const listener of calls.listeners) {
      const result = listener(message, sender);
      if (result !== undefined) return await result;
    }
    return undefined;
  };
});

after(() => {
  delete globalThis.browser;
  delete globalThis.fetch;
});

test('service worker answers state requests with real rule data', async () => {
  assert.ok(calls.listeners.length > 0, 'service registered a message listener');
  const state = await send({ type: 'void:get-state', domain: 'news.example' });
  assert.equal(state.paused, false);
  assert.equal(state.settings.protectionEnabled, true);
  assert.ok(Array.isArray(state.cosmeticRules));
  assert.ok(state.cosmeticRules.length > 0, 'compiled cosmetic rules are served');
  assert.equal(state.totals.blocked, 0);
  assert.ok(state.activeVersion === null || typeof state.activeVersion === 'string');
});

test('pausing a site writes the exception and syncs session rules', async () => {
  const reply = await send({ type: 'void:set-paused', domain: 'news.example', paused: true });
  assert.equal(reply.ok, true);
  assert.equal(reply.paused, true);

  const persisted = store.get('void:state') ?? store.get('void-state') ?? [...store.values()][0];
  const json = JSON.stringify(persisted);
  assert.match(json, /news\.example/);

  const session = calls.sessionRules.at(-1);
  assert.ok(session, 'session rules were updated');
  const allowRule = session.addRules.find((rule) => rule.action.type === 'allow');
  assert.deepEqual(allowRule.condition.domains, ['news.example']);
});

test('recorded events are aggregated and forwarded to the app', async () => {
  const reply = await send({
    type: 'void:record-events',
    domain: 'news.example',
    events: [
      { kind: 'network', count: 3 },
      { kind: 'cosmetic', count: 1 },
      { kind: 'telemetry', count: 99 },
    ],
  });
  assert.equal(reply.ok, true);
  assert.equal(reply.total, 4, 'unknown kinds are ignored');

  const stats = await send({ type: 'void:get-stats' });
  assert.equal(stats.stats.network, 3);
  assert.equal(stats.stats.cosmetic, 1);
  assert.ok(stats.stats.sites['news.example'].total >= 4);

  const forwarded = calls.native.at(-1);
  assert.equal(forwarded.action, 'recordEvents');
  assert.equal(forwarded.domain, 'news.example');
  assert.ok(forwarded.events.every((event) => event.kind !== 'telemetry'));
});

test('the app active pack replaces the bundled rules in the session ruleset', async () => {
  const session = calls.sessionRules.at(-1);
  const packIds = session.addRules.filter((rule) => rule.id >= 2_000_000).map((rule) => rule.id);
  assert.deepEqual(packIds, [2_000_000, 2_000_001]);
  assert.equal(session.addRules.some((rule) => rule.condition.urlFilter === '||ads.pack.test^'), true);

  const state = await send({ type: 'void:get-state', domain: 'news.example' });
  assert.equal(state.activeVersion, 'pack-7');
  assert.deepEqual(
    state.cosmeticRules.map((rule) => rule.action.selector),
    ['.pack-ad'],
    'cosmetic rules come from the app pack, not the bundled file'
  );
});

test('without the app the bundled static ruleset still protects', async () => {
  appAvailable = false;
  const reply = await send({ type: 'void:refresh-rules' });
  assert.equal(reply.ok, true);
  const session = calls.sessionRules.at(-1);
  assert.equal(session.addRules.some((rule) => rule.id >= 2_000_000), false);
  const state = await send({ type: 'void:get-state', domain: 'news.example' });
  assert.ok(state.cosmeticRules.length > 0, 'bundled cosmetic rules are used as fallback');
  appAvailable = true;
});

test('a wedged app cannot block the bridge', async () => {
  const started = Date.now();
  const result = await withTimeout(new Promise(() => {}), 20);
  assert.equal(result.ok, false);
  assert.equal(result.reason, 'timeout');
  assert.ok(Date.now() - started < 500, 'the timeout wins over a promise that never settles');
});

test('network matches are attributed, persisted and never counted twice', async () => {
  await send({ type: 'void:clear-stats' });
  calls.matchedRules = [
    { tabId: 1, rule: { ruleId: 1 }, timeStamp: '2026-11-30T10:00:00.000Z' },
    { tabId: 1, rule: { ruleId: 1 }, timeStamp: '2026-11-30T10:00:01.000Z' },
    { tabId: 1, rule: { ruleId: 2 }, timeStamp: '2026-11-30T10:00:02.000Z' },
  ];

  const poll = calls.alarmListeners[0];
  assert.ok(poll, 'the maintenance alarm is registered');
  await poll({ name: 'void-maintenance' });

  const afterFirst = await send({ type: 'void:get-stats' });
  assert.equal(afterFirst.stats.network, 3, 'three matches counted');
  assert.equal(afterFirst.networkStats.supported, true);
  assert.equal(afterFirst.networkStats.timestamped, true);
  assert.equal(afterFirst.networkStats.watermarks['1'], '2026-11-30T10:00:02.000Z');

  // The same entries come back on the next poll: nothing may be re-counted.
  await poll({ name: 'void-maintenance' });
  const afterSecond = await send({ type: 'void:get-stats' });
  assert.equal(afterSecond.stats.network, 3, 'watermark prevents double counting');

  // One new match is counted exactly once.
  calls.matchedRules = [
    ...calls.matchedRules,
    { tabId: 1, rule: { ruleId: 1 }, timeStamp: '2026-11-30T10:05:00.000Z' },
  ];
  await poll({ name: 'void-maintenance' });
  const afterThird = await send({ type: 'void:get-stats' });
  assert.equal(afterThird.stats.network, 4);
  assert.equal(afterThird.stats.sites['news.example'].total, 4, 'attributed to the tab host');

  const persisted = store.get('void.state.v1');
  assert.equal(persisted.stats.network, 4, 'statistics reach storage, not just memory');
});

test('without timestamps the poll falls back to per-tab deltas', async () => {
  await send({ type: 'void:clear-stats' });
  calls.matchedRules = [
    { tabId: 1, rule: { ruleId: 1 } },
    { tabId: 1, rule: { ruleId: 1 } },
  ];
  const poll = calls.alarmListeners[0];
  await poll({ name: 'void-maintenance' });
  const first = await send({ type: 'void:get-stats' });
  assert.equal(first.networkStats.timestamped, false);

  const before = first.stats.network;
  await poll({ name: 'void-maintenance' });
  const second = await send({ type: 'void:get-stats' });
  assert.equal(second.stats.network, before, 'unchanged cumulative count adds nothing');
});

test('unknown messages are rejected without throwing', async () => {
  const reply = await send({ type: 'void:definitely-not-a-message' });
  assert.deepEqual(reply, { ok: false, reason: 'unknown-message' });
});

test('non-void messages are ignored', async () => {
  const reply = await send({ type: 'some-other-extension' });
  assert.equal(reply, undefined);
});

test('clearing statistics resets counters and the badge', async () => {
  const reply = await send({ type: 'void:clear-stats' });
  assert.equal(reply.ok, true);
  const stats = await send({ type: 'void:get-stats' });
  assert.equal(stats.stats.network, 0);
  assert.equal(stats.stats.cosmetic, 0);
  assert.equal(calls.badge.at(-1), '');
});

test('settings updates reach the DNR rulesets', async () => {
  const reply = await send({ type: 'void:update-settings', settings: { protectionEnabled: false } });
  assert.equal(reply.ok, true);
  const last = calls.rulesets.at(-1);
  assert.equal(last.disableRulesetIds.includes('void-core'), true);
  await send({ type: 'void:update-settings', settings: { protectionEnabled: true } });
  assert.equal(calls.rulesets.at(-1).enableRulesetIds.includes('void-core'), true);
});
