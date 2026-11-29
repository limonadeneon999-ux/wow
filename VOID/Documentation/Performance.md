# Performance

## What has been measured, and where

All numbers below come from `VOID/Scripts/benchmark-engine.mjs`, run on
**Linux x86-64, Node 24.22, jsdom 26**. They are reproducible:

```bash
node VOID/Scripts/benchmark-engine.mjs --elements 3000 --runs 3
```

| Metric | Result | Meaning |
| --- | --- | --- |
| Page size | 3 000 elements, 130 ad-like blocks | Synthetic page, realistic ad density (~4 %) |
| First synchronous pass | **14.7 ms** median (13.3–22.3 ms) | Work done before the page yields to the user |
| Elements judged after the full walk | 8 953 | Includes re-judging after subtrees change |
| Ads hidden after first pass | 1 | The first chunk only covers part of the page |
| Ads hidden after the walk settles | **130 / 130** | Full coverage, achieved across idle chunks |
| Classifier throughput | **~10.6 M calls/s**, 0.095 µs per call | Pure scoring function, no DOM |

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
  ├─ idle chunks:                 8 ms each, until the document is covered
  └─ mutation batches:            ≤ 250 nodes, ≤ 8 batches/s, only on real mutations
```

The idle chunks stop when the document is covered and restart on the scheduled
sweeps (0.6 s, 2 s, 5 s, 12 s) and on scroll. A page that never changes pays
almost nothing after the first pass.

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
