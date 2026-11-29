import assert from 'node:assert/strict';
import { test } from 'node:test';
import { JSDOM } from 'jsdom';

import { classify, scoreElement } from '../../../SafariExtension/Sources/engine/classifier.js';
import { HEURISTIC_THRESHOLDS } from '../../../SafariExtension/Sources/core/constants.js';

const BALANCED = HEURISTIC_THRESHOLDS.balanced;

function page(html) {
  const dom = new JSDOM(`<!DOCTYPE html><html><head></head><body>${html}</body></html>`);
  return dom.window.document;
}

test('classic banner with an ad class is detected', () => {
  const document = page('<div class="ad-banner"><img src="/banner.png" width="728" height="90"></div>');
  const verdict = classify(document.querySelector('.ad-banner'), BALANCED);
  assert.equal(verdict.hide, true);
  assert.ok(verdict.reasons.some((reason) => reason.startsWith('token:')));
});

test('ad iframe from a known ad host is a hard marker', () => {
  const document = page('<iframe src="https://securepubads.g.doubleclick.net/tag/js/gpt.js"></iframe>');
  const verdict = classify(document.querySelector('iframe'), BALANCED);
  assert.equal(verdict.hide, true);
  assert.equal(verdict.hardMarker, true);
  assert.ok(verdict.reasons.some((reason) => reason.startsWith('iframe-host:')));
});

test('data-ad attribute is a hard marker even without class names', () => {
  const document = page('<div data-ad-slot="/1234/banner"><span>BUY NOW</span></div>');
  const verdict = classify(document.querySelector('[data-ad-slot]'), BALANCED);
  assert.equal(verdict.hide, true);
  assert.equal(verdict.hardMarker, true);
});

test('a real article is never hidden, even with an ad-like class', () => {
  const text = 'This is a long news article about the state of the web. '.repeat(30);
  const document = page(`<article class="advertisement-content content"><p>${text}</p></article>`);
  const verdict = classify(document.querySelector('article'), BALANCED);
  assert.equal(verdict.hide, false);
});

test('an element containing a video player is protected', () => {
  const document = page('<div class="ad-container"><video controls src="/movie.mp4"></video></div>');
  const verdict = classify(document.querySelector('.ad-container'), BALANCED);
  assert.equal(verdict.hide, false);
});

test('sponsored label alone is not enough to hide a content block', () => {
  const document = page('<div class="card"><span>Sponsored</span><p>Partner story about gardening with useful advice.</p></div>');
  const verdict = classify(document.querySelector('.card'), BALANCED);
  assert.equal(verdict.hide, false, 'a weak sponsored label must not hide content');
  assert.ok(verdict.score < BALANCED);
});

test('tracking pixel detection uses dimensions and filename', () => {
  const document = page('<img src="https://tracker.example/pixel.gif" width="1" height="1">');
  const verdict = classify(document.querySelector('img'), BALANCED);
  assert.equal(verdict.hide, true);
  assert.ok(verdict.reasons.includes('pixel-pattern'));
});

test('conservative mode needs more evidence than strict mode', () => {
  const document = page('<div class="promo-box"><a href="https://shop.example/x"><img src="/x.jpg"></a></div>');
  const element = document.querySelector('.promo-box');
  const strict = classify(element, HEURISTIC_THRESHOLDS.strict);
  const conservative = classify(element, HEURISTIC_THRESHOLDS.conservative);
  assert.ok(scoreElement(element).score >= 0.1);
  assert.ok(strict.hide || !conservative.hide, 'thresholds must be ordered');
  if (strict.hide) assert.equal(conservative.hide, false);
});

test('scores stay inside [0, 1] for pathological markup', () => {
  const document = page(`<div class="ad ad-banner sponsored promoted" data-ad-slot="x" data-ad="y" aria-label="Advertisement">
    <img src="pixel.gif" width="1" height="1"><iframe src="https://ads.example/x"></iframe></div>`);
  const result = scoreElement(document.querySelector('div'));
  assert.ok(result.score >= 0 && result.score <= 1);
});
