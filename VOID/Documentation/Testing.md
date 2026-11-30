# Testing

Four layers, each proving something different. None of them proves that VOID
works in Safari on your Mac; that is stated where it applies.

## 1. Filter compiler — 15 tests

```bash
npm run test:filterc
```

Covers ABP parsing (patterns, options, exceptions, cosmetic syntax), translation
to content-blocker and DNR JSON, budget enforcement, duplicate removal, conflict
detection, and the diagnostic counters for dropped rules. Runs on Linux and
macOS.

## 2. Extension engines — 53 tests

```bash
npm run test:engine
```

Real code paths in jsdom against HTML fixtures in `VOID/Tests/JS/fixtures/`:

| Fixture | What it exercises |
| --- | --- |
| `classic.html` | banner, leaderboard, sidebar slot, sponsored block |
| `containers.html` | wrapper cleanup, nested slots, legitimate content inside a wrapper |
| `spa.html` | single-page app that injects slots after load |
| `video.html` | simulated video ad overlay, player and recommendations must survive |
| `dynamic.html` | ad injected a second after load |
| `lookalike.html` | editorial article that talks about advertising |
| `lookalike-hard.html` | 19 legitimate elements with ad-adjacent names, asserted visible at all three aggressiveness levels |

The suite asserts what is hidden, what stays visible, what the engine reports,
and the false-positive cases (a "looks like an ad" block that is real content).
It also asserts that stopping the engine restores the page, and that content
inserted after the first pass is still filtered.
It also covers the scheduler (rate limiting, batching), the classifier scoring,
the container-cleanup guard, the deep-page walk, and the background service
worker's message router with a stubbed `browser` object (pause, stats, settings,
clear, unknown messages, and adopting the app's active rule pack — including the
fallback when the app does not answer).

## 3. Native core — 44 tests

```bash
swift test --package-path .   # SwiftPM, wherever a Swift toolchain exists
xcodebuild ... test           # XCTest in the Xcode project (macOS)
```

Covers settings persistence and validation, statistics aggregation and pruning,
rule-pack install/validate/rollback, manifest hashing, the Swift custom-rule
compiler (which must agree with the JS one), and diagnostics.

## 4. Cost gate — every push

```bash
npm run bench -- --elements 3000 --runs 5 --max-scan-ms 400 --max-nested-ms 3000
```

Fails when the scan cost regresses by an order of magnitude, or when the deep
page stops hiding its ad. Numbers are jsdom, not Safari; see
[Performance.md](Performance.md) for what they do and do not prove.

## 5. Build verification — macOS CI only

`macos-build.yml` runs on `macos-15-arm64` and:

1. prints the macOS version and available Xcodes, then selects a stable one;
2. compiles the filter lists and the extension bundles;
3. runs the JS suites;
4. runs `validate-xcodeproj.py` (fails if the project does not match the tree);
5. runs `swift test`;
6. builds the app and the appex with `xcodebuild`;
7. inspects the built bundles: `VOID.app/Contents/PlugIns/VOIDExtension.appex`
   exists, the appex contains `manifest.json`, the ruleset and the content
   script, `Info.plist` declares `NSExtensionPointIdentifier =
   com.apple.Safari.web-extension`;
8. validates manifest semantics (MV3, DNR resource present, no remote code);
9. runs the XCTest suite through `xcodebuild test`;
10. uploads `artifacts/` (app zip, appex, rules, logs).

## What is not tested here

- **Real Safari behaviour.** No runner has a signed extension enabled in Safari.
  Enabling, permissions prompts, badge rendering and actual request blocking are
  manual checks (see [Manual QA](#manual-qa-on-a-real-mac)).
- **Layout-dependent detection.** jsdom has no layout engine; geometry is
  stubbed. Element sizes on real pages can differ.
- **Performance on Apple silicon hardware.** The CI runner is a virtualised M1;
  numbers from it are not M3 Pro numbers. See [Performance.md](Performance.md).

## Manual QA on a real Mac

Work through this list once after building. Record the result; do not assume.

| # | Check | Expected |
| --- | --- | --- |
| 1 | Safari → Settings → Extensions | VOID listed, can be enabled |
| 2 | Permission prompt | States website access, not full disk or contacts |
| 3 | `VOID.app` dashboard | Active pack shows 597 / 401 rules |
| 4 | Open a news site with display ads | Slots hidden, layout collapses, no blank gaps |
| 5 | Open an article with sponsored cards inside the text | Cards hidden, article text intact |
| 6 | Open a site with a paywall | Content still readable |
| 7 | Open YouTube | Page-level ads gone, video plays, controls work |
| 8 | Open a streaming site | Video plays; if it breaks, pause VOID for that site |
| 9 | Pause VOID for one site via the popup | Ads return on that site only |
| 10 | Badge count | Increases, matches the dashboard within a minute |
| 11 | Activity Monitor, VOID idle | Near-zero CPU after the page settles |
| 12 | Reboot, reopen Safari | Extension still enabled, counters persisted |
