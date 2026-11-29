# Building VOID

Two paths: build on this machine with Xcode, or let GitHub Actions build it.

## What the build produces

| Target | Product | Bundle identifier |
| --- | --- | --- |
| `VOIDCore` | framework, shared by app and extension | `com.void.adblock.core` |
| `VOIDExtension` | Safari web extension (`.appex`) | `com.void.adblock.Extension` |
| `VOID` | macOS app, contains the appex | `com.void.adblock` |
| `VOIDCoreTests` | unit tests | `com.void.adblock.core.tests` |

Deployment target: **macOS 14.0**, universal (arm64 + x86_64).
Built and tested with **Xcode 16.4** on a macOS 15 arm64 runner.

## Prerequisites

- macOS 14 or later with Xcode 16 or later (`xcode-select -p` must point at it).
- Node.js 20 or later, for the filter compiler and the extension bundler.
- Python 3.9+ for the project generator (standard library only).

## Step by step

```bash
git clone https://github.com/limonadeneon999-ux/wow.git
cd wow
git checkout feature/void-safari-adblocker

npm ci                    # esbuild + jsdom
npm run build:lists       # filters  -> VOID/Filters/compiled/*.json
npm run build:extension   # sources  -> VOID/SafariExtension/Resources/{background,content,rules}
python3 VOID/Scripts/generate-xcodeproj.py
```

`generate-xcodeproj.py` is not optional: the project file is generated from the
source tree, so a new Swift file is picked up by re-running it. CI runs
`validate-xcodeproj.py`, which fails if the committed project and the tree
disagree.

Then either open `VOID/VOID.xcodeproj` and press Run, or build from the CLI:

```bash
xcodebuild -project VOID/VOID.xcodeproj \
           -scheme VOID \
           -configuration Release \
           -destination 'generic/platform=macOS' \
           -derivedDataPath build/DerivedData \
           CODE_SIGNING_ALLOWED=NO \
           build
```

The app lands in `build/DerivedData/Build/Products/Release/VOID.app`.

## Signing

The CI artefact is **unsigned**, and Safari will not enable an unsigned
extension. There are two supported ways to get a working build.

### A. With a paid Apple Developer team (recommended)

1. Open `VOID/VOID.xcodeproj`.
2. Select the `VOID` target → Signing & Capabilities → set your Team. Repeat for
   `VOIDExtension`.
3. Xcode registers `com.void.adblock`, `com.void.adblock.Extension` and the app
   group `group.com.void.adblock` in your account automatically.
4. Run. Xcode installs the app in DerivedData and Safari picks the extension up
   immediately.

### B. With a free Apple ID (local development only)

Free provisioning does not support app groups or the sandbox combination VOID
ships with. For local use, build without entitlements so both bundles share
`~/Library/Application Support/VOID`:

```bash
xcodebuild -project VOID/VOID.xcodeproj -scheme VOID -configuration Debug \
  -destination 'platform=macOS' \
  CODE_SIGN_IDENTITY="-" \
  CODE_SIGN_ENTITLEMENTS="" \
  ENABLE_APP_SANDBOX=NO \
  build
```

Set your personal team in Xcode first (`Signing & Capabilities` → Team), then
replace `CODE_SIGN_IDENTITY="-"` with `CODE_SIGN_IDENTITY="Apple Development"` if
Xcode asks for a valid identity. Consequences, stated plainly:

- No sandbox and no app group: statistics are shared through
  `~/Library/Application Support/VOID` instead of the group container.
- Not distributable, not notarised, and not something to hand to another person.

## Distributing

VOID is not notarised. A build for other people needs: a Developer ID
Application certificate, `codesign --deep --options runtime` on the app (which
signs the appex too), a `notarytool submit` round trip, and a `stapler` pass.
None of that is set up in this repository, and the CI artefact must not be
presented as a distributable release.

## Reproducibility

- `filterc` writes `generatedAt` from `SOURCE_DATE_EPOCH` when set, so list
  builds can be byte-identical.
- The Xcode project is generated deterministically; running the generator twice
  produces the same file.
- The app bundle is not bit-reproducible (Xcode embeds timestamps and signing
  data), which is normal and not worth fighting.

## Build artefacts

`macos-build.yml` uploads `artifacts/` (the `.app` zipped, the `.appex`, the
compiled rules, and test logs) with a 14-day retention. Download it from the
Actions run page; no artefact is committed to the repository.
