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

# On failure, bring the previously installed engine back up: an aborted update
# must never leave the phone without a running daemon.
restart_old() {
    if [ -x "$MODPATH/bin/cellguardctl" ]; then
        "$MODPATH/bin/cellguardctl" daemon start >/dev/null 2>&1
    fi
}

fail() { echo "RESULT=error"; echo "ERROR=$1"; restart_old; exit 1; }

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

# Stop the daemon only. The kernel rules stay installed during the swap so the
# protection is never interrupted, and rules.conf / interfaces.conf are left
# untouched: an update must not reset the user configuration.
if [ -x "$MODPATH/bin/cellguardctl" ]; then
    "$MODPATH/bin/cellguardctl" daemon stop >/dev/null 2>&1
fi
sleep 1

rm -rf "$TMP" "$OLD"
mkdir -p "$TMP" || fail mkdir_failed
"$UNZIP" -o -q "$ZIP" -d "$TMP" || fail unzip_failed

grep -q '^id=cellguard$' "$TMP/module.prop" 2>/dev/null || fail bad_module
[ -f "$TMP/bin/cellguardctl" ] || fail missing_engine
[ -f "$TMP/bin/cellguardd" ] || fail missing_daemon

chmod 755 "$TMP" "$TMP/bin"
chmod 644 "$TMP/module.prop" 2>/dev/null
chmod 755 "$TMP/bin/cellguardctl" "$TMP/bin/cellguardd" "$TMP/bin/cellguard-install.sh" 2>/dev/null
chmod 755 "$TMP"/*.sh 2>/dev/null

if [ -d "$MODPATH" ]; then
    mv "$MODPATH" "$OLD" || fail swap_failed
fi
if ! mv "$TMP" "$MODPATH"; then
    # Put the previous module back and restart it.
    [ -d "$OLD" ] && mv "$OLD" "$MODPATH" 2>/dev/null
    fail swap_failed
fi
rm -rf "$OLD"

rm -f "$MODPATH/disable" "$MODPATH/remove"
mkdir -p "$STATE"
chmod 700 "$STATE"

"$MODPATH/bin/cellguardctl" daemon start >/dev/null 2>&1
"$MODPATH/bin/cellguardctl" apply force >/dev/null 2>&1
STATUS=$("$MODPATH/bin/cellguardctl" status 2>/dev/null)

echo "RESULT=ok"
echo "MODULE=$MODPATH"
echo "SHA256=$SHA"
# Reported so the app can prove the user configuration survived the update.
echo "STATE_ENABLED=$(echo "$STATUS" | grep '^enabled=' | head -n 1 | cut -d= -f2)"
echo "STATE_MODE=$(echo "$STATUS" | grep '^mode=' | head -n 1 | cut -d= -f2)"
echo "STATE_BLOCKED=$(echo "$STATUS" | grep '^blocked_uids=' | head -n 1 | cut -d= -f2)"
