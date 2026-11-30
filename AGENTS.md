# Repository notes

Two unrelated projects live in this repository. Do not mix their changes.

| Path | Project |
| --- | --- |
| `VOID/` | VOID, a Safari ad blocker for macOS (this is the active work) |
| `SystemMonitorApp 2/` | A separate macOS app; leave it alone |
| `.github/workflows/{blank*,main*}.yml` | Workflows for the other project; leave them alone |

## VOID: commands that actually work here

The development container is Linux and has **no Xcode and no Swift toolchain**.
Verify locally with Node; Swift and macOS builds are verified only by CI.

```bash
npm test                      # 56 tests: filter compiler (14) + extension engines (42)
npm run test:filterc          # compiler only
npm run test:engine           # engines only, jsdom
npm run build:lists           # filters -> VOID/Filters/compiled/*.json (commit the output)
npm run build:extension       # sources -> VOID/SafariExtension/Resources/{background,content,rules}
python3 VOID/Scripts/validate-xcodeproj.py   # fails if the project file is stale
node VOID/Scripts/benchmark-engine.mjs       # reproducible engine timings
```

`python3 VOID/Scripts/generate-xcodeproj.py` regenerates the Xcode project from
the source tree. Run it after adding or removing a Swift file, and commit the
result — CI validates that they agree.

## Rules of the codebase

- `VOIDCore` must stay platform-independent (no WebKit, no SwiftUI) so it can be
  tested anywhere.
- Filter rules go in `VOID/Filters/sources/*.txt`; never hand-edit
  `VOID/Filters/compiled/`.
- Rule packs are immutable once installed: a new pack is a new directory, and
  activation is a pointer flip. Never mutate an installed pack.
- Statistics are per host only. No URL paths, no page content, ever.
- The extension applies the app's active pack; the bundled static ruleset is
  only a fallback. Keep both paths working when touching `background/service.js`.
- Numbers in the UI and docs must come from real events. If something is
  unmeasured or unverified, say so in `VOID/Documentation/Limitations.md` rather
  than implying success.

## CI

- `VOID verify (Linux)` — fast: compiler, engines, project validation.
- `macOS build` — Xcode selection, list build, JS + Swift tests, app + appex
  build, bundle and manifest inspection, XCTest, artefact upload.

Both must stay green. macOS runners queue, so check `gh run list` rather than
assuming a push is broken.
