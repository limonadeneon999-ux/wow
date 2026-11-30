import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { test } from 'node:test';

import {
  applyEvents,
  emptyState,
  isPaused,
  mergeState,
  totalBlocked,
} from '../../../SafariExtension/Sources/background/state.js';
import { compileCustomRules } from '../../../SafariExtension/Sources/core/custom-rules.js';
import { sessionRulesFor, STATIC_RULESET_ID } from '../../../SafariExtension/Sources/background/rules.js';

const here = path.dirname(fileURLToPath(import.meta.url));

test('events are aggregated by day, kind and site', () => {
  const state = emptyState();
  applyEvents(state, [{ kind: 'network', count: 4 }, { kind: 'cosmetic', count: 1 }], 'news.example');
  applyEvents(state, [{ kind: 'heuristic', count: 2 }], 'video.example');

  assert.equal(state.stats.network, 4);
  assert.equal(state.stats.cosmetic, 1);
  assert.equal(state.stats.heuristic, 2);
  assert.equal(totalBlocked(state), 7);
  assert.equal(state.stats.sites['news.example'].total, 5);
  assert.equal(state.stats.sites['video.example'].total, 2);
  assert.equal(Object.keys(state.stats.days).length, 1);
});

test('unknown kinds are rejected and absurd counts are clamped', () => {
  const state = emptyState();
  applyEvents(state, [{ kind: 'telemetry', count: 5 }, { kind: 'network', count: 99999 }], 'a.example');
  assert.equal(state.stats.network, 1000);
  assert.equal(totalBlocked(state), 1000);
});

test('pausing a site matches its subdomains', () => {
  const state = emptyState();
  state.exceptions = ['example.com'];
  assert.equal(isPaused(state, 'example.com'), true);
  assert.equal(isPaused(state, 'www.example.com'), true);
  assert.equal(isPaused(state, 'notexample.com'), false);
});

test('stored state merges without losing defaults', () => {
  const merged = mergeState(emptyState(), { settings: { aggressiveness: 'strict' } });
  assert.equal(merged.settings.aggressiveness, 'strict');
  assert.equal(merged.settings.protectionEnabled, true);
  assert.deepEqual(merged.exceptions, []);
});

test('custom rules compile to block, allow and cosmetic rules', () => {
  const { dnr, cosmetic, issues } = compileCustomRules(
    '||ads.example.com^\n@@||cdn.example.com^\nexample.com##.ad\nexample.com\nbogus line\n'
  );
  assert.equal(dnr.length, 3);
  assert.deepEqual(dnr[0], { priority: 400, action: { type: 'block' }, condition: { urlFilter: '||ads.example.com^' } });
  assert.equal(dnr[1].action.type, 'allow');
  assert.equal(dnr[2].condition.urlFilter, '||example.com^');

  assert.deepEqual(cosmetic, [{ selector: '.ad', domains: ['example.com'], exclude: [], exception: false }]);
  assert.equal(issues.length, 1, 'the bogus line is reported, not silently dropped');
  assert.equal(issues[0].line, 5);
});

test('session rules carry pauses and custom rules with unique ids', () => {
  const state = emptyState();
  state.exceptions = ['news.example', 'video.example'];
  state.settings.customRules = '||ads.example.com^';
  const rules = sessionRulesFor(state);

  assert.equal(rules.length, 3);
  assert.equal(new Set(rules.map((rule) => rule.id)).size, 3);
  const allow = rules.find((rule) => rule.action.type === 'allow');
  assert.deepEqual(allow.condition.domains, ['news.example']);
  assert.ok(allow.priority > rules[2].priority);
});

test('the static ruleset id matches the manifest', async () => {
  const manifest = JSON.parse(
    await readFile(path.join(here, '../../../SafariExtension/Resources/manifest.json'), 'utf8')
  );
  const ids = manifest.declarative_net_request.rule_resources.map((resource) => resource.id);
  assert.deepEqual(ids, [STATIC_RULESET_ID]);
  assert.equal(manifest.manifest_version, 3);
  assert.equal(manifest.background.service_worker, 'background/void-background.js');
});

test('every manifest path referenced by the extension exists', async () => {
  const resources = path.join(here, '../../../SafariExtension/Resources');
  const manifest = JSON.parse(await readFile(path.join(resources, 'manifest.json'), 'utf8'));
  const referenced = [
    manifest.background.service_worker,
    manifest.action.default_popup,
    manifest.options_ui.page,
    ...manifest.content_scripts.flatMap((script) => script.js),
    ...manifest.declarative_net_request.rule_resources.map((resource) => resource.path),
  ];
  for (const relative of referenced) {
    const exists = await readFile(path.join(resources, relative)).then(() => true).catch(() => false);
    assert.ok(exists, `missing ${relative}`);
  }
});
