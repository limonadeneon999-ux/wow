# Limitations

Stated plainly, because a blocker that overpromises is worse than one that is
honest about its edges.

## What VOID cannot do, on any Mac

| Limitation | Why |
| --- | --- |
| Remove YouTube / Twitch video ads served from the same stream | The ad is stitched into the video payload by the same origin. Safari exposes no API to modify media segments. VOID removes page-level ads and trackers around the player, and leaves the player alone. |
| Block requests observed after the fact | Safari has no blocking `webRequest`. Only declarative rules prevent a download. |
| Filter inside cross-origin iframes without permission | Content scripts do not run there unless the user grants access to that frame. |
| Guarantee that no ad ever appears | Ads served from a site's own origin, styled like content, are indistinguishable from content without risking false positives. |
| Protect other apps | A Safari extension protects Safari. Mail, Music and third-party apps are out of scope. |
| Block server-side ad insertion (SSAI) in live streams | The ad never reaches the browser as a separate request. |
| Promise anti-adblock circumvention | Sites that detect blockers and withhold content are not worked around. Use the per-site pause. |

## What is not yet validated

| Item | Status |
| --- | --- |
| Behaviour inside Safari on a real Mac | **Not tested.** No macOS machine was available in this environment; the extension compiles and its bundle is verified, but enabling it in Safari and observing blocking is a manual step. |
| Performance on M3 Pro | **Not measured.** See [Performance.md](Performance.md). |
| Blocking rate on live sites | **Not measured.** The test suite uses local fixtures, not live traffic. |
| Signed / notarised distribution | **Not set up.** CI produces an unsigned artefact only. |
| Automatic list updates from a server | Not implemented by design; imports are manual or triggered from the app. |

## Known trade-offs

- **Conservative heuristics.** A block that scores below the threshold stays
  visible. On a site with unusual ad markup, VOID will miss ads rather than risk
  hiding an article.
- **Bounded work.** A very long page (20 000+ elements) may take several seconds
  to be fully walked on a slow machine. Ads in the already-walked part are hidden
  immediately; later ones arrive with the next chunk.
- **Pauses are session-scoped.** A per-site pause lives in DNR session rules,
  which Safari clears when it quits. This is deliberate: an exception cannot
  silently outlive the session that created it. Persisted exceptions are kept in
  the app's store and re-applied on launch.
- **Statistics are per host, not per URL.** This is a privacy choice, and it
  means the dashboard cannot tell you which page on a site served an ad.

## Where the numbers in the app come from

| Number | Source | Honest caveat |
| --- | --- | --- |
| Blocked (network) | `declarativeNetRequest.getMatchedRules`, polled per minute | Unavailable on some Safari versions; the UI says so instead of showing zero as success |
| Blocked (cosmetic / heuristic) | Content script events, sent when an element is actually hidden | Only same-origin frames report |
| Trackers | Network rules from `void-privacy` | A blocked tracker is counted once per match |
| Data saved | `network + tracker` × configurable average response size | An estimate, labelled as such |
| Protection score | Diagnostics checks on real on-disk state | An unknown state is a warning, never a pass |
