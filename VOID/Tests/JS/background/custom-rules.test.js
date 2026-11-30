import assert from 'node:assert/strict';
import { test } from 'node:test';

import {
  compileCustomRules,
  cosmeticRuleApplies,
  parseCosmetic,
  selectorsForCustomRules,
} from '../../../SafariExtension/Sources/core/custom-rules.js';

test('cosmetic rules keep their domain and exclusions', () => {
  const rule = parseCosmetic('news.example,~live.news.example##.promo');
  assert.deepEqual(rule, {
    selector: '.promo',
    domains: ['news.example'],
    exclude: ['live.news.example'],
    exception: false,
  });
  assert.equal(cosmeticRuleApplies(rule, 'news.example'), true);
  assert.equal(cosmeticRuleApplies(rule, 'world.news.example'), true, 'subdomains match');
  assert.equal(cosmeticRuleApplies(rule, 'live.news.example'), false, 'excluded host');
  assert.equal(cosmeticRuleApplies(rule, 'other.example'), false);
});

test('~domain excludes instead of selecting', () => {
  const rule = parseCosmetic('~quiet.example##.noise');
  assert.deepEqual(rule.domains, []);
  assert.deepEqual(rule.exclude, ['quiet.example']);
  assert.equal(cosmeticRuleApplies(rule, 'news.example'), true);
  assert.equal(cosmeticRuleApplies(rule, 'quiet.example'), false);
});

test('exception rules remove the selector for that host only', () => {
  const text = ['##.promo', '@@news.example##.promo', '#@#.ticker'].join('\n');
  assert.deepEqual(selectorsForCustomRules(text, 'news.example'), [], 'both exceptions apply');
  assert.deepEqual(selectorsForCustomRules(text, 'other.example'), ['.promo'], '.ticker is exempt everywhere');
});

test('unsupported syntax is reported with its line number', () => {
  const { dnr, cosmetic, issues } = compileCustomRules(
    ['||ads.example.com^', 'ads.example.com##.slot', '||x.example^$third-party', 'total nonsense'].join('\n')
  );
  assert.equal(dnr.length, 1);
  assert.equal(cosmetic.length, 1);
  assert.deepEqual(issues.map((issue) => issue.line), [3, 4]);
  assert.match(issues[0].message, /options/);
});

test('invalid hosts and unbalanced selectors are rejected', () => {
  const { dnr, cosmetic, issues } = compileCustomRules(
    ['||not-a-host^', 'news.example##div[data-x', '||'].join('\n')
  );
  assert.equal(dnr.length, 0);
  assert.equal(cosmetic.length, 0);
  assert.equal(issues.length, 3);
});

test('a bare host becomes a host rule, not a substring', () => {
  const { dnr } = compileCustomRules('ads.example.com');
  assert.deepEqual(dnr[0].condition, { urlFilter: '||ads.example.com^' });
});
