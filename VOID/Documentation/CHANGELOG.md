# Changelog

All notable changes to VOID. Dates are UTC.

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
