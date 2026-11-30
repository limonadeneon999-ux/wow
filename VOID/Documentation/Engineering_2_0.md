# VOID 2.0 — engineering report

This pass had one rule: no claim without a measurement, and no fix without a
test that failed before it. Everything below is reproducible from a clean
checkout with `npm test`, `npm run bench` and the two CI workflows.

## Method

1. Read the engines, the service worker and the Swift core, and list what looked
   wrong.
2. For each suspicion, write a test or a probe that should fail if the
   suspicion is real.
3. Keep the ones that fail, drop the ones that do not, and say so.
4. Fix, re-measure, commit.

Step 3 matters. The first audit listed six "critical" findings; two did not
survive measurement and are now documented as corrections rather than silently
deleted.

## What was broken, and the evidence

### 1. Cosmetic selectors stopped working after the first pass

`engine/controller.js` applied the compiled selectors once in `start()`. Nothing
re-applied them to nodes added later, and `applySelectors(root, …)` called
`root.querySelectorAll(selector)`, which never matches `root` itself — so even
when a mutation record delivered exactly the ad node, it was skipped.

Evidence: a new test inserts a `.global-ad` element after the first pass and
asserts it is hidden within 1 s. Before the fix it never was (5 s timeout).

Impact: list-based blocking only worked on the initial HTML. Infinite scroll,
lazy slots, SPA navigation and "load more" ads were all missed — which is most of
the modern web.

### 2. Network statistics were always zero

The dashboard's network counter came from a field that nothing ever wrote:
`getMatchedRules` was never called. Every "network blocked" number was therefore
a zero, not an undercount.

Evidence: the new polling path is covered by `background/service.test.js`
(timestamped rules, cumulative deltas, watermark persistence across worker
restarts).

Impact: the product's headline claim — "this many ads and trackers blocked" —
was not backed by an event.

### 3. The app and the extension disagreed about custom rules

The Swift compiler parsed `example.com##.ad` and returned `.ad`, dropping the
domain: a rule the user scoped to one site applied everywhere. The extension
ignored `##` rules entirely.

Evidence: `CustomRuleCompilerTests` and the new
`VOID/Tests/JS/background/custom-rules.test.js` now assert the same cases on both
sides, including `~domain`, `@@domain##selector` and `#@#selector`.

Impact: over-blocking from a rule the user thought was scoped, and silent
no-ops in Safari.

### 4. Statistics could lose a batch

`StatsStore.record` updated the in-memory snapshot under a lock, then released it
and wrote the file. Two concurrent batches could write out of order and the older
snapshot would win.

Evidence: `testConcurrentBatchesDoNotLoseCounts` runs 8 concurrent writers × 50
events and asserts the totals.

### 5. The classifier did quadratic work on deep pages

`scoreElement` read `element.textContent` and ran three `querySelector` calls on
every element, including every container that wraps the whole page.

Evidence: a 5 472-node page nested seven levels deep took **592 ms** to scan.
After bounding the text read to 601 characters and running subtree queries only
when the element already has ad evidence, the same page takes **226 ms** — and
still hides the ad at the bottom (−62 %).

### 6. The dashboard re-hashed every rule pack every five seconds

`AppModel.refreshFromDisk()` called `installedPacks()` on the main actor every
5 s; that re-read and re-validated (SHA-256 over every rule file) each pack.

Evidence: `testPackValidationIsCachedUntilTheFilesChange` installs a pack, reads
it twice, corrupts one file, and asserts the cache re-validates.

### 7. Walk coverage was capped by chunk count, not by work

With 40 chunks × 8 ms, a slow DOM (jsdom, low-power Mac, heavy page) stopped the
walk at ~8 500 of 8 953 elements, leaving ads undetected. The cap is now 4 s of
wall time per burst, with memoised progress across bursts.

Evidence: the 3 000-element benchmark went from 62/130 ads hidden back to
130/130 while the settle time dropped from 4.5 s to 2.3 s.

## What was measured, and what was not

| Claim | Status |
| --- | --- |
| 67 JS tests, 44 Swift tests, all passing | Verified in CI (Linux + macOS) |
| Scan of 3 000-element page: 14.6 ms median | Verified, jsdom, linux-x64 |
| Deep page (5 472 nodes): 226 ms median | Verified, jsdom, linux-x64 |
| 130/130 ads hidden after the walk settles | Verified in the benchmark |
| Xcode build, app and appex | Verified on `macos-15-arm64` CI |
| Behaviour inside Safari on a Mac | **Not verified.** Needs the manual checklist in [Testing.md](Testing.md) |
| CPU and memory on an M3 Pro | **Not measured.** No claim is made |

## False positives

A hard corpus (`VOID/Tests/JS/fixtures/lookalike-hard.html`) holds 19 legitimate
elements whose names look like ads: `advisory-note`, `sponsorship-history`,
`promo-card`, `sponsor-logo`, `ad-free-player`, `data-ad-free`, `loading-bar`,
`promo-strip`, an article that discusses advertising, a newsletter form, a video
player, and so on.

Asserted at conservative, balanced and strict: **nothing is hidden**. The single
exception is a `promo-card` with one image, one link and under 80 characters of
text, which strict mode hides — an intentional trade-off, now pinned by a test.

## Reproduction

```bash
npm ci
npm test                                  # 67 JS + 15 compiler tests
npm run check:lists                       # committed lists match sources
npm run build:extension
npm run bench -- --elements 3000 --runs 5 --max-scan-ms 400 --max-nested-ms 3000
```

Swift and Xcode: `.github/workflows/macos-build.yml` (SwiftPM tests, `xcodebuild`
build and test, app/appex inspection, artefacts).

## Deliberate non-goals

- **No on-device model.** A local classifier was evaluated and rejected for 2.0:
  the heuristic already reaches the same decisions on the fixture corpus, and a
  model would add load time, memory and an unverifiable failure mode. The
  decision is recorded in [Architecture.md](Architecture.md).
- **No remote AI.** Nothing about a page leaves the machine.
- **No silent rule generation.** Rules arrive from reviewed lists, are compiled
  deterministically, validated, versioned and can be rolled back.
