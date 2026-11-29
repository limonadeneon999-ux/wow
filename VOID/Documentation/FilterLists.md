# Filter lists

## What ships in the app bundle

Four sources, all authored for VOID and MIT licensed:

| Source | Rules | Purpose |
| --- | --- | --- |
| `void-base` | 280 network | Ad exchanges, ad servers, ad SDKs, popup/ad-redirect hosts |
| `void-privacy` | 126 network | Analytics, trackers, pixels, fingerprinting endpoints |
| `void-cosmetic` | 154 cosmetic | Ad containers, sticky/floating slots, sponsored blocks |
| `void-annoyances` | 42 cosmetic | Cookie walls, newsletter modals, sticky banners |

Compiled result for the bundled pack: **597 content-blocker rules** and
**401 network rules**. Both are far below the enforced budgets (60 000 / 12 000),
so there is room to grow without touching rule-matching performance.

Everything in these lists is hand-checked. They are deliberately conservative:
a rule that plausibly breaks a site belongs in `void-annoyances` or does not
ship at all.

## Optional remote lists

`VOID/Filters/filters.config.json` also declares EasyList, EasyPrivacy and two
optional regional/annoyance lists. They are **not** compiled into the bundled
pack: they carry their own licences and are only compiled when you run

```bash
node tools/filterc/src/cli.js --config VOID/Filters/filters.config.json --include-remote
```

or when you import them from the app (Settings → Lists). Importing writes a new
rule pack version; the previous one stays available for rollback.

## What the compiler can and cannot express

`tools/filterc` reads ABP-compatible syntax and emits both Safari artefacts.

Supported:

- `||domain^`, `|https://exact|`, plain substrings and `/regex/` patterns.
- Options: `third-party`, `~third-party`, `script`, `image`, `stylesheet`,
  `media`, `font`, `subdocument`, `document`, `xmlhttprequest`, `websocket`,
  `ping`, `object`, `popup`, `~<type>`, `important`.
- Exceptions with `@@`, including `@@||site^$document` allow rules.
- Cosmetic rules: `##selector`, `domain.com##selector`, `#@#` exceptions.
- Comments, `!` metadata headers, `[Adblock Plus 2.0]` headers.

Dropped with a diagnostic (never silently mangled):

| Syntax | Why |
| --- | --- |
| `##+js(...)` scriptlets | Safari has no scriptlet injection; emulating it would mean shipping page script, which VOID will not do |
| `:has()`, `:has-text()`, `:xpath()`, procedural selectors | Not supported by WebKit's compiled selector path |
| `$removeparam`, `$csp`, `$redirect` with a remote resource, `$replace` | No safe Safari equivalent at this layer |
| `$domain=` combined with types Safari cannot scope | Would over-block |
| Regex longer than 1024 characters | Content-blocker trigger limit |

Each drop increments a named counter in the manifest's `diagnostics` object, so a
list that is mostly incompatible is visible instead of looking like it worked.

## Importing a list

1. Settings → Lists → **Import file…** (or paste a URL and choose *Download*).
2. VOID parses, validates and compiles it into a new pack version.
3. The pack is activated only if validation passes: schema, duplicate rule IDs,
   conflicting allow/block pairs for the same trigger, per-source SHA-256.
4. If something looks wrong, **Rollback** restores the previous version.
5. The extension re-reads the active pack over the native bridge, so the change
   applies in Safari without reinstalling anything.

Remote imports are fetched over HTTPS only. There is no signature infrastructure
for third-party lists, so treat an imported list like any downloaded file: the
validation step protects against malformed rules, not against a list author who
intends to break sites.

## Adding rules to the repository

1. Edit the `.txt` file in `VOID/Filters/sources/`.
2. `npm run build:lists`
3. `npm test` — the compiler tests cover parsing, translation and budgets.
4. Commit both the source and the regenerated `VOID/Filters/compiled/*.json`.

The CI `--check` mode fails when compiled output is stale relative to sources.

## Rule design guidelines

- Block the ad *server*, not the ad *host page*.
- Never block a whole CDN used for legitimate assets.
- Prefer a specific path (`||example.com/ads/`) over a whole domain when the
  domain also serves content.
- Cosmetic rules must target containers that are ads by construction
  (`.ad-slot`, `[data-ad-unit]`), not layout classes that happen to be nearby.
- Anything that hides content behind a login or a paywall is out of scope.
