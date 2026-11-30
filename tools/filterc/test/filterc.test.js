import assert from 'node:assert/strict';
import { test } from 'node:test';

import { ParseDiagnostics, parseList, parseNetwork, isSupportedCssSelector } from '../src/abp.js';
import { cosmeticRuleToContentBlocker, networkRuleToContentBlocker, patternToRegex } from '../src/to-content-blocker.js';
import { networkRuleToDNR } from '../src/to-dnr.js';
import { compileSources } from '../src/compile.js';

test('patternToRegex anchors host rules and rejects lookalike domains', () => {
  const regex = new RegExp(patternToRegex('||ads.example.com^'));
  assert.equal(regex.test('https://ads.example.com/banner.js'), true);
  assert.equal(regex.test('https://sub.ads.example.com/banner.js'), true);
  assert.equal(regex.test('https://ads.example.com'), true);
  assert.equal(regex.test('https://ads.example.com.evil.test/x'), false);
  assert.equal(regex.test('https://notads.example.com/x'), false);
});

test('patternToRegex handles prefixes, suffixes, wildcards and separators', () => {
  assert.equal(patternToRegex('|https://cdn.test/ad'), '^https://cdn\\.test/ad');
  assert.equal(patternToRegex('/ads/*'), '/ads/.*');
  assert.match(patternToRegex('||example.com/path|'), /path\$$/);
  assert.equal(patternToRegex('/ad^'), '/ad([^a-zA-Z0-9_\\-.%]|$)');
});

test('bare hostname patterns are scoped to the host', () => {
  const regex = new RegExp(patternToRegex('tracker.test'));
  assert.equal(regex.test('https://tracker.test/pixel.gif'), true);
  assert.equal(regex.test('https://tracker.test.evil.example/pixel.gif'), false);
});

test('options are parsed into resource types, party and domains', () => {
  const diagnostics = new ParseDiagnostics();
  const rule = parseNetwork('||ads.test^$third-party,script,image,domain=example.com|~shop.example.com', 1, diagnostics);
  assert.equal(rule.exception, false);
  assert.equal(rule.party, 'third-party');
  assert.deepEqual([...rule.includeTypes].sort(), ['image', 'script']);
  assert.deepEqual(rule.includeDomains, ['example.com']);
  assert.deepEqual(rule.excludeDomains, ['shop.example.com']);
});

test('exceptions keep their type restrictions', () => {
  const rule = parseNetwork('@@||cdn.test/player.js$script,domain=video.test', 1, new ParseDiagnostics());
  const cb = networkRuleToContentBlocker(rule);
  assert.equal(cb.action.type, 'ignore-previous-rules');
  assert.deepEqual(cb.trigger['resource-type'], ['script']);
  assert.deepEqual(cb.trigger['if-domain'], ['*video.test']);
});

test('rules using unsupported options are dropped, not over-applied', () => {
  const diagnostics = new ParseDiagnostics();
  const rule = parseNetwork('||ads.test^$redirect=noop.js', 1, diagnostics);
  assert.equal(rule.unsupported, 'option:redirect');
  assert.equal(networkRuleToContentBlocker(rule), null);
  assert.equal(networkRuleToDNR(rule, 1), null);
  assert.equal(diagnostics.toJSON()['unsupported-option:redirect'], 1);
});

test('regex rules survive to DNR but are length-capped for content blockers', () => {
  const rule = parseNetwork('/banner[0-9]+\\.js/', 1, new ParseDiagnostics());
  assert.equal(rule.isRegex, true);
  assert.equal(networkRuleToContentBlocker(rule).trigger['url-filter'], 'banner[0-9]+\\.js');
  assert.equal(networkRuleToDNR(rule, 7).condition.regexFilter, 'banner[0-9]+\\.js');
});

test('cosmetic rules are split into include and exclude domains', () => {
  const { cosmetic } = parseList('example.com,~shop.example.com##.ad-slot\n##.adsbygoogle\n');
  assert.equal(cosmetic.length, 2);
  assert.deepEqual(cosmetic[0].includeDomains, ['example.com']);
  assert.deepEqual(cosmetic[0].excludeDomains, ['shop.example.com']);
  const cb = cosmeticRuleToContentBlocker(cosmetic[1]);
  assert.equal(cb.action.type, 'css-display-none');
  assert.equal(cb.action.selector, '.adsbygoogle');
  assert.deepEqual(cb.trigger, { 'url-filter': '.*' });
});

test('unsupported cosmetic syntax is reported instead of silently dropped', () => {
  const diagnostics = new ParseDiagnostics();
  const { cosmetic } = parseList(
    ['##+js(set-constant, foo, 1)', 'example.com#?#div:has-text(Sponsored)', '##.valid-ad', 'example.com#@#.valid-ad'].join('\n'),
    { diagnostics },
  );
  assert.equal(cosmetic.length, 2);
  assert.equal(diagnostics.toJSON()['unsupported-scriptlet'], 1);
  assert.equal(diagnostics.toJSON()['unsupported-extended-selector'], 1);
});

test('selector validation rejects malformed selectors', () => {
  assert.equal(isSupportedCssSelector('.ad-slot'), true);
  assert.equal(isSupportedCssSelector('[data-ad="slot"]'), true);
  assert.equal(isSupportedCssSelector('div:has(> .ad)'), true);
  assert.equal(isSupportedCssSelector('div[data-ad'), false);
  assert.equal(isSupportedCssSelector('div:has(.ad'), false);
  assert.equal(isSupportedCssSelector(''), false);
});

test('duplicate rules are collapsed and exceptions ordered last', () => {
  const text = ['||ads.test^', '||ads.test^', '@@||ads.test^$domain=ok.test'].join('\n');
  const result = compileSources(
    [{ spec: { id: 'test', name: 'Test', license: 'MIT' }, text, sha256: 'x' }],
    { budgets: { contentBlocker: 100, dnr: 100 }, diagnostics: new ParseDiagnostics(), generatedAt: '1970-01-01T00:00:00.000Z' },
  );
  assert.equal(result.contentBlocker.length, 2);
  assert.equal(result.contentBlocker.at(-1).action.type, 'ignore-previous-rules');
  assert.equal(result.dnr.length, 2);
  assert.deepEqual(result.dnr.map((r) => r.id), [1, 2]);
  assert.equal(result.dnr.at(-1).action.type, 'allow');
});

test('budgets are enforced with a diagnostic', () => {
  const text = Array.from({ length: 10 }, (_, i) => `||ads${i}.test^`).join('\n');
  const diagnostics = new ParseDiagnostics();
  const result = compileSources(
    [{ spec: { id: 'test', name: 'Test', license: 'MIT' }, text, sha256: 'x' }],
    { budgets: { contentBlocker: 4, dnr: 4 }, diagnostics, generatedAt: '1970-01-01T00:00:00.000Z' },
  );
  assert.equal(result.contentBlocker.length, 4);
  assert.equal(result.dnr.length, 4);
  assert.equal(diagnostics.toJSON()['dropped-over-content-blocker-budget'], 1);
  assert.equal(diagnostics.toJSON()['dropped-over-dnr-budget'], 1);
});

test('compilation is deterministic', () => {
  const text = ['||a.test^', 'example.com##.ad', '@@||a.test/ok^'].join('\n');
  const run = () =>
    compileSources(
      [{ spec: { id: 'test', name: 'Test', license: 'MIT' }, text, sha256: 'x' }],
      { budgets: { contentBlocker: 100, dnr: 100 }, diagnostics: new ParseDiagnostics(), generatedAt: '1970-01-01T00:00:00.000Z' },
    );
  assert.deepEqual(run().files, run().files);
});

test('every emitted rule is structurally valid for Safari', () => {
  const text = ['||a.test^', '||b.test^$image', '##.ad', 'x.com##.y', '/ads/*'].join('\n');
  const result = compileSources(
    [{ spec: { id: 'test', name: 'Test', license: 'MIT' }, text, sha256: 'x' }],
    { budgets: { contentBlocker: 100, dnr: 100 }, diagnostics: new ParseDiagnostics(), generatedAt: '1970-01-01T00:00:00.000Z' },
  );
  for (const rule of result.contentBlocker) {
    assert.ok(rule.trigger['url-filter'] && rule.trigger['url-filter'].length > 0);
    assert.ok(['block', 'ignore-previous-rules', 'css-display-none', 'make-https'].includes(rule.action.type));
    assert.doesNotThrow(() => new RegExp(rule.trigger['url-filter']));
  }
  for (const rule of result.dnr) {
    assert.ok(Number.isInteger(rule.id) && rule.id > 0);
    assert.ok(['block', 'allow'].includes(rule.action.type));
    assert.ok(rule.condition.urlFilter || rule.condition.regexFilter);
  }
});

test('compiling the same sources twice produces identical bytes', async () => {
  const { compileConfig } = await import('../src/compile.js');
  const { readFile } = await import('node:fs/promises');
  const path = await import('node:path');

  const root = process.cwd();
  const config = JSON.parse(await readFile(path.join(root, 'VOID/Filters/filters.config.json'), 'utf8'));
  const options = {
    sources: config.sources.filter((source) => !source.remote),
    budgets: config.budgets,
    generatedAt: new Date(0).toISOString(),
    root,
  };

  const first = await compileConfig(options);
  const second = await compileConfig(options);

  for (const name of ['void-content-blocker.json', 'void-dnr.json']) {
    assert.equal(first.files[name], second.files[name], `${name} is not deterministic`);
  }
  assert.deepEqual(first.manifest, second.manifest);
  assert.ok(first.manifest.ruleCounts.contentBlocker > 0);
});
