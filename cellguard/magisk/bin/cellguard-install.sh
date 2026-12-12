#!/system/bin/sh
# Install or update the CELLGUARD engine from an APK-provided module zip.
# usage: cellguard-install.sh <zip-path> <expected-sha256>
#
# The update is transactional: the previous module is kept until the new engine
# has proven, on this device, that it can start its daemon, apply the saved
# configuration and read back a complete and stable status. Anything less rolls
# the previous engine back and says so.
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

key_of() { printf '%s\n' "$2" | grep "^$1=" | head -n 1 | cut -d= -f2-; }

# --- engine validation -------------------------------------------------------
# A "version" answer only proves that the interpreter could read the script. The
# engine is valid when it has proven all of the following on the real kernel:
#   1. its daemon starts and reports daemon=1,
#   2. apply force succeeds (RESULT=ok),
#   3. a fresh status is complete (RESULT=ok, END=ok), stable and daemon-backed,
#   4. the rules it announces match the configuration it was given, in every
#      family whose backend exists.
VSTEP=none
# 1 once the installed module has been moved aside: only then is there something
# to roll back to.
SWAPPED=0
validate_engine() { # validate_engine <module-dir>
    dir=$1
    ctl="$dir/bin/cellguardctl"

    VSTEP=version
    [ "$(key_of RESULT "$("$ctl" version 2>/dev/null)")" = "ok" ] || return 1

    VSTEP=daemon_start
    [ "$(key_of daemon "$("$ctl" daemon start 2>/dev/null)")" = "1" ] || return 1

    VSTEP=apply
    out=$("$ctl" apply force 2>/dev/null)
    [ "$(key_of RESULT "$out")" = "ok" ] || return 1

    VSTEP=status
    st=$("$ctl" status 2>/dev/null)
    [ "$(key_of RESULT "$st")" = "ok" ] || return 1
    [ "$(key_of END "$st")" = "ok" ] || return 1
    [ "$(key_of snapshot "$st")" = "stable" ] || return 1
    [ "$(key_of daemon "$st")" = "1" ] || return 1

    VSTEP=rules
    blocked=$(key_of blocked_uids "$st")
    case "$blocked" in ''|*[!0-9]*) return 1 ;; esac
    nif=0
    for _i in $(key_of cell_ifaces "$st"); do nif=$((nif + 1)); done
    if [ "$blocked" -gt 0 ] && [ "$nif" -gt 0 ]; then
        want=$((blocked * nif))
        [ "$(key_of rules_v4 "$st")" = "$want" ] || return 1
        [ "$(key_of jump_v4 "$st")" = "1" ] || return 1
        if [ "$(key_of ip6tables "$st")" = "1" ]; then
            [ "$(key_of rules_v6 "$st")" = "$want" ] || return 1
            [ "$(key_of jump_v6 "$st")" = "1" ] || return 1
        fi
    fi
    VSTEP=none
    return 0
}

# --- rollback ---------------------------------------------------------------
# The previous engine is restored, restarted and re-validated. The backup is only
# dropped when it has answered for itself; otherwise it is kept for diagnosis and
# the caller is told the rollback did not complete.
rollback() {
    reason=$1
    # Nothing was swapped: the installed module was never touched, there is no
    # backup to restore and nothing to claim.
    if [ "$SWAPPED" != "1" ]; then
        rm -rf "$TMP" 2>/dev/null
        echo "RESULT=error"
        echo "ERROR=$reason"
        echo "FAILED_STEP=$VSTEP"
        echo "ROLLBACK=not_needed"
        exit 1
    fi
    RB_STEP=stop_new
    if [ -x "$MODPATH/bin/cellguardctl" ]; then
        "$MODPATH/bin/cellguardctl" daemon stop >/dev/null 2>&1
    fi
    RB_STEP=restore
    # Keep the failed engine for diagnosis before it is replaced.
    rm -rf "$TMP" 2>/dev/null
    [ -d "$MODPATH" ] && cp -r "$MODPATH" "$TMP" 2>/dev/null
    rm -rf "$MODPATH" 2>/dev/null
    if [ -d "$OLD" ]; then
        mv "$OLD" "$MODPATH" 2>/dev/null || RB_STEP=restore_failed
    else
        RB_STEP=restore_failed
    fi
    if [ "$RB_STEP" = "restore" ]; then
        RB_STEP=restart_old
        if [ -x "$MODPATH/bin/cellguardctl" ]; then
            [ "$(key_of daemon "$("$MODPATH/bin/cellguardctl" daemon start 2>/dev/null)")" = "1" ] ||
                RB_STEP=restart_old_failed
        else
            RB_STEP=no_old_engine
        fi
    fi
    if [ "$RB_STEP" = "restart_old" ]; then
        RB_STEP=verify_old
        old_st=$("$MODPATH/bin/cellguardctl" status 2>/dev/null)
        [ "$(key_of END "$old_st")" = "ok" ] || RB_STEP=verify_old_failed
    fi
    echo "RESULT=error"
    echo "ERROR=$reason"
    echo "FAILED_STEP=$VSTEP"
    if [ "$RB_STEP" = "verify_old" ]; then
        echo "ROLLBACK=ok"
        rm -rf "$OLD" "$TMP" 2>/dev/null
    else
        echo "ROLLBACK=failed"
        echo "ROLLBACK_STEP=$RB_STEP"
        # Keep everything that can explain what happened.
        echo "DIAG_MODULE=$MODPATH"
        echo "DIAG_BACKUP=$OLD"
        echo "DIAG_NEW=$TMP"
        echo "DIAG_LOG=$STATE/daemon.log"
    fi
    exit 1
}

fail() { rollback "$1"; }

[ -n "$ZIP" ] || fail missing_zip
[ -n "$EXPECT" ] || fail missing_checksum
# Absolute path, and nothing but path characters: the SHA-256 below is the
# integrity gate, this check only prevents argument injection.
case "$ZIP" in
    /*) : ;;
    *) fail bad_path ;;
esac
case "$ZIP" in
    *[!A-Za-z0-9/._-]*) fail bad_path ;;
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

# An interrupted earlier update may have left the module directory missing while
# its backup survived: put the backup back before anything else, so the phone is
# never left without an engine.
if [ ! -d "$MODPATH" ] && [ -d "$OLD" ]; then
    mv "$OLD" "$MODPATH" 2>/dev/null
    if [ -x "$MODPATH/bin/cellguardctl" ]; then
        "$MODPATH/bin/cellguardctl" daemon start >/dev/null 2>&1
    fi
fi
rm -rf "$TMP" 2>/dev/null

# A configuration is needed to validate the engine. A fresh install has none:
# bootstrap the canonical "protection off" file. An existing one is never touched.
if [ ! -f "$STATE/rules.conf" ]; then
    mkdir -p "$STATE" 2>/dev/null
    printf 'CELLGUARD 1\nenabled=0\nmode=reject\n' > "$STATE/rules.conf" 2>/dev/null
fi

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

# Stop the old daemon only now: the kernel rules stay installed during the swap,
# so protection is never interrupted, and rules.conf is left untouched.
if [ -x "$MODPATH/bin/cellguardctl" ]; then
    "$MODPATH/bin/cellguardctl" daemon stop >/dev/null 2>&1
fi

# The old module stays in $OLD until the new one has proven itself.
if [ -d "$MODPATH" ]; then
    mv "$MODPATH" "$OLD" || fail swap_failed
    SWAPPED=1
fi
if ! mv "$TMP" "$MODPATH"; then
    fail swap_failed
fi
SWAPPED=1
rm -f "$MODPATH/disable" "$MODPATH/remove"
mkdir -p "$STATE"
chmod 700 "$STATE"

# Proof, on this device, that the new engine protects as the configuration asks.
if ! validate_engine "$MODPATH"; then
    fail new_engine_unproven
fi

# Validated: the previous module can go.
rm -rf "$OLD" 2>/dev/null

VERSION_OUT=$("$MODPATH/bin/cellguardctl" version 2>/dev/null)
STATUS=$("$MODPATH/bin/cellguardctl" status 2>/dev/null)

echo "RESULT=ok"
echo "MODULE=$MODPATH"
echo "SHA256=$SHA"
echo "VERSION=$(key_of version "$VERSION_OUT")"
# The engine was validated end to end, so its last apply is a proven fact.
echo "APPLY=ok"
echo "APPLY_ERROR="
# Reported so the app can prove the user configuration survived the update.
echo "STATE_ENABLED=$(key_of enabled "$STATUS")"
echo "STATE_MODE=$(key_of mode "$STATUS")"
echo "STATE_BLOCKED=$(key_of blocked_uids "$STATUS")"
exit 0
