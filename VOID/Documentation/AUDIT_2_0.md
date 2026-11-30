# VOID 2.0 — technical audit

Audit performed on branch `feature/void-safari-adblocker` at commit `600918d`,
before any 2.0 change. Every finding below was read in the code, not inferred
from an earlier report. Status is updated as fixes land on
`feature/void-2.0-engineering`.

Severity:

- **CRITICAL** — wrong behaviour, lost data, or protection that does not work.
- **IMPORTANT** — reliability, performance, coverage, or misleading UI.
- **IMPROVEMENT** — structure, ergonomics, maintainability.

## Baseline measured before changes

| Check | Result |
| --- | --- |
| `npm test` | 56 tests, 56 pass, 0 fail |
| Benchmark, 3 000-element page | first pass 19.75 ms median (13.4–22.0), 130/130 ads hidden, 8 919 elements judged, classifier 7.5 M calls/s |
| macOS CI (`macos-15-arm64`, Xcode 16.4) | green: 56 JS + 38 Swift tests, app and appex built, artefacts uploaded |

## CRITICAL

### C1. Network statistics are silently lost

`VOID/SafariExtension/Sources/background/service.js`, `pollNetworkStats()`:

```js
const domain = [...state.stats.sites.entries()]...
```

`state.stats.sites` is a plain object (`state.js`, `emptyState()`), not a `Map`.
`.entries` is undefined, so the function throws after applying events but before
`persist()` and `updateBadge()`. The alarm handler swallows the rejection
(`pollNetworkStats().catch(() => {})`).

Consequences: network counts are applied in memory only, never written to
storage, never forwarded to the app, and lost on the next service-worker
restart. The dashboard can show a plausible number that quietly resets.

Fix: compute the most recent host from `Object.entries`, persist before
forwarding, and add a regression test that runs the poll path.

### C2. Ads added after page load are not filtered by selectors

`VOID/SafariExtension/Sources/engine/cosmetic.js` + `controller.js`:

`applySelectors(root, selectors, this.seenSelectors)` skips any selector already
in `seen`. The initial document pass marks every selector as seen, so the
`applyKnownSelectors(node)` call made for each mutation batch matches nothing.

Consequences: cosmetic rules only work on content present at the first pass.
Lazy-loaded slots, infinite scroll and single-page-app navigations are covered by
the heuristic engine alone, which is the weaker signal. This is the single
biggest coverage gap in the extension.

Fix: scope "already applied" per call, add a selector hint index so applying 150+
selectors to a new subtree stays cheap, and test a node inserted after the first
pass.

### C3. Parent ad-token matching: measured, not assumed (corrected)

The first version of this audit claimed that `parentHasAdToken()` matched `ad`
inside `header`, `loading`, `download`, `gradient`, `shadow` and `read-more`.
**That claim was wrong.** The check runs the other way round — it asks whether
the parent's identity *contains* a token, and `header` does not contain `ad` as
a substring in the direction that matters, while `promotion` does contain
`promo` and `advertorial` does contain `advert`.

What was done instead of guessing: a hard corpus of 19 legitimate elements with
ad-adjacent names (`advisory-note`, `sponsorship-history`, `promo-card`,
`sponsor-logo`, `ad-free-player`, `data-ad-free`, `loading-bar`,
`advertorial-note`, `promo-strip`, …) was added as
`VOID/Tests/JS/fixtures/lookalike-hard.html` and run at all three
aggressiveness levels.

Result: **0 elements hidden at conservative, balanced and strict.** The existing
negative signals (long text, article/main semantics, forms, content tokens)
already absorb the weak `+0.2` parent bonus.

One shape does get hidden at strict: a `promo-card` holding a single image, a
single link and less than 80 characters of text. That is the documented
trade-off of strict mode — balanced and conservative keep it. It is now asserted
by a test rather than left as a surprise.

Status: no code change required; a regression test was added so a future change
to the classifier cannot silently break this.

### C4. User cosmetic rules are ignored in Safari

`background/rules.js` `compileCustomRules()` skips every line containing `##`,
while `VOIDCore/CustomRuleCompiler.swift` accepts `##`, `@@domain##` and `#@#`
and the app reports them as valid.

Consequences: a user writes `news.example##.promo` in the app, sees it accepted
by diagnostics, and it never runs. The two compilers also disagree on `/regex/`
lines (Swift rejects, JS accepts).

Fix: implement cosmetic custom rules in the extension (delivered to the content
script), make both compilers agree, and add a test that compares their output for
the same input.

### C5. `~domain` in custom selectors hides on the wrong sites

`VOID/SafariExtension/Sources/content-entry.js`, `parseCustomSelectors()` strips
`~` from the domain part, turning "everywhere except example.com" into
"only example.com".

Fix: implement the negation properly, or reject the syntax with a diagnostic.
Implementing it is two lines and matches ABP semantics.

### C6. Network counts double on service-worker restart

`lastTabCounts` is in-memory. Safari's matched-rule window is not reset when the
worker restarts, so the first poll after a restart sees a cumulative count
against a zero baseline and re-adds history.

Fix: keep a per-tab timestamp watermark (persisted), count only matches newer
than it, and dedupe by rule id + timestamp.

## IMPORTANT

### I1. The classifier does quadratic work

`scoreElement()` calls `element.textContent`, `querySelectorAll('a[href]')`,
`querySelectorAll('img')` and `querySelector('article, main, video, form')` for
every candidate. On a nested document this is O(subtree) per element, i.e.
quadratic in page size, and it allocates the full text of large containers.

Fix: bounded text scan with early exit, direct-children checks first, subtree
queries only for elements that are small or already carry an ad signal. Measure
before/after on the benchmark page.

### I2. The app re-validates every rule pack every five seconds, on the main thread

`AppModel.startMonitoring()` runs a 5 s timer calling `refreshFromDisk()`, which
calls `installedPacks()` → `loadPack()` → `RuleValidator.validate()` → SHA-256 of
both JSON files per pack, plus a full diagnostics report, on `@MainActor`.

Consequences: constant disk reads and hashing while the app is open, UI jank on
every tick, wasted battery.

Fix: cache pack validation, refresh on demand and on a slow timer, do the I/O
off the main actor, and only recompute diagnostics when inputs change.

### I3. Statistics store sorts on every event and can lose updates

`StatsStore.apply()` sorts up to 500 sites for every single event, and `record()`
releases the lock before writing the snapshot, so a concurrent `record` can write
an older snapshot over a newer one.

Fix: sort once per batch, keep persistence inside the lock (or on a serial
queue), and add a concurrent-record test.

### I4. Selector application queries the document twice

`controller.applyKnownSelectors()` runs `querySelectorAll` for every selector,
then runs it again for each matched selector to find cleanup candidates.

Fix: return the matched elements from `applySelectors`.

### I5. Timer handles leak for the life of the page

`controller.scheduleWalkChunk()` pushes every idle callback handle into
`this.timers` and never removes it; each sweep adds more.

Fix: track a single pending handle.

### I6. Network attribution assumes a single `getMatchedRules` call shape

`network-stats.js` calls `getMatchedRules({})` and reads `info.rule.ruleId`.
Safari returns entries per tab and the rule id may be nested differently across
versions; a failure currently disables attribution entirely with a generic
error.

Fix: query per tab with the tab id when available, tolerate both shapes, and
surface the exact reason in diagnostics.

### I7. Misleading or dead code paths

- `service.js` defines `notifyTabsOfState()` and never calls it.
- `void:clear-stats` resets counters but not `networkStats.matched`.
- `isVisibleCandidate()` matches `/ad/` against the element identity, so
  `header`, `shadow`, `loading` and `gradient` pass the "explicit ad identity"
  test and are inspected for nothing.

### I8. Documentation claims a component that does not exist

`Documentation/Architecture.md` states the app compiles the content blocker list
with `ContentBlockerCompiler` in `VOIDCore`. There is no such type and
`VOID/macOS/ContentBlocker/` is empty. The app validates packs; the extension
consumes the compiled JSON.

Fix: correct the document. An audit that leaves false statements in the docs is
not an audit.

## IMPROVEMENT

### A1. UI: accessibility and states

One `accessibilityLabel` in the whole app; charts and stat tiles are unlabelled
for VoiceOver; no empty states when statistics are zero; no explicit loading
state while the extension state is being queried.

### A2. Filter pipeline: determinism and reporting

`filterc` is deterministic when `SOURCE_DATE_EPOCH` is set, but nothing in CI
proves it, and the diagnostics object is not summarised anywhere the user can
see. Add a determinism check and a per-source report in the manifest summary.

### A3. Documentation gaps

No `SECURITY.md`, no Safari validation record, no known-limitations page separate
from the architecture notes, no performance page with before/after numbers.

## What is actually implemented (verified by reading the code)

- SwiftUI app with dashboard, protection, lists, custom rules, exceptions,
  diagnostics, settings; real on-disk stores; rollback.
- MV3 Safari web extension: service worker, content script, popup, options.
- DNR static ruleset + session rules (pauses, custom network rules, app pack).
- Content-blocker JSON used as the cosmetic rule source for the content script.
- Heuristic classifier with explainable scores.
- Filter compiler with ABP parsing, budgets, hashes, conflict detection.
- 56 JS tests, 38 Swift tests, two workflows.

## What is not implemented, despite what a reader might assume

- No `SFSafariContentBlocker` target: the app does not compile or register a
  native content blocker; the extension is the only enforcement path.
- No automatic list download from the app: imports are manual.
- No Core ML model (deliberate, documented).
- Nothing has been run inside Safari on real hardware.
