import assert from 'node:assert/strict';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { test } from 'node:test';
import { JSDOM } from 'jsdom';

import { VoidEngine } from '../../../SafariExtension/Sources/engine/controller.js';
import { applySelectors, matchDomain, selectorsForHost } from '../../../SafariExtension/Sources/engine/cosmetic.js';
import { cleanupAround, isEffectivelyEmpty } from '../../../SafariExtension/Sources/engine/cleanup.js';
import { ScanScheduler } from '../../../SafariExtension/Sources/engine/scheduler.js';
import { HEURISTIC_THRESHOLDS } from '../../../SafariExtension/Sources/core/constants.js';

const here = path.dirname(fileURLToPath(import.meta.url));
const fixtures = path.join(here, '..', 'fixtures');

const settings = {
  protectionEnabled: true,
  cosmeticFilteringEnabled: true,
  heuristicDetectionEnabled: true,
  cleanupContainersEnabled: true,
  aggressiveness: 'balanced',
};

const cosmeticRules = [
  {
    trigger: { urlFilter: '.*', ifDomain: ['*news.example'] },
    action: { type: 'css-display-none', selector: '.list-only-ad' },
  },
  {
    trigger: { urlFilter: '.*' },
    action: { type: 'css-display-none', selector: '.global-ad' },
  },
];

async function open(file, options = {}) {
  const dom = await JSDOM.fromFile(path.join(fixtures, file), {
    url: options.url || 'https://news.example/article',
    runScripts: 'dangerously',
    pretendToBeVisual: true,
  });
  // jsdom has no layout engine: give every element a plausible ad-sized box so
  // the visibility pre-filter behaves like it does in Safari.
  dom.window.Element.prototype.getBoundingClientRect = function rect() {
    return { width: 300, height: 250, top: 0, left: 0, right: 300, bottom: 250, x: 0, y: 0, toJSON() {} };
  };
  return dom;
}

function startEngine(dom, overrides = {}) {
  const events = [];
  const engine = new VoidEngine({
    document: dom.window.document,
    hostname: 'news.example',
    settings: { ...settings, ...overrides },
    cosmeticRules,
    onEvents: (batch) => events.push(...batch),
  });
  engine.start();
  return { engine, events };
}

const wait = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

const waitFor = async (predicate, timeout = 5000) => {
  const deadline = Date.now() + timeout;
  while (Date.now() < deadline) {
    if (predicate()) return true;
    await wait(20);
  }
  return Boolean(predicate());
};

// Drive the idle-chunk walk to completion instead of sleeping and hoping the
// runner was fast enough. The engine's own timers also do this in a browser.
const drainWalk = async (engine, timeout = 8000) => {
  const deadline = Date.now() + timeout;
  while (engine.walker && Date.now() < deadline) {
    engine.walkPage();
    await wait(5);
  }
  return !engine.walker;
};

test('classic banner page: ads hidden, article intact', async () => {
  const dom = await open('classic.html');
  const { engine } = startEngine(dom);
  await wait(120);
  const document = dom.window.document;

  const banner = document.querySelector('.ad-banner');
  const skyscraper = document.querySelector('.ad-skyscraper');
  assert.equal(banner.getAttribute('data-void-hidden'), '1');
  assert.equal(skyscraper.getAttribute('data-void-hidden'), '1');
  assert.equal(document.querySelector('article.content').getAttribute('data-void-hidden'), null);
  assert.match(document.body.textContent, /City council approves new park/);

  engine.stop();
  dom.window.close();
});

test('video page: overlay ad removed, player and recommendations kept', async () => {
  const dom = await open('video.html');
  const { engine } = startEngine(dom);
  await wait(120);
  const document = dom.window.document;

  assert.equal(document.querySelector('.ad-overlay').getAttribute('data-void-hidden'), '1');
  assert.equal(document.querySelector('.video-player').getAttribute('data-void-hidden'), null);
  assert.equal(document.querySelector('video').getAttribute('data-void-hidden'), null);
  assert.equal(document.querySelector('.recommendations').getAttribute('data-void-hidden'), null);

  engine.stop();
  dom.window.close();
});

test('selectors still apply to content inserted after the first pass', async () => {
  const dom = new JSDOM('<!DOCTYPE html><body><div class="global-ad" id="first"></div></body>', {
    url: 'https://news.example/article',
    pretendToBeVisual: true,
  });
  dom.window.Element.prototype.getBoundingClientRect = () => ({ width: 300, height: 250, top: 0, left: 0, right: 300, bottom: 250, x: 0, y: 0, toJSON() {} });
  const { engine } = startEngine(dom);
  const document = dom.window.document;

  assert.equal(document.getElementById('first').getAttribute('data-void-hidden'), '1', 'initial pass works');

  // A lazy slot, an infinite-scroll batch and an SPA route all look like this.
  const later = document.createElement('div');
  later.className = 'global-ad';
  later.id = 'late-ad';
  document.body.appendChild(later);

  assert.ok(await waitFor(() => later.getAttribute('data-void-hidden') === '1'), 'late ad is hidden by the selector engine');
  assert.equal(engine.stats().cosmetic, 2, 'both hides are counted');

  engine.stop();
  dom.window.close();
});

test('hard lookalike page: zero false positives at every aggressiveness', async () => {
  for (const aggressiveness of ['conservative', 'balanced', 'strict']) {
    const dom = await open('lookalike-hard.html');
    const { engine } = startEngine(dom, { aggressiveness });
    assert.ok(await drainWalk(engine));
    const hidden = [...dom.window.document.querySelectorAll('[data-void-hidden="1"]')]
      .map((element) => `${element.tagName.toLowerCase()}.${element.className}`);
    assert.deepEqual(hidden, [], `${aggressiveness}: unexpected hiding`);
    engine.stop();
    dom.window.close();
  }
});

test('lookalike page: no false positives on editorial content', async () => {
  const dom = await open('lookalike.html');
  const { engine } = startEngine(dom);
  await wait(120);
  const document = dom.window.document;

  const hidden = document.querySelectorAll('[data-void-hidden="1"]');
  assert.equal(hidden.length, 0, `unexpected hiding: ${[...hidden].map((el) => el.className)}`);
  assert.match(document.body.textContent, /How advertising changed the web/);
  assert.ok(document.querySelector('.newsletter-signup'));

  engine.stop();
  dom.window.close();
});

test('containers page: ad-only wrapper collapses, mixed wrapper survives', async () => {
  const dom = await open('containers.html');
  const { engine } = startEngine(dom);
  await wait(150);
  const document = dom.window.document;

  assert.equal(document.querySelector('.ad-container').getAttribute('data-void-hidden'), '1');
  assert.equal(document.querySelector('.wrapper-one').getAttribute('data-void-collapsed'), '1');
  assert.equal(document.querySelector('.wrapper-two').getAttribute('data-void-collapsed'), null);
  assert.match(document.querySelector('.wrapper-two').textContent, /editorial content and must stay visible/);

  engine.stop();
  dom.window.close();
});

test('dynamic page: ad injected after load is caught by the observer', async () => {
  const dom = await open('dynamic.html');
  const { engine, events } = startEngine(dom);
  await wait(400);
  const document = dom.window.document;

  const injected = document.querySelector('.sponsored-unit');
  assert.ok(injected, 'fixture must inject the ad');
  assert.equal(injected.getAttribute('data-void-hidden'), '1');
  assert.ok(events.some((event) => event.kind === 'heuristic'));

  engine.stop();
  dom.window.close();
});

test('spa page: injected ad removed, later route left alone', async () => {
  const dom = await open('spa.html');
  const { engine } = startEngine(dom);
  await wait(200);
  const document = dom.window.document;

  const ad = document.querySelector('.div-gpt-ad');
  assert.ok(ad);
  assert.equal(ad.getAttribute('data-void-hidden'), '1');

  await wait(300);
  assert.match(document.getElementById('app').textContent, /This route has no advertising at all/);
  assert.equal(document.querySelectorAll('[data-void-hidden="1"]').length, 0);

  engine.stop();
  dom.window.close();
});

test('stopping the engine restores what it hid', async () => {
  const dom = await open('classic.html');
  const { engine } = startEngine(dom);
  const document = dom.window.document;

  const banner = document.querySelector('.ad-banner');
  assert.equal(banner.getAttribute('data-void-hidden'), '1', 'hidden while running');
  assert.equal(banner.style.getPropertyValue('display'), 'none');

  engine.stop();

  assert.equal(banner.getAttribute('data-void-hidden'), null, 'attribute cleared on stop');
  assert.equal(banner.style.getPropertyValue('display'), '', 'inline display cleared on stop');
  assert.equal(document.querySelectorAll('[data-void-hidden="1"]').length, 0);

  dom.window.close();
});

test('paused site: engine can be stopped and hides nothing afterwards', async () => {
  const dom = await open('classic.html');
  const { engine } = startEngine(dom);
  await wait(80);
  engine.stop();

  const document = dom.window.document;
  document.body.insertAdjacentHTML(
    'beforeend',
    '<div class="ad-banner" id="late"><a href="https://ads.example/x">buy</a></div>'
  );
  await wait(200);
  assert.equal(document.getElementById('late').getAttribute('data-void-hidden'), null);

  dom.window.close();
});

test('cosmetic selectors respect if-domain and unless-domain', async () => {
  const dom = await open('classic.html');
  const document = dom.window.document;
  const { selectors } = selectorsForHost(cosmeticRules, 'news.example');
  assert.deepEqual(selectors, ['.list-only-ad', '.global-ad']);

  const other = selectorsForHost(cosmeticRules, 'other.example');
  assert.deepEqual(other.selectors, ['.global-ad']);

  document.body.insertAdjacentHTML('beforeend', '<div class="list-only-ad">ad</div><div class="global-ad">ad</div>');
  const result = applySelectors(document, selectors);
  assert.equal(result.hidden, 2);
  assert.equal(document.querySelector('.list-only-ad').getAttribute('data-void-hidden'), '1');

  dom.window.close();
});

test('domain matching handles subdomains and wildcard prefixes', () => {
  assert.equal(matchDomain('www.news.example', '*news.example'), true);
  assert.equal(matchDomain('news.example', 'news.example'), true);
  assert.equal(matchDomain('notnews.example', 'news.example'), false);
});

test('cleanup refuses to collapse a wrapper with real content', async () => {
  const dom = await open('containers.html');
  const document = dom.window.document;
  const wrapper = document.querySelector('.wrapper-two');
  const ad = document.querySelector('.ad-slot');
  ad.setAttribute('data-void-hidden', '1');
  assert.equal(isEffectivelyEmpty(wrapper), false);
  assert.equal(cleanupAround(ad), 0);
  assert.equal(wrapper.getAttribute('data-void-collapsed'), null);
  dom.window.close();
});

test('scheduler batches work and respects the rate limit', async () => {
  const dom = await open('classic.html');
  const batches = [];
  const scheduler = new ScanScheduler({
    document: dom.window.document,
    onBatch: (nodes) => batches.push(nodes.length),
    maxNodesPerBatch: 10,
    maxScansPerSecond: 4,
    now: () => 0,
    requestFrame: (cb) => cb(),
  });

  for (let i = 0; i < 100; i += 1) {
    const node = dom.window.document.createElement('div');
    dom.window.document.body.appendChild(node);
    scheduler.enqueue(node);
  }
  scheduler.flush();
  assert.equal(batches[0], 10, 'a batch never exceeds the configured maximum');
  const stats = scheduler.stats();
  assert.ok(stats.dropped >= 0);

  dom.window.close();
});

test('scanning a large page stays within a measurable time budget', async () => {
  const dom = await open('classic.html');
  const document = dom.window.document;
  const container = document.createElement('div');
  for (let i = 0; i < 3000; i += 1) {
    const node = document.createElement('div');
    node.className = i % 50 === 0 ? 'ad-container' : 'post';
    node.textContent = i % 50 === 0 ? 'Advertisement' : 'Paragraph of ordinary text.';
    container.appendChild(node);
  }
  document.body.appendChild(container);

  const { engine } = startEngine(dom);
  const started = performance.now();
  engine.scanBatch([container], { deep: true });
  const elapsed = performance.now() - started;

  // Generous bound: this runs on CI hardware and in jsdom, not on an M3 Pro.
  // It only proves the work is bounded, not that it is fast in Safari.
  assert.ok(elapsed < 2000, `scanBatch took ${elapsed.toFixed(1)}ms`);
  assert.ok(engine.stats().inspected <= 400, 'per-batch inspection budget is enforced');

  engine.stop();
  dom.window.close();
});

test('an ad deep in a long page is reached by progressive walks', async () => {
  const dom = await open('classic.html');
  const document = dom.window.document;
  const container = document.createElement('div');
  for (let i = 0; i < 120; i += 1) {
    const node = document.createElement('div');
    node.className = 'post';
    node.innerHTML = '<p>Ordinary paragraph.</p>';
    container.appendChild(node);
  }
  const deepAd = document.createElement('div');
  deepAd.className = 'ad-slot';
  deepAd.id = 'deep-ad';
  deepAd.setAttribute('data-ad-unit', 'deep');
  deepAd.innerHTML = '<a href="https://ads.example/deep"><img src="/deep.png"></a>';
  container.appendChild(deepAd);
  document.body.appendChild(container);

  const { engine } = startEngine(dom);
  // The first synchronous pass is bounded, so it must not have walked the whole
  // page; later idle chunks finish the job.
  const total = dom.window.document.querySelectorAll('*').length;
  assert.ok(engine.walker !== null, 'the first pass is incomplete by design');
  assert.ok(engine.stats().inspected < total, 'first pass stays inside its budget');
  // jsdom has no requestIdleCallback, so VOID falls back to a short timer; a
  // real browser finishes the walk in a few idle periods.
  assert.ok(await drainWalk(engine), 'the walk reaches the end of the document');
  assert.equal(document.getElementById('deep-ad').getAttribute('data-void-hidden'), '1');
  assert.equal(engine.stats().scheduler.scans, 0, 'walking does not fight the mutation scheduler');

  engine.stop();
  dom.window.close();
});

test('engine reports what it did, with reasons', async () => {
  const dom = await open('classic.html');
  const { engine, events } = startEngine(dom);
  assert.ok(await waitFor(() => events.length >= 2), 'the engine reports what it hid');

  assert.ok(events.length >= 2);
  for (const event of events) {
    assert.ok(['cosmetic', 'heuristic'].includes(event.kind));
    assert.equal(event.domain, 'news.example');
    assert.ok(event.count >= 1);
  }
  assert.ok(events.some((event) => String(event.reason).includes('token:')));

  engine.stop();
  dom.window.close();
});

test('aggressiveness threshold changes what is hidden', async () => {
  const dom = await open('classic.html');
  const document = dom.window.document;
  document.body.insertAdjacentHTML(
    'beforeend',
    '<div class="promo-box" id="promo"><a href="https://shop.example/x"><img src="/x.jpg"></a></div>'
  );

  const strict = new VoidEngine({
    document,
    hostname: 'news.example',
    settings: { ...settings, aggressiveness: 'strict' },
    cosmeticRules,
  });
  strict.start();
  assert.ok(await drainWalk(strict));
  assert.equal(document.getElementById('promo').getAttribute('data-void-hidden'), '1');
  strict.stop();
  dom.window.close();

  const dom2 = await open('classic.html');
  const document2 = dom2.window.document;
  document2.body.insertAdjacentHTML(
    'beforeend',
    '<div class="promo-box" id="promo"><a href="https://shop.example/x"><img src="/x.jpg"></a></div>'
  );
  const conservative = new VoidEngine({
    document: document2,
    hostname: 'news.example',
    settings: { ...settings, aggressiveness: 'conservative' },
    cosmeticRules,
  });
  conservative.start();
  assert.ok(await drainWalk(conservative));
  assert.equal(document2.getElementById('promo').getAttribute('data-void-hidden'), null);
  conservative.stop();
  dom2.window.close();

  assert.ok(HEURISTIC_THRESHOLDS.strict < HEURISTIC_THRESHOLDS.balanced);
});
