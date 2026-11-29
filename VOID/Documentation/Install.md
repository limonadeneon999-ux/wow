# Installing VOID

## 1. Get the app

**Option A — build it yourself.** Follow [Build.md](Build.md). This is the only
path that produces an extension Safari will actually enable.

**Option B — CI artefact.** Download `void-macos-build` from the latest green
run of *macOS build* in the Actions tab. It contains `VOID.app` (unsigned), the
extension bundle and the compiled rule files. It is useful for inspecting the
build; it will not load in Safari until you sign it.

## 2. Put it in place

```bash
unzip void-macos-build.zip
cp -R VOID.app /Applications/
open /Applications/VOID.app
```

Launching once matters: the app installs the bundled rule pack into its
container on first launch, so protection works before any network request.

If macOS refuses to open an unsigned build you produced yourself:

```bash
xattr -dr com.apple.quarantine /Applications/VOID.app
```

## 3. Enable the extension in Safari

1. Safari → **Settings** → **Extensions**.
2. Select **VOID** and tick the checkbox to enable it.
3. Safari asks for website access. Choose **Allow** for the sites you want
   protected. VOID needs the page to inject its cosmetic engine; see
   [Permissions.md](Permissions.md) for exactly what each level allows.
4. Open any page. The toolbar shows a VOID badge with today's count.

If VOID does not appear in the list: quit Safari completely (⌘Q), reopen it, and
check that the app is in `/Applications` (not in `~/Downloads` — Safari looks for
extensions in apps it has seen launched, and moving the app after enabling it
breaks the link).

## 4. Confirm it works

- Dashboard → **Protection** should show the active rule pack with a non-zero
  rule count (597 content-blocker rules and 401 network rules for the bundled
  pack).
- Open a page with a known ad server. The *Blocked* counter increases within a
  minute (network attribution is polled on an alarm).
- Open the popup: it shows today's totals, per-site pause, and the engine split.

If the counters stay at zero, read [Troubleshooting.md](Troubleshooting.md)
before assuming the blocker is broken: on some Safari versions
`getMatchedRules` is unavailable and only element-level blocks are counted.

## Uninstalling

Remove the app, then disable the extension in Safari settings. Statistics live in
the app-group container:

```bash
rm -rf ~/Library/Group\ Containers/group.com.void.adblock
```

Nothing is left behind anywhere else.
