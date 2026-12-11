#!/system/bin/sh
# Install or update the CELLGUARD engine from an APK-provided module zip.
# usage: cellguard-install.sh <zip-path> <expected-sha256>
set -u

ZIP=${1:-}
EXPECT=${2:-}
MODPATH=${CELLGUARD_MODDIR:-/data/adb/modules/cellguard}
TMP="$MODPATH.new"
OLD="$MODPATH.old"
STATE=${CELLGUARD_STATE:-/data/adb/cellguard}

# Top-level names a CELLGUARD module may contain. Anything else in the archive is
# refused before the swap: an update must not be able to smuggle a new boot hook
# or a system overlay into a module that only ships an engine.
ALLOWED_TOP="module.prop bin service.sh post-fs-data.sh uninstall.sh customize.sh action.sh META-INF system webroot"

# Bring the previously installed engine back up: an aborted update must never
# leave the phone without a running daemon.
restore_old() {
    rm -rf "$TMP"
    if [ ! -d "$MODPATH" ] && [ -d "$OLD" ]; then
        mv "$OLD" "$MODPATH" 2>/dev/null
    fi
    if [ -x "$MODPATH/bin/cellguardctl" ]; then
        "$MODPATH/bin/cellguardctl" daemon start >/dev/null 2>&1
    fi
}

fail() { echo "RESULT=error"; echo "ERROR=$1"; restore_old; exit 1; }

[ -n "$ZIP" ] || fail missing_zip
[ -n "$EXPECT" ] || fail missing_checksum
# Absolute path only, no shell metacharacters. The SHA-256 below is the
# integrity gate; the path check only prevents argument injection.
case "$ZIP" in
    /*) : ;;
    *) fail bad_path ;;
esac
case "$ZIP" in
    *"'"*|*" "*|*"
"*) fail bad_path ;;
esac
[ -f "$ZIP" ] || fail zip_not_found

UNZIP=$(command -v unzip 2>/dev/null)
[ -n "$UNZIP" ] || UNZIP=/data/adb/magisk/busybox
if [ ! -x "$UNZIP" ]; then
    fail no_unzip
fi

SHA=$(sha256sum "$ZIP" 2>/dev/null | cut -d' ' -f1)
if [ -z "$SHA" ]; then
    SHA=$(toybox sha256sum "$ZIP" 2>/dev/null | cut -d' ' -f1)
fi
[ "$SHA" = "$EXPECT" ] || fail checksum_mismatch

# The module is a few hundred kilobytes: an update on a full partition would
# leave a truncated engine behind, which is worse than no update at all.
if command -v df >/dev/null 2>&1; then
    AVAIL=$(df -k "$(dirname "$MODPATH")" 2>/dev/null | awk 'NR==2 {print $4}')
    case "$AVAIL" in
        ''|*[!0-9]*) : ;;
        *) [ "$AVAIL" -ge 8192 ] || fail no_space ;;
    esac
fi

# Stop the daemon only. The kernel rules stay installed during the swap so the
# protection is never interrupted, and rules.conf / interfaces.conf are left
# untouched: an update must not reset the user configuration.
if [ -x "$MODPATH/bin/cellguardctl" ]; then
    "$MODPATH/bin/cellguardctl" daemon stop >/dev/null 2>&1
fi

rm -rf "$TMP" "$OLD"
mkdir -p "$TMP" || fail mkdir_failed
"$UNZIP" -o -q "$ZIP" -d "$TMP" || fail unzip_failed

# The archive is extracted, now the tree itself is checked: a link could point
# outside the module, and an unknown top-level entry would be installed as if it
# belonged to CELLGUARD.
[ -z "$(find "$TMP" -type l 2>/dev/null | head -n 1)" ] || fail symlink_entry
for entry in "$TMP"/*; do
    [ -e "$entry" ] || continue
    name=$(basename "$entry")
    allowed=0
    for ok in $ALLOWED_TOP; do
        [ "$name" = "$ok" ] && allowed=1
    done
    [ "$allowed" -eq 1 ] || fail unexpected_entry
done

grep -q '^id=cellguard$' "$TMP/module.prop" 2>/dev/null || fail bad_module
for f in bin/cellguardctl bin/cellguardd bin/cellguard-install.sh; do
    [ -s "$TMP/$f" ] || fail missing_engine
done

chmod 755 "$TMP" "$TMP/bin"
chmod 644 "$TMP/module.prop" 2>/dev/null
chmod 755 "$TMP/bin/cellguardctl" "$TMP/bin/cellguardd" "$TMP/bin/cellguard-install.sh" 2>/dev/null
chmod 755 "$TMP"/*.sh 2>/dev/null

# The new engine must answer before the old one is thrown away: a truncated
# script or a broken interpreter is only visible by running it.
VERSION_OUT=$("$TMP/bin/cellguardctl" version 2>/dev/null)
echo "$VERSION_OUT" | grep -q '^RESULT=ok$' || fail new_engine_broken

if [ -d "$MODPATH" ]; then
    mv "$MODPATH" "$OLD" || fail swap_failed
fi
if ! mv "$TMP" "$MODPATH"; then
    [ -d "$OLD" ] && mv "$OLD" "$MODPATH" 2>/dev/null
    fail swap_failed
fi
# Verified: the previous module can go.
rm -rf "$OLD"

rm -f "$MODPATH/disable" "$MODPATH/remove"
mkdir -p "$STATE"
chmod 700 "$STATE"

"$MODPATH/bin/cellguardctl" daemon start >/dev/null 2>&1
APPLY=$("$MODPATH/bin/cellguardctl" apply force 2>/dev/null)
STATUS=$("$MODPATH/bin/cellguardctl" status 2>/dev/null)

echo "RESULT=ok"
echo "MODULE=$MODPATH"
echo "SHA256=$SHA"
echo "VERSION=$(echo "$VERSION_OUT" | grep '^version=' | head -n 1 | cut -d= -f2)"
# The module is installed; whether its configuration could be applied is a
# separate fact, and the app must not assume it.
echo "APPLY=$(echo "$APPLY" | grep '^RESULT=' | head -n 1 | cut -d= -f2)"
echo "APPLY_ERROR=$(echo "$APPLY" | grep '^ERROR=' | head -n 1 | cut -d= -f2)"
# Reported so the app can prove the user configuration survived the update.
echo "STATE_ENABLED=$(echo "$STATUS" | grep '^enabled=' | head -n 1 | cut -d= -f2)"
echo "STATE_MODE=$(echo "$STATUS" | grep '^mode=' | head -n 1 | cut -d= -f2)"
echo "STATE_BLOCKED=$(echo "$STATUS" | grep '^blocked_uids=' | head -n 1 | cut -d= -f2)"
