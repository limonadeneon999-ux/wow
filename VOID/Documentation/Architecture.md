# Architecture

## Constraints that shaped every decision

Safari is not Chromium. Three facts drive the design:

1. **There is no blocking `webRequest` API.** A Safari web extension can observe
   requests but cannot cancel them at that point. What actually prevents a
   download is the declarative layer: content-blocker JSON
   (`WKContentRuleList`) and Declarative Net Request rulesets, both evaluated
   by WebKit before the request leaves the browser.
2. **Content scripts do not run in cross-origin iframes** unless the user grants
   that frame access. VOID therefore treats each frame as a separate, optional
   unit of work instead of assuming it can see the whole page.
3. **Safari terminates background contexts aggressively.** State cannot live in
   memory across navigations. Anything that must survive is written to
   `browser.storage.local` and to the app-group container.

## Layers

```
┌──────────────────────────────────────────────────────────────────────┐
│ VOID.app  (SwiftUI, macOS 14+)                                       │
│   dashboard · per-site control · lists · custom rules · diagnostics   │
│   owns the rule pack store, the statistics store, the exception store │
└───────────────▲──────────────────────────────┬───────────────────────┘
                │ native messaging             │ app group (JSON files)
┌───────────────┴──────────────────────────────▼───────────────────────┐
│ Safari web extension (MV3)                                           │
│   background service worker                                          │
│     · DNR session rules (per-site pauses, custom rules)               │
│     · matched-rule polling → per-site attribution                     │
│     · badge, alarms, statistics aggregation                           │
│   content script (per frame, document_start)                          │
│     · cosmetic selectors    · heuristic classifier                    │
│     · container cleanup     · bounded scheduler                       │
└──────────────────────────────────────────────────────────────────────┘
                │ declarative rules (evaluated by WebKit)
┌───────────────▼──────────────────────────────────────────────────────┐
│ WebKit                                                               │
│   content blocker ruleset (css-display-none, block, ignore-previous)  │
│   DNR static ruleset (block, allow, redirect, modify-headers)         │
└──────────────────────────────────────────────────────────────────────┘
```

## Why two declarative engines instead of one

`WKContentRuleList` and DNR overlap but are not interchangeable:

| Capability | Content blocker | DNR |
| --- | --- | --- |
| `css-display-none` | yes | no |
| Block by resource type | yes | yes |
| Redirect to a local resource | no | yes |
| Strip a request header | no | yes (`modifyHeaders`) |
| Per-site allow rule | yes | yes |
| Compiled by | the app (Swift) | the extension |
| Rule limit | 150 000 per list (Apple) | 30 000 static per extension, 5 000 session |

VOID uses **both**: cosmetic rules go through the content blocker list, where
`css-display-none` lives, and network rules go through DNR, where redirects and
header edits are possible. `tools/filterc` emits both artefacts from one filter
syntax so the two can never drift apart.

The app compiles and validates the content blocker list itself
(`ContentBlockerCompiler` in `VOIDCore`); the extension ships the DNR ruleset as
a static resource and keeps only the small dynamic part (pauses, custom rules)
in session rules, which Safari clears on quit — an exception cannot outlive the
session that created it.

## Rule packs: versioned, validated, reversible

A rule pack is a directory of three files plus a manifest:

```
Rules/<version>/
├── manifest.json            counts, per-source hashes, diagnostics, budgets
├── void-content-blocker.json
└── void-dnr.json
```

`RulePackStore.install` never overwrites the active pack. It writes a new
version directory, re-validates both artefacts (schema, duplicate IDs, conflicting
allow/block pairs, per-source SHA-256), and only then flips `active`. A pack that
fails validation stays on disk but is never activated, and the previous active
pack keeps working. `rollback(to:)` reactivates an older version, which is the
recovery path if a list update breaks a site.

Budgets are enforced at install time, not at compile time: 60 000 content-blocker
rules and 12 000 DNR rules are far below Apple's ceilings, which leaves room for
Safari's own overhead and keeps rule matching fast on large pages.

## The three engines

### Network

`tools/filterc` parses filter syntax, drops what Safari cannot express, and
reports each drop with a reason (`diagnostics` in the manifest). Examples of
dropped syntax: `$removeparam` (Safari has no equivalent that is safe to
emulate), scriptlet injection (`$script`), and `##+js(...)` cosmetic actions.

### Cosmetic

Compiled selectors are deduplicated across sources and served to the content
script once per hour. The content script applies them with `querySelectorAll`
on same-origin frames only, writes one shared `<style>` element, and marks
elements with `data-void-hidden` so the cleanup pass and the UI can tell what
VOID did.

### Heuristic (the part that is not a blocklist)

Unknown ad slots are scored on structure:

| Signal | Example | Weight |
| --- | --- | --- |
| Ad tokens in class/id/`data-*` | `ad-slot`, `sponsored`, `dfp` | high |
| Explicit marker | `data-ad-unit`, `aria-label="advertisement"` | decisive |
| Geometry | 300×250, 970×90, 728×90 | medium |
| Single image link, no text | clickable banner | medium |
| Same-origin iframe with ad-sized box | embedded slot | medium |
| Real content inside | paragraphs, lists, forms | negative |

The verdict is a score with reasons, not a boolean from a black box. Elements
below the threshold are left alone, and the UI can show why a decision was made.
The threshold is per aggressiveness setting (`balanced` is the default).

A **bounded page walk** covers content the mutation observer never sees — an ad
rendered 8 000 nodes down a long article, or content inserted before the script
attached. The walk resumes across chunks (8 ms or 600 nodes per chunk, 40 chunks
per burst, repeated on scheduled sweeps), and a `WeakMap` of judged elements with
their child count means a second pass costs a lookup rather than a
classification.

## Why no Core ML model

A local classifier was prototyped and rejected for the default build:

- **Input is tiny.** About a dozen numeric features and a few token sets. A
  gradient-boosted tree or a 3-layer network adds nothing over an explicit score
  that a user can read, debug and argue with.
- **Latency budget is single-digit milliseconds per page**, shared with
  everything else WebKit is doing. Loading a Core ML model into a content script
  context is not possible at all — it would have to live in the app or a native
  handler, which means a round trip per uncertain element.
- **Explainability.** "Hidden because `data-ad-unit` is present" is auditable;
  "hidden because the model said 0.83" is not.

What would change the verdict: a labelled corpus of real false positives and
false negatives large enough to show a measurable gap between the heuristic and
a model, plus a native path that keeps per-element cost under ~0.1 ms. Neither
exists today, so shipping a model would be decoration.

## Who owns the rules at runtime

The extension ships a static DNR ruleset so filtering works before the app has
ever run. Once the app answers the bridge, its **active pack wins**: the service
worker asks for `activePack`, receives the pack's DNR rules and cosmetic rules as
JSON, and installs the network rules as session rules (renumbered from
2 000 000, capped at 4 000 entries). The static ruleset stays enabled as a
baseline, so an app that is not running, not signed, or not installed never
leaves the user unprotected.

That is what makes importing, activating and rolling back a pack take effect in
Safari instead of only in the app's own store. `refresh-rules` re-reads the pack,
which is what the popup and the settings screen call after an import.

## Data flow for one blocked ad

```
WebKit matches a DNR rule
  → background polls getMatchedRules (alarm, 1 min)
    → delta per tab, host attributed from the ruleset index
      → state.stats updated, persisted to storage.local
        → native message { action: "recordEvents" }
          → Swift handler → StatsStore (JSONL + snapshot)
            → dashboard reads snapshot on refresh
```

Element-level blocks follow the same path from the content script, with
`kind: cosmetic | heuristic` and the reason string. Nothing is reported unless it
actually happened: if `getMatchedRules` is unavailable (it is optional in
Safari), the dashboard shows network attribution as unavailable instead of
guessing.

## Repository conventions

- `VOIDCore` is platform-independent and must not import WebKit or SwiftUI, so
  it can be tested with SwiftPM on any machine.
- The Xcode project is generated (`VOID/Scripts/generate-xcodeproj.py`) and
  validated (`validate-xcodeproj.py`). CI fails if the committed project does not
  match the source tree.
- Extension sources are plain ES modules bundled by `esbuild`; there is no
  framework runtime in the shipped content script.
