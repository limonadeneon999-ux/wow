# VOID

**A cleaner web. Without compromise.**

VOID is an ad and tracker blocker for Safari on macOS, built as a native SwiftUI app
that ships a Safari web extension. It combines three engines — declarative network
filtering, compiled cosmetic selectors, and a local heuristic detector for ads that
appear after the page has loaded — and it never sends anything off the machine.

```
   network engine      cosmetic engine       heuristic engine
   (DNR rules)         (compiled selectors)  (structural scoring)
        │                     │                      │
        └──────────┬──────────┴──────────┬───────────┘
                   │                     │
             Safari web extension   shared VOIDCore framework
                   │                     │
             native message bridge ──────┘
                   │
              VOID.app (SwiftUI dashboard, rule packs, exceptions, diagnostics)
```

## Status of this repository

Everything in this document was produced in this repository and is verifiable here:

| Layer | What exists | How it is verified |
| --- | --- | --- |
| Filter compiler | `tools/filterc` turns filter syntax into Safari content-blocker JSON and DNR JSON | 14 unit tests, run on Linux and macOS |
| Extension engines | classifier, cosmetic filter, container cleanup, scheduler, controller, background service | 31 jsdom tests against real HTML fixtures |
| Native core | `VOIDCore` framework: models, rule validation, pack versioning with rollback, statistics, custom rule compiler, diagnostics | 36 XCTest/SwiftPM tests |
| macOS app | SwiftUI dashboard, protection screen, list management, diagnostics, settings | compiled by Xcode 16 on a macOS runner |
| Safari extension | manifest v3 web extension, popup, options page, service worker, DNR ruleset | compiled and packaged by Xcode, bundle layout asserted in CI |
| Xcode project | 4 targets, generated from the source tree and validated without Xcode | `VOID/Scripts/validate-xcodeproj.py` |
| CI | Linux verification + macOS build/test/package | `.github/workflows/` |

What is **not** claimed: VOID has not been exercised inside Safari on a real Mac
from this environment. Blocking behaviour on specific sites, and performance on an
M3 Pro, remain to be measured by you. See [Limitations](#limitations).

## Install

The full procedure is in [Documentation/Install.md](Documentation/Install.md).
Short version:

1. Build (or download the CI artefact) and move `VOID.app` to `/Applications`.
2. Launch it once so the bundled rule pack is installed.
3. Safari → Settings → Extensions → enable **VOID**, then grant the permissions
   it asks for. Each permission is justified in
   [Documentation/Permissions.md](Documentation/Permissions.md).

An unsigned CI artefact will **not** load in Safari. Safari only enables signed
extensions, so for local use build from Xcode with your own Apple ID team. The
build guide covers both the paid-team and free-team paths.

## Build

```bash
npm ci
npm run build:lists      # compile filters -> VOID/Filters/compiled/*.json
npm run build:extension  # bundle extension JS -> VOID/SafariExtension/Resources/{background,content,rules}
python3 VOID/Scripts/generate-xcodeproj.py
open VOID/VOID.xcodeproj
```

Or from the command line:

```bash
xcodebuild -project VOID/VOID.xcodeproj -scheme VOID \
           -configuration Release -destination 'generic/platform=macOS' build
```

Details, including signing without a paid developer account, are in
[Documentation/Build.md](Documentation/Build.md).

## Test

```bash
npm test                                     # filter compiler + extension engines (45 tests)
swift test --package-path .                  # native core (36 tests)
python3 VOID/Scripts/validate-xcodeproj.py   # project file invariants
xcodebuild -project VOID/VOID.xcodeproj -scheme VOID -destination 'platform=macOS' test
```

[Documentation/Testing.md](Documentation/Testing.md) explains what each layer
proves, what it cannot prove, and which manual Safari checks are still required.

## How the engines work

**Network engine.** `tools/filterc` compiles the filter sources into two artefacts:
a content-blocker ruleset and a Declarative Net Request ruleset. Safari evaluates
both before a request is made, so a blocked request costs no bandwidth. The
compiler drops rules Safari cannot express instead of silently mangling them, and
reports every drop with a reason.

**Cosmetic engine.** Selector lists are compiled per source, deduplicated, and
applied by a content script that walks only same-origin frames. It uses a bounded
work budget per batch (default 240 elements) and a rate-limited scheduler, so a
pathological page cannot pin a core.

**Heuristic engine.** Unknown elements are scored on structure, not on a blocklist:
ad-like tokens in class/id/attribute names, iframe or ad-sized geometry, empty
landing wrappers, `data-ad-*` markers, `aria-label="advertisement"`, and whether the
element actually contains content a reader would want. Anything below the
configured threshold is left alone. Conservative by design: the cost of hiding real
content is higher than the cost of missing one ad.

**No cloud, no model download.** A Core ML model was evaluated and rejected for the
default build: the scoring problem is small, explainable and latency-sensitive, and
a bundled model would add tens of megabytes and milliseconds of per-page latency
for a marginal gain. The decision, and what would change it, is written up in
[Documentation/Architecture.md](Documentation/Architecture.md).

## Privacy

- No telemetry, no analytics, no account, no remote endpoint.
- Stored per event: page host, blocked host, kind, count, timestamp.
- Never stored: full URLs, page text, form values, identifiers.
- Statistics live in the app-group container and never leave the Mac.

## Repository layout

```
VOID/
├── macOS/                 SwiftUI app (AppModel, views, Info.plist, entitlements)
├── SafariExtension/       web extension sources, Swift native handler, resources
├── Shared/VOIDCore/       platform-independent framework used by app + extension
├── Filters/               filter sources and the compiled pack
├── Tests/                 VOIDCoreTests (XCTest) and JS tests with HTML fixtures
├── Resources/             asset catalogue and app icon
├── Scripts/               icon generator, Xcode project generator, validator, bundler
├── Documentation/         architecture, build, install, permissions, testing, changelog
└── VOID.xcodeproj/        generated project (do not edit by hand)
```

## Limitations

Read [Documentation/Limitations.md](Documentation/Limitations.md) before judging
coverage. In short:

- YouTube and Twitch serve video ads from the same origin and stream as the video
  itself. VOID does not claim to remove them; it removes page-level ads and
  trackers around the player.
- Safari's content-blocker and DNR APIs do not expose per-request callbacks, so
  "blocked" counts come from Safari's own rule report plus the extension's element
  log. Where Safari does not report a number, VOID shows nothing rather than
  inventing one.
- The data-saved figure is an estimate from a configurable average response size,
  and is labelled as such in the UI.

## Licence

MIT for the code. Filter sources carry their own licences; see
[Documentation/FilterLists.md](Documentation/FilterLists.md) and
[Documentation/Licenses.md](Documentation/Licenses.md).
