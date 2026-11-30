# Performance

## What has been measured, and where

All numbers below come from `VOID/Scripts/benchmark-engine.mjs`, run on
**Linux x86-64, Node 24.22, jsdom 26**. They are reproducible:

```bash
npm run bench -- --elements 3000 --runs 5
```

| Metric | Result | Meaning |
| --- | --- | --- |
| Page size | 3 000 elements, 130 ad-like blocks | Synthetic page, realistic ad density (~4 %) |
| First synchronous pass | **14.6 ms** median (13.3–22.7 ms) | Work done before the page yields to the user |
| Elements judged after the full walk | 8 953 | Includes re-judging after subtrees change |
| Ads hidden after first pass | 1 | The first chunk only covers part of the page |
| Ads hidden after the walk settles | **130 / 130** | Full coverage, achieved across idle chunks |
| Walk settles | **2.3 s** | Was 4.5 s before 2.0: the walk now covers a page in one burst |
| Classifier throughput | **~12.6 M calls/s**, 0.080 µs per call | Pure scoring function, no DOM |
| Deep page (5 472 nodes, 7 levels) | **226 ms** median | Worst case for a per-element classifier |

`npm run bench` is also a CI gate: `--max-scan-ms` and `--max-nested-ms` fail the
job on an order-of-magnitude regression, and the run fails if the nested ad is
not hidden.

### What changed in 2.0

| Change | Effect (same machine, same page) |
| --- | --- |
| Classifier reads at most 601 characters of text instead of the whole subtree | Large wrappers stop allocating their full text on every visit |
| Subtree queries (`querySelector`) run only when the element already has ad evidence | Containers with no ad signal cost a token test |
| One sort per event batch instead of one per event | A 200-event batch sorts the site list once |
| Walk chunks are limited by 4 s of wall time instead of 40 chunks | Deep pages are covered in one burst; progress is memoised across bursts |
| Idle fallback timer 120 ms → 32 ms, hidden tabs skipped | Faster coverage in environments without `requestIdleCallback` |

Measured effect: scan median 19.8 → **14.6 ms** (−26 %), deep page 592 → **226 ms**
(−62 %), settle time 4.5 → **2.3 s** (−49 %), with identical coverage (130/130).

### These are not Safari numbers

jsdom has no layout engine and is roughly 20–50× slower per DOM operation than
WebKit. The absolute milliseconds above overstate what a real page costs, and the
"settles in ~4.5 s" figure is an artefact of jsdom plus the 120 ms idle-chunk
fallback timer (Safari has `requestIdleCallback`). Use these numbers to compare
one version of VOID against another, not to predict your Mac.

**No measurement has been taken on an M3 Pro.** Anything claiming otherwise would
be invented. The plan for a real measurement is in the last section.

## Design decisions that keep it cheap

| Decision | Effect |
| --- | --- |
| Declarative rules first | Most ads never reach the content script: WebKit drops the request before download |
| Bounded chunks (8 ms or 600 nodes) | No single task can block the main thread long enough to be felt |
| Text read capped at 601 characters | Classifying a wrapper costs the same on a 10-node and a 10 000-node subtree |
| Subtree queries only after ad evidence | Elements that cannot be ads are never searched |
| Resumed tree walk | Deep pages are covered in linear time instead of restarting per chunk |
| `WeakMap` of judged elements | A second sweep costs a lookup, not a classification |
| One shared `<style>` element | Cosmetic rules cost one style recalculation, not one per element |
| Selector cache (1 h) | The ruleset is fetched once, not per page |
| Mutation batches (250 nodes, 8/s) | A page that mutates constantly degrades to less filtering, never to a stutter |
| No polling loop in the page | Network statistics are polled from the background alarm, once a minute |
| No model, no WASM | Nothing to load, nothing to JIT, nothing to keep in memory |

## Cost model per page

```
page load
  ├─ declarative rules: evaluated by WebKit, no JS in the page
  ├─ content script start:        ~1 ms (script parse + stylesheet)
  ├─ first walk chunk:            8 ms budget, then yields
  ├─ idle chunks:                 8 ms each, until the document is covered (≤ 4 s per burst)
  └─ mutation batches:            ≤ 250 nodes, ≤ 8 batches/s, only on real mutations
```

The idle chunks stop when the document is covered or when the burst reaches 4 s,
and restart on the scheduled sweeps (0.6 s, 2 s, 5 s, 12 s) and on scroll.
Coverage is cumulative: a second burst skips what the first one judged. A page
that never changes pays almost nothing after the first pass, and a hidden tab
pays nothing at all.

## Measuring on a real MacBook Pro M3 Pro

Not done yet, and not doable from a Linux CI container. The procedure:

1. Build a signed Release app (see [Build.md](Build.md)).
2. Open Safari → Develop → Show Web Inspector → Timelines, and record
   *JavaScript & Events* while loading the same page twice: VOID disabled, then
   enabled. Compare total script time and long tasks.
3. Use `Activity Monitor` → VOID (app) and `Safari Networking` for CPU after 60 s
   idle on a page that does not change. Expect near-zero: there are no timers
   left running once the walk completes.
4. Record page load time with `performance.timing` via the Web Inspector console
   for ten sites, with and without VOID, and publish both series.

Until that exists, VOID makes no claim about CPU or memory on M3 Pro beyond the
design argument above.
