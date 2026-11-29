# Troubleshooting

## VOID does not appear in Safari → Settings → Extensions

1. The app must be signed. An unsigned CI artefact is ignored by Safari. See
   [Build.md](Build.md#signing).
2. Launch the app at least once from `/Applications`. Safari lists extensions of
   apps it has seen running.
3. Quit Safari fully (⌘Q, not just closing the window) and reopen it.
4. `pluginkit -m -p com.apple.Safari.web-extension` lists registered extension
   plug-ins; VOID should appear. If it does not, the appex is not inside
   `VOID.app/Contents/PlugIns/`.
5. Check the app's signature: `codesign -dv --verbose=4 /Applications/VOID.app`
   and `codesign -dv /Applications/VOID.app/Contents/PlugIns/VOIDExtension.appex`.

## The extension is enabled but nothing is blocked

- Check the rule pack: dashboard → Protection. If it shows 0 rules, the bundled
  pack was not installed. Quit and relaunch the app once.
- Check website access: Safari → Settings → Extensions → VOID → *Edit Websites*.
  "Deny" on a site disables both cosmetic filtering and the content script.
- Network blocks show up within a minute (the poll alarm). Element blocks show up
  immediately on the page.
- If only network counts stay at zero while element counts move, the Safari
  version in use does not expose `getMatchedRules`. That is a Safari limitation,
  not a VOID failure, and the app says so in Diagnostics.

## A site is broken

1. Open the popup and pause VOID for that site. Confirm the site recovers.
2. Note the rule that caused it: Settings → Diagnostics → recent activity, or
   check the rules matched for that host.
3. Add an exception rather than disabling the blocker globally:
   `@@||example.com^$document` in Settings → Custom rules.
4. Report it with the *Report issue* button so it can become a permanent
   exception in `void-annoyances`.

## Videos do not play

Video ads and page-level overlays are different problems. If the player itself
breaks (black frame, no controls), pause VOID for the site. VOID never modifies
media elements on purpose; if it did, that is a bug worth reporting.

## The counters look wrong

- Counters are per host. Browsing ten pages of one site adds to one row.
- Network counts are deltas per tab; a reload does not double-count.
- Clearing statistics (Settings → Data) resets both the snapshot and the event
  log.

## The app shows "Network attribution unavailable"

`declarativeNetRequest.getMatchedRules` is optional in Safari. Without it, VOID
cannot know which rule matched, so it reports nothing rather than guessing. The
element-level engines keep working.

## Importing a list fails

The pack is rejected when validation fails. Diagnostics lists the reason:
`duplicate-rule-id`, `conflicting-rules`, `schema-mismatch`, or a hash mismatch
against the manifest. The previously active pack keeps working; nothing is lost.

## Rolling back

Settings → Lists → select the previous version → **Activate**. Or from the CLI:

```bash
ls ~/Library/Group\ Containers/group.com.void.adblock/Rules/
```

Each directory is a complete, self-contained pack.

## Collecting diagnostics for a bug report

Settings → Diagnostics → **Export report**. The export contains versions, rule
counts, validation results and the last events. It never contains page content or
full URLs.
