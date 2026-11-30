#!/usr/bin/env node
/**
 * Reproducible micro-benchmark for the VOID content engines.
 *
 * It measures two different things, and the report keeps them apart:
 *
 *   1. classifier throughput — a pure function over a feature vector, no DOM;
 *   2. full page scan — cosmetic + heuristic pass over a synthetic page in jsdom.
 *
 * Neither number is a Safari measurement. jsdom has no layout engine and runs on
 * whatever machine you invoke this on, so use it to compare changes to VOID
 * against each other, not against other products.
 *
 * Usage: node VOID/Scripts/benchmark-engine.mjs [--elements 3000] [--runs 5]
 */

import { performance } from 'node:perf_hooks';
import { JSDOM } from 'jsdom';

import { classify } from '../SafariExtension/Sources/engine/classifier.js';
import { VoidEngine } from '../SafariExtension/Sources/engine/controller.js';

function argument(name, fallback) {
  const index = process.argv.indexOf(`--${name}`);
  return index === -1 ? fallback : Number(process.argv[index + 1]);
}

const ELEMENTS = argument('elements', 3000);
const RUNS = argument('runs', 5);

function makeNestedPage(depth, breadth) {
  const build = (level) => {
    if (level === 0) return '<p>Leaf paragraph of editorial text that must stay visible.</p>';
    let inner = '';
    for (let i = 0; i < breadth; i += 1) inner += `<div class="level-${level}">${build(level - 1)}</div>`;
    return inner;
  };
  return `<!DOCTYPE html><body><main>${build(depth)}<div class="ad-slot" id="deep-ad">ad</div></main></body>`;
}

/**
 * Deep, narrow documents are the worst case for a per-element classifier: every
 * container wraps the whole page. This scenario exists to keep that cost honest.
 */
async function measureNested() {
  const samples = [];
  let elements = 0;
  let hidden = false;

  for (let run = 0; run < RUNS; run += 1) {
    const dom = new JSDOM(makeNestedPage(7, 3), { pretendToBeVisual: true, url: 'https://nested.example/' });
    dom.window.Element.prototype.getBoundingClientRect = () => ({
      width: 300, height: 250, top: 0, left: 0, right: 300, bottom: 250, x: 0, y: 0, toJSON() {},
    });
    const engine = new VoidEngine({
      document: dom.window.document,
      hostname: 'nested.example',
      settings: { aggressiveness: 'balanced', cosmeticFilteringEnabled: true, heuristicDetectionEnabled: true },
      cosmeticRules: [],
    });
    const started = performance.now();
    engine.start();
    const deadline = Date.now() + 20000;
    while (engine.walker && Date.now() < deadline) {
      engine.walkPage();
      await new Promise((resolve) => setTimeout(resolve, 2));
    }
    samples.push(performance.now() - started);
    elements = dom.window.document.querySelectorAll('*').length;
    hidden = dom.window.document.getElementById('deep-ad')?.getAttribute('data-void-hidden') === '1';
    engine.stop();
    dom.window.close();
  }

  return { samples, elements, hidden };
}

function makePage(count) {
  const blocks = [];
  for (let i = 0; i < count; i += 1) {
    if (i % 37 === 0) {
      blocks.push(
        `<div class="ad-slot" data-ad-unit="top-${i}"><a href="https://ads.example/${i}">` +
          `<img src="https://cdn.example/${i}.png" width="300" height="250"></a></div>`
      );
    } else if (i % 61 === 0) {
      blocks.push(`<aside class="promo-banner"><span>Sponsored content</span></aside>`);
    } else {
      blocks.push(
        `<article class="post"><h2>Post ${i}</h2><p>Ordinary paragraph of editorial text, ` +
          `long enough to look like real content on a real page.</p></article>`
      );
    }
  }
  return `<!DOCTYPE html><html><body><main id="root">${blocks.join('')}</main></body></html>`;
}

function statistics(samples) {
  const sorted = [...samples].sort((a, b) => a - b);
  const median = sorted[Math.floor(sorted.length / 2)];
  const mean = samples.reduce((sum, value) => sum + value, 0) / samples.length;
  return { median, mean, min: sorted[0], max: sorted[sorted.length - 1] };
}

async function measureScan() {
  const samples = [];
  let hidden = 0;
  let firstPass = { hidden: 0, inspected: 0, settledMs: 0 };
  let adUnits = 0;

  for (let run = 0; run < RUNS; run += 1) {
    // A fresh document and a fresh engine per run: the engine memoises elements
    // it has already judged, so reusing it would measure cache lookups instead
    // of the real first-pass cost.
    const dom = new JSDOM(makePage(ELEMENTS), { pretendToBeVisual: true, url: 'https://bench.example/' });
    dom.window.Element.prototype.getBoundingClientRect = () => ({
      width: 300,
      height: 250,
      top: 0,
      left: 0,
      right: 300,
      bottom: 250,
      x: 0,
      y: 0,
      toJSON() {},
    });

    const engine = new VoidEngine({
      document: dom.window.document,
      hostname: 'bench.example',
      settings: {
        protectionEnabled: true,
        cosmeticFilteringEnabled: true,
        heuristicDetectionEnabled: true,
        cleanupContainersEnabled: true,
        aggressiveness: 'balanced',
      },
      cosmeticRules: [],
    });

    const started = performance.now();
    engine.start();
    samples.push(performance.now() - started);
    const firstPassHidden = dom.window.document.querySelectorAll('[data-void-hidden="1"]').length;

    // The walk continues in idle chunks; wait for it to settle before counting
    // final coverage. 3 s is a generous cap even in jsdom.
    let previous = -1;
    let stable = 0;
    const settleStart = performance.now();
    while (performance.now() - settleStart < 20000) {
      await new Promise((resolve) => setTimeout(resolve, 100));
      const current = engine.stats().inspected;
      stable = current === previous ? stable + 1 : 0;
      previous = current;
      if (stable >= 8) break;
    }
    const settledMs = performance.now() - settleStart;

    hidden = dom.window.document.querySelectorAll('[data-void-hidden="1"]').length;
    adUnits = dom.window.document.querySelectorAll('.ad-slot, .promo-banner').length;
    if (run === 0) {
      firstPass = { hidden: firstPassHidden, inspected: engine.stats().inspected, settledMs };
    }
    engine.stop();
    dom.window.close();
  }

  return { samples, hidden, firstPass, adUnits };
}

function measureClassifier() {
  const features = [
    { tag: 'div', className: 'ad-slot', id: '', role: '', ariaLabel: '', dataAttributes: ['data-ad-unit'], width: 300, height: 250, linkDensity: 1, textLength: 12, iframeCount: 0, sameOrigin: true, inArticle: false, visibleArea: 75000 },
    { tag: 'article', className: 'post', id: '', role: '', ariaLabel: '', dataAttributes: [], width: 700, height: 900, linkDensity: 0.05, textLength: 2400, iframeCount: 0, sameOrigin: true, inArticle: true, visibleArea: 630000 },
    { tag: 'div', className: 'promo-banner', id: '', role: '', ariaLabel: '', dataAttributes: [], width: 970, height: 90, linkDensity: 1, textLength: 18, iframeCount: 0, sameOrigin: true, inArticle: false, visibleArea: 87300 },
    { tag: 'div', className: 'content', id: '', role: '', ariaLabel: '', dataAttributes: [], width: 700, height: 1200, linkDensity: 0.02, textLength: 5000, iframeCount: 0, sameOrigin: true, inArticle: true, visibleArea: 840000 },
  ];

  const iterations = 20000;
  const samples = [];
  for (let run = 0; run < RUNS; run += 1) {
    const started = performance.now();
    for (let i = 0; i < iterations; i += 1) {
      classify(features[i % features.length], 'balanced');
    }
    samples.push(performance.now() - started);
  }
  return { samples, iterations };
}

const scan = await measureScan();
const nested = await measureNested();
const classifier = measureClassifier();

const scanStats = statistics(scan.samples);
const classifierStats = statistics(classifier.samples);
const perElement = (scanStats.median * 1000) / ELEMENTS;
const maxScanMs = argument('max-scan-ms', 0);
const maxNestedMs = argument('max-nested-ms', 0);
const classificationsPerSecond = (classifier.iterations / classifierStats.median) * 1000;


const report = {
  environment: {
    node: process.version,
    platform: `${process.platform}-${process.arch}`,
    dom: 'jsdom (no layout engine)',
    note: 'Not a Safari or M3 Pro measurement. Compare VOID against itself.',
  },
  page: {
    elements: ELEMENTS,
    runs: RUNS,
    adLikeElements: scan.adUnits,
    hiddenAfterFirstChunk: scan.firstPass.hidden,
    hiddenAfterWalk: scan.hidden,
    inspectedAfterWalk: scan.firstPass.inspected,
    walkSettleMs: Number(scan.firstPass.settledMs.toFixed(1)),
  },
  scan: {
    medianMs: Number(scanStats.median.toFixed(2)),
    minMs: Number(scanStats.min.toFixed(2)),
    maxMs: Number(scanStats.max.toFixed(2)),
    microsecondsPerElement: Number(perElement.toFixed(1)),
  },
  nested: {
    elements: nested.elements,
    runs: RUNS,
    deepAdHidden: nested.hidden,
    medianMs: Number(statistics(nested.samples).median.toFixed(1)),
    maxMs: Number(statistics(nested.samples).max.toFixed(1)),
  },
  classifier: {
    iterationsPerRun: classifier.iterations,
    medianMs: Number(classifierStats.median.toFixed(2)),
    classificationsPerSecond: Math.round(classificationsPerSecond),
    microsecondsPerCall: Number(((classifierStats.median * 1000) / classifier.iterations).toFixed(3)),
  },
};

console.log(JSON.stringify(report, null, 2));

// Optional ceilings for CI: generous enough for a slow shared runner, tight
// enough to fail on an order-of-magnitude regression.
const failures = [];
if (maxScanMs && scanStats.median > maxScanMs) {
  failures.push(`scan median ${scanStats.median.toFixed(1)} ms exceeds ${maxScanMs} ms`);
}
if (maxNestedMs && report.nested.medianMs > maxNestedMs) {
  failures.push(`nested median ${report.nested.medianMs} ms exceeds ${maxNestedMs} ms`);
}
if (!nested.hidden) failures.push('the nested ad was not hidden');

if (failures.length) {
  console.error(`benchmark gate failed: ${failures.join('; ')}`);
  process.exitCode = 1;
}
