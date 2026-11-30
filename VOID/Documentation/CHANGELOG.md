# Changelog

All notable changes to VOID. Dates are UTC.

## 2.0.0 — unreleased

Hardening pass on the 1.0 build. Every item below was found by reading the code
and then confirmed by a test that failed before the fix.

### Fixed

- **Dynamic cosmetic filtering.** The selector engine only ran once, at start.
  Ads inserted later by infinite scroll, lazy slots or SPA route changes were
  never hidden, and a selector that matched an inserted node was missed because
  `querySelectorAll` does not match the root it is called on. Both are fixed and
  covered by `controller.test.js`.
- **Network statistics were never recorded.** `getMatchedRules` was not polled,
  so the dashboard's network counter stayed at zero. The service worker now
  polls matched rules, keeps a per-tab watermark so restarts do not double count,
  and attributes hits to the page host rather than to the ad network.
- **Custom rules disagreed between app and extension.** The app accepted
  `domain##selector` but dropped the domain, applying the selector everywhere;
  the extension ignored cosmetic rules entirely. Both now use one documented
  grammar, implemented twice (Swift and JavaScript) and tested against the same
  cases. `~domain` exclusions and `@@`/`#@#` exceptions work; unsupported syntax
  is reported with its line number instead of being guessed.
- **Statistics could lose a batch.** `StatsStore.record` released its lock
  before writing, so two batches could write snapshots out of order. The write
  now happens under the lock, and the site list is sorted once per batch instead
  of once per event.
- **Rule pack validation ran on every UI tick.** `installedPacks()` re-hashed
  every pack file every 5 s from the main actor. Validation is now cached and
  invalidated by file size and modification date; the dashboard refreshes every
  10 s and only rebuilds diagnostics when their inputs change.

### Performance

- Scanning a 3 000-element page: **19.8 → 14.6 ms** median (−26 %).
- Scanning a 5 472-node page nested seven levels deep: **592 → 226 ms** (−62 %).
- Time for the background walk to settle: **4.5 → 2.3 s** (−49 %), same coverage.
- Classifier: 0.134 → 0.080 µs per call. It now reads at most 601 characters of
  text and only runs subtree queries once an element already has ad evidence.
- Walk chunks are bounded by 4 s of wall time rather than a chunk count, so deep
  pages finish in one burst; hidden tabs do no work.

### Testing

- 67 JavaScript tests (was 56), 44 Swift tests (was 38).
- New hard false-positive corpus (`lookalike-hard.html`): 19 legitimate elements
  with ad-adjacent class names, asserted to stay visible at every aggressiveness.
- New determinism test: compiling the same filter sources twice is byte-identical.
- CI now fails on list drift (`npm run check:lists`) and on scan-cost regressions
  (`npm run bench -- --max-scan-ms 400 --max-nested-ms 3000`).

### Known gaps

- Still not validated inside Safari on real hardware; the manual checklist in
  [Testing.md](Testing.md) covers that step.

## 1.0.0 — unreleased

First complete build of the product.

### Filtering

- `tools/filterc`: ABP-compatible compiler emitting both Safari artefacts
  (content-blocker JSON and Declarative Net Request JSON) from one syntax, with
  per-source hashing, duplicate removal, conflict detection and budget
  enforcement.
- Four bundled sources (ad, privacy, cosmetic, annoyances) producing 597
  content-blocker rules and 401 network rules.
- Dropped syntax is reported by name instead of being silently mangled.

### Engines

- Network engine: static DNR ruleset plus session rules for per-site pauses and
  custom rules; rule-to-host index for attributing matched rules to sites.
- Cosmetic engine: compiled selectors, deduplicated, applied through one shared
  stylesheet, with `data-void-hidden` marking for the cleanup pass.
- Heuristic engine: structural scoring with explicit reasons (ad tokens, ad
  attributes, geometry, single-image links, content density), per-aggressiveness
  thresholds, conservative defaults.
- Bounded page walk: resumes across chunks (8 ms / 600 nodes), continues in idle
  periods, memoises judged elements with a `WeakMap`. This is what reaches ads
  that a mutation observer never sees on long pages.
- Container cleanup refuses to collapse wrappers that still hold real content.
- Scheduler: batched mutations (250 nodes), rate-limited scans (8/s), scroll
  sweeps capped at 12.

### App

- SwiftUI macOS app: dashboard (blocked, trackers, seven-day chart, top sites,
  estimated data saved), protection screen, list management with rollback,
  custom rules, exceptions, diagnostics with health score, settings.
- Rule pack store: versioned installs, validation before activation, rollback,
  SHA-256 per source.
- Statistics store: append-only JSONL plus an aggregated snapshot, retention
  pruning, size-capped rotation.
- Diagnostics computed from real on-disk state; unknown states are warnings,
  never passes.

### Extension

- Manifest V3 Safari web extension with popup, options page, service worker and
  content script.
- Native message bridge to the app; statistics survive Safari restarts.
- Active rule pack adoption: the extension applies the pack the app has
  activated (session rules + cosmetic rules), with the bundled static ruleset as
  the fallback when the app is not running.

### Build and CI

- Generated Xcode project (4 targets) with a validator that fails when the
  project and the source tree disagree.
- `macos-build.yml`: selects a stable Xcode, compiles lists and bundles, runs the
  JS and Swift suites, builds and inspects the app and appex, runs XCTest, and
  uploads artefacts.
- `void-verify.yml`: fast Linux verification of the compiler, engines and
  project file.

### Known gaps

- Not validated inside Safari on real hardware.
- No notarised distribution.
- Performance measured in jsdom only; no M3 Pro numbers.
