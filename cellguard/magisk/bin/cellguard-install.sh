#!/system/bin/sh
# Install or update the CELLGUARD engine from an APK-provided module zip.
# usage: cellguard-install.sh <zip-path> <expected-sha256>
set -u

ZIP=${1:-}
EXPECT=${2:-}
MODPATH=/data/adb/modules/cellguard
TMP=/data/adb/modules/cellguard.new
OLD=/data/adb/modules/cellguard.old
STATE=/data/adb/cellguard

fail() { echo "RESULT=error"; echo "ERROR=$1"; exit 1; }

[ -n "$ZIP" ] || fail missing_zip
[ -n "$EXPECT" ] || fail missing_checksum
case "$ZIP" in
    /data/*) : ;;
    *) fail bad_path ;;
esac
case "$ZIP" in
    *"'"*|*" "*) fail bad_path ;;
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

# Stop the current engine before touching its files.
if [ -x "$MODPATH/bin/cellguardctl" ]; then
    "$MODPATH/bin/cellguardctl" daemon stop >/dev/null 2>&1
    "$MODPATH/bin/cellguardctl" panic >/dev/null 2>&1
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
mv "$TMP" "$MODPATH" || fail swap_failed
rm -rf "$OLD"

rm -f "$MODPATH/disable" "$MODPATH/remove"
mkdir -p "$STATE"
chmod 700 "$STATE"

"$MODPATH/bin/cellguardctl" daemon start >/dev/null 2>&1
"$MODPATH/bin/cellguardctl" apply force >/dev/null 2>&1

echo "RESULT=ok"
echo "MODULE=$MODPATH"
echo "SHA256=$SHA"
