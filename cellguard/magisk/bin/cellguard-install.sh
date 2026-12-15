#!/system/bin/sh
# Install or update the CELLGUARD engine from an APK-provided module zip.
# usage: cellguard-install.sh <zip-path> <expected-sha256>
#
# The update is a transaction. The previous module is kept until the new engine
# has proven, on this device, that it can start its daemon, apply the saved
# configuration and answer with a complete, stable and coherent status whose
# rules match that configuration. Anything less is rolled back, the failing step
# is named, and the failed engine is kept for diagnosis.
set -u

ZIP=${1:-}
EXPECT=${2:-}
MODPATH=${CELLGUARD_MODDIR:-/data/adb/modules/cellguard}
TMP="$MODPATH.new"
OLD="$MODPATH.old"
STATE=${CELLGUARD_STATE:-/data/adb/cellguard}
RESCUE="$STATE/rescue"
# Where process identity is read. Overridable only so the tests can present a
# /proc that is unreadable or names a recycled PID; the shipped value is /proc.
PROC=${CELLGUARD_PROC:-/proc}

# Top-level names a CELLGUARD module may contain. Anything else in the archive is
# refused before the swap: an update must not be able to smuggle a new boot hook
# or a system overlay into a module that only ships an engine.
ALLOWED_TOP="module.prop bin service.sh post-fs-data.sh uninstall.sh customize.sh action.sh META-INF system webroot"

# --- reply parsing -----------------------------------------------------------
# A reply is a set of "key=value" lines plus records. A key that appears twice is
# ambiguous and refuses the reply: `grep | head -1` would silently pick one of two
# contradictory answers.
key_of() { printf '%s\n' "$2" | grep "^$1=" | head -n 1 | cut -d= -f2-; }

dup_keys() { # the keys that appear more than once
    printf '%s\n' "$1" | sed -n 's/^\([A-Za-z_][A-Za-z0-9_]*\)=.*/\1/p' | sort | uniq -d
}

# A reply that may be acted on: it must be complete and unambiguous.
reply_ok() { # reply_ok <text>
    [ "$(key_of RESULT "$1")" = "ok" ] || return 1
    [ -z "$(key_of ERROR "$1")" ] || return 1
    [ -z "$(dup_keys "$1")" ] || return 1
    return 0
}

# --- configuration the engine must have applied ------------------------------
# Read with the same grammar as the engine, independently of it: the installer
# compares what it asked for with what the engine reports, never the reverse.
CF_ENABLED=""
CF_MODE=""
CF_UIDS=""
CF_ERR=""
read_config() { # read_config <file>
    conf=$1
    CF_ENABLED=""
    CF_MODE=""
    CF_UIDS=""
    CF_ERR=""
    [ -f "$conf" ] || { CF_ERR="config_missing"; return 1; }
    [ -s "$conf" ] || { CF_ERR="config_empty"; return 1; }
    first=1
    while IFS= read -r line || [ -n "$line" ]; do
        case "$line" in
            ''|'#'*) continue ;;
        esac
        if [ "$first" = "1" ]; then
            first=0
            [ "$line" = "CELLGUARD 1" ] || { CF_ERR="bad_header"; return 1; }
            continue
        fi
        case "$line" in
            enabled=0|enabled=1)
                [ -z "$CF_ENABLED" ] || { CF_ERR="duplicate_enabled"; return 1; }
                CF_ENABLED=${line#enabled=}
                ;;
            mode=reject|mode=drop)
                [ -z "$CF_MODE" ] || { CF_ERR="duplicate_mode"; return 1; }
                CF_MODE=${line#mode=}
                ;;
            blocked=*)
                u=${line#blocked=}
                case "$u" in
                    ''|*[!0-9]*) CF_ERR="bad_uid"; return 1 ;;
                esac
                [ "$u" -ge 10000 ] || { CF_ERR="bad_uid"; return 1; }
                appid=$((u % 100000))
                [ "$appid" -ge 10000 ] && [ "$appid" -le 19999 ] || { CF_ERR="bad_uid"; return 1; }
                case " $CF_UIDS " in
                    *" $u "*) CF_ERR="duplicate_uid"; return 1 ;;
                esac
                CF_UIDS="$CF_UIDS $u"
                ;;
            *)
                CF_ERR="bad_line"
                return 1
                ;;
        esac
    done < "$conf"
    [ -n "$CF_ENABLED" ] || { CF_ERR="missing_enabled"; return 1; }
    # shellcheck disable=SC2034  # CF_ERR is the caller's diagnostic.
    [ -n "$CF_MODE" ] || { CF_ERR="missing_mode"; return 1; }
    # Canonical order, so the comparison with blocked_set is a set comparison.
    CF_UIDS=$(printf '%s\n' $CF_UIDS | sort -n | tr '\n' ' ' | sed 's/ $//')
    return 0
}

count_of() { # count_of <space separated list>
    set -- $1
    echo $#
}

# --- engine validation -------------------------------------------------------
# A "version" answer only proves that the interpreter could read the script. The
# engine is valid when it has proven all of the following on the real kernel:
#   1. its daemon starts and reports daemon=1,
#   2. apply force succeeds (exit code 0, RESULT=ok, no ERROR),
#   3. a fresh status is complete (RESULT=ok, END=ok), stable and daemon-backed,
#   4. it applies exactly the configuration it was given: enabled, mode, UID set,
#      and the rules those UIDs require in every family whose backend exists.
#
# validate_engine <module-dir> <proto>
#   proto=1: the engine must announce its configuration generation and its exact
#            UID set (1.0.10 and later).
#   proto=0: an engine that predates those keys is accepted without them.
#
# The protocol generation is a matter of reading the reply; it has nothing to do
# with the network proof. Both families are required in every case: a rollback
# that restores an engine able to filter only one family has not restored the
# protection, whatever its configuration format is.
VSTEP=none
# 1 once the installed module has been moved aside: only then is there something
# to roll back to.
SWAPPED=0
FAMILIES=""
FAILED_STEP_ORIG=none

validate_engine() { # validate_engine <module-dir> <proto>
    dir=$1
    proto=${2:-1}
    ctl="$dir/bin/cellguardctl"
    FAMILIES=""
    VERR=""

    VSTEP=version
    out=$("$ctl" version 2>/dev/null)
    [ $? -eq 0 ] || { VERR=engine_silent; return 1; }
    reply_ok "$out" || { VERR=engine_reply_invalid; return 1; }
    case "$(key_of version "$out")" in
        ''|*[!0-9.]*) VERR=engine_version_invalid; return 1 ;;
    esac

    VSTEP=daemon_start
    out=$("$ctl" daemon start 2>/dev/null)
    [ $? -eq 0 ] || { VERR=daemon_start_failed; return 1; }
    reply_ok "$out" || { VERR=daemon_start_failed; return 1; }
    [ "$(key_of daemon "$out")" = "1" ] || { VERR=daemon_start_failed; return 1; }

    # A family with no usable backend cannot be applied at all: the engine refuses
    # to build half a firewall. Asking first names the family instead of reporting
    # a generic apply failure.
    VSTEP=backends
    pre=$("$ctl" status 2>/dev/null)
    [ $? -eq 0 ] || { VERR=status_failed; return 1; }
    # The backends are read from this reply: it must be complete, not merely
    # well-formed, or a truncated status would look like a device with no backend.
    reply_ok "$pre" || { VERR=status_invalid; return 1; }
    [ "$(key_of END "$pre")" = "ok" ] || { VERR=status_invalid; return 1; }
    for fam in 4 6; do
        if [ "$fam" = "4" ]; then be=$(key_of iptables "$pre"); else be=$(key_of ip6tables "$pre"); fi
        [ "$be" = "1" ] || { VERR="v${fam}_backend_missing"; return 1; }
    done

    VSTEP=apply
    out=$("$ctl" apply force 2>/dev/null)
    [ $? -eq 0 ] || { VERR=apply_failed; return 1; }
    reply_ok "$out" || { VERR=apply_failed; return 1; }

    VSTEP=status
    st=$("$ctl" status 2>/dev/null)
    [ $? -eq 0 ] || { VERR=status_failed; return 1; }
    reply_ok "$st" || { VERR=status_invalid; return 1; }
    [ "$(key_of END "$st")" = "ok" ] || { VERR=status_truncated; return 1; }
    [ "$(key_of snapshot "$st")" = "stable" ] || { VERR=status_racy; return 1; }
    [ "$(key_of daemon "$st")" = "1" ] || { VERR=daemon_not_reported; return 1; }
    [ "$(key_of module "$st")" = "1" ] || { VERR=module_not_reported; return 1; }
    [ -z "$(key_of config_error "$st")" ] || { VERR=config_rejected; return 1; }

    VSTEP=config
    read_config "$STATE/rules.conf" || { VERR=config_invalid; return 1; }
    [ "$(key_of enabled "$st")" = "$CF_ENABLED" ] || { VERR=config_not_applied; return 1; }
    [ "$(key_of mode "$st")" = "$CF_MODE" ] || { VERR=config_not_applied; return 1; }
    uids=$(count_of "$CF_UIDS")
    [ "$CF_ENABLED" = "1" ] || uids=0
    [ "$(key_of blocked_uids "$st")" = "$uids" ] || { VERR=config_not_applied; return 1; }
    if [ "$proto" = "1" ]; then
        [ -n "$(key_of config_gen "$st")" ] || { VERR=config_not_applied; return 1; }
        # The exact UID set, not its size: a same-sized list is another
        # configuration. A disabled engine still holds the list it was given, or
        # "enable" would restore a different one.
        announced=$(key_of blocked_set "$st" | tr ',' ' ' | tr -s ' ' | sed 's/^ //; s/ $//')
        [ "$announced" = "$CF_UIDS" ] || { VERR=config_not_applied; return 1; }
    fi

    # Each family is proven, never assumed. A family that is missing, unreadable
    # or whose rules do not match is a refusal: an engine that cannot filter IPv6
    # is not "installed with a note", it is half a firewall.
    VSTEP=rules
    ifaces=$(key_of cell_ifaces "$st")
    nif=$(count_of "$ifaces")
    want=$((uids * nif))
    for fam in 4 6; do
        if [ "$fam" = "4" ]; then be=$(key_of iptables "$st"); else be=$(key_of ip6tables "$st"); fi
        if [ "$be" != "1" ]; then
            # No backend: this family cannot be filtered on this device, so it
            # cannot be proven either. It is reported, never counted as clean.
            [ "$(key_of "rules_v$fam" "$st")" = "?" ] || { VERR="v${fam}_state_unproven"; return 1; }
            [ "$(key_of "rules_dump_$fam" "$st")" = "0" ] || { VERR="v${fam}_state_unproven"; return 1; }
            VERR="v${fam}_backend_missing"
            return 1
        fi
        [ "$(key_of "rules_dump_$fam" "$st")" = "1" ] || { VERR="v${fam}_unreadable"; return 1; }
        [ "$(key_of "unparsed_v$fam" "$st")" = "0" ] || { VERR="v${fam}_unreadable"; return 1; }
        [ "$(key_of "foreign_jumps_v$fam" "$st")" = "0" ] || { VERR="v${fam}_foreign_jump"; return 1; }
        [ "$(key_of "rules_v$fam" "$st")" = "$want" ] || { VERR="v${fam}_rules_mismatch"; return 1; }
        if [ "$want" -gt 0 ]; then
            [ "$(key_of "jump_v$fam" "$st")" = "1" ] || { VERR="v${fam}_jump_missing"; return 1; }
            [ "$(key_of "chains_v$fam" "$st")" -ge 1 ] 2>/dev/null || { VERR="v${fam}_chain_missing"; return 1; }
        else
            [ "$(key_of "jump_v$fam" "$st")" = "0" ] || { VERR="v${fam}_jump_residual"; return 1; }
            [ "$(key_of "chains_v$fam" "$st")" = "0" ] || { VERR="v${fam}_chain_residual"; return 1; }
        fi
        FAMILIES="$FAMILIES v$fam"
    done
    [ -n "$FAMILIES" ] || { VERR=no_backend; return 1; }

    # A binary on PATH is not a working backend. The engine proves it can create
    # a chain, match by UID and by output interface, and remove what it made; a
    # family that fails that proof cannot be part of a successful install.
    VSTEP=selftest
    out=$("$ctl" selftest 2>/dev/null)
    [ $? -eq 0 ] || { VERR=selftest_failed; return 1; }
    [ "$(key_of RESULT "$out")" = "ok" ] || { VERR=selftest_failed; return 1; }
    for fam in $FAMILIES; do
        f=${fam#v}
        [ "$(key_of "owner_match_v$f" "$out")" = "1" ] || { VERR="v${f}_backend_unusable"; return 1; }
        [ "$(key_of "oif_match_v$f" "$out")" = "1" ] || { VERR="v${f}_backend_unusable"; return 1; }
    done
    VSTEP=none
    return 0
}

# --- daemon liveness ---------------------------------------------------------
# Read from the kernel's process table, never from the engine that is being
# replaced: an engine that cannot answer "daemon stop" may simply be broken, or
# its daemon may still be running.
#
# Three answers, because three situations exist:
#   alive    the recorded PID is a live cellguardd with the recorded start time
#   dead     the recorded PID is gone, is another program, or is another
#            instance with the same number (PID recycled)
#   unknown  the PID file or /proc could not be read: the state is not provable
#
# "unknown" is never folded into "dead": a process that cannot be inspected is
# not a process that is gone.
daemon_state() {
    if [ ! -e "$STATE/daemon.pid" ]; then
        echo dead
        return
    fi
    p=$(sed -n '1p' "$STATE/daemon.pid" 2>/dev/null)
    want=$(sed -n '2p' "$STATE/daemon.pid" 2>/dev/null)
    case "$p" in ''|*[!0-9]*) echo unknown; return ;; esac
    kill -0 "$p" 2>/dev/null || { echo dead; return; }
    if [ ! -r "$PROC/$p/cmdline" ] || [ ! -r "$PROC/$p/stat" ]; then
        echo unknown
        return
    fi
    c=$(tr '\000' ' ' < "$PROC/$p/cmdline" 2>/dev/null)
    case "$c" in
        '') echo unknown; return ;;
        *cellguardd*) : ;;
        *) echo dead; return ;;
    esac
    stline=$(sed 's/^.*) //' "$PROC/$p/stat" 2>/dev/null)
    [ -n "$stline" ] || { echo unknown; return; }
    pstate=$(printf '%s\n' "$stline" | cut -d' ' -f1)
    case "$pstate" in
        Z|X|x) echo dead; return ;;
    esac
    if [ -n "$want" ]; then
        st=$(printf '%s\n' "$stline" | cut -d' ' -f20)
        case "$st" in ''|*[!0-9]*) echo unknown; return ;; esac
        [ "$st" = "$want" ] || { echo dead; return; }
    fi
    echo alive
}

daemon_alive() { [ "$(daemon_state)" = "alive" ]; }

# --- rescue ------------------------------------------------------------------
# A directory that must not be deleted is moved into the state directory, where
# the diagnostics live. Nothing is ever overwritten: each rescue has its own name.
rescue() { # rescue <dir> <label>
    [ -d "$1" ] || return 0
    mkdir -p "$RESCUE" 2>/dev/null
    dest="$RESCUE/$2.$(date +%s 2>/dev/null).$$"
    mv "$1" "$dest" 2>/dev/null || return 1
    echo "RESCUED_$2=$dest"
    # Bounded: the three most recent copies are enough to diagnose an update.
    keep=0
    for old in $(ls -1d "$RESCUE"/* 2>/dev/null | sort -r); do
        keep=$((keep + 1))
        [ "$keep" -gt 3 ] && rm -rf "$old" 2>/dev/null
    done
    return 0
}

# --- rollback ----------------------------------------------------------------
# The previous engine is restored, restarted and re-validated. The backup is only
# dropped when it has answered for itself; otherwise it is kept for diagnosis and
# the caller is told the rollback did not complete.
rollback() {
    reason=$1
    # validate_engine below overwrites VERR when it re-validates the previous
    # engine: the reason the new one failed must survive that.
    failed_verr=${VERR:-}
    # Nothing was swapped: the installed module was never touched, there is no
    # backup to restore and nothing to claim.
    if [ "$SWAPPED" != "1" ]; then
        rm -rf "$TMP" 2>/dev/null
        echo "RESULT=error"
        echo "ERROR=$reason"
        echo "FAILED_STEP=$FAILED_STEP_ORIG"
        echo "ROLLBACK=not_needed"
        exit 1
    fi
    RB_STEP=stop_new
    if [ -x "$MODPATH/bin/cellguardctl" ]; then
        out=$("$MODPATH/bin/cellguardctl" daemon stop 2>/dev/null)
        rc=$?
        if [ "$rc" -ne 0 ] || [ "$(key_of RESULT "$out")" != "ok" ] ||
            [ "$(key_of daemon "$out")" != "0" ]; then
            case "$(daemon_state)" in
                alive) RB_STEP=stop_new_failed ;;
                # Unprovable: starting the previous engine on top of a daemon that
                # may still be running would leave two engines on one table.
                unknown) RB_STEP=stop_new_unknown ;;
            esac
        fi
    fi
    # A daemon that could not be stopped is still running the new engine: starting
    # the old one on top of it would leave two engines fighting over the table.
    case "$RB_STEP" in
        stop_new_failed|stop_new_unknown) : ;;
        *)
            RB_STEP=keep_failed_engine
            if [ -d "$TMP" ]; then
                rescue "$TMP" new_engine
            fi
            if [ -d "$MODPATH" ] && ! mv "$MODPATH" "$TMP" 2>/dev/null; then
                RB_STEP=keep_failed_engine_failed
            fi
            ;;
    esac
    if [ "$RB_STEP" = "keep_failed_engine" ]; then
        RB_STEP=restore
        if [ -d "$OLD" ]; then
            mv "$OLD" "$MODPATH" 2>/dev/null || RB_STEP=restore_failed
        else
            RB_STEP=restore_failed
        fi
        if [ "$RB_STEP" = "restore" ] && [ ! -x "$MODPATH/bin/cellguardctl" ]; then
            RB_STEP=restore_failed
        fi
    fi
    if [ "$RB_STEP" = "restore" ]; then
        RB_STEP=restart_old
        if validate_engine "$MODPATH" 0; then
            RB_STEP=verify_old
        else
            case "$VSTEP" in
                version|daemon_start) RB_STEP=restart_old_failed ;;
                *) RB_STEP=verify_old_failed ;;
            esac
        fi
    fi
    echo "RESULT=error"
    echo "ERROR=$reason"
    echo "FAILED_STEP=$FAILED_STEP_ORIG"
    echo "VERIFY_ERROR=${failed_verr:-none}"
    if [ "$RB_STEP" = "verify_old" ]; then
        echo "ROLLBACK=ok"
        rm -rf "$OLD" "$TMP" 2>/dev/null
    else
        echo "ROLLBACK=failed"
        echo "ROLLBACK_STEP=$RB_STEP"
        # The check and the family that refused the old engine: a rollback that
        # cannot be claimed must say what is missing, not only that it failed.
        echo "ROLLBACK_VERIFY_STEP=${VSTEP:-none}"
        echo "ROLLBACK_VERIFY_ERROR=${VERR:-none}"
        # Keep everything that can explain what happened.
        echo "DIAG_MODULE=$MODPATH"
        echo "DIAG_BACKUP=$OLD"
        echo "DIAG_NEW=$TMP"
        echo "DIAG_LOG=$STATE/daemon.log"
        echo "DIAG_DAEMON=$(daemon_state)"
    fi
    exit 1
}

fail() {
    FAILED_STEP_ORIG=$VSTEP
    rollback "$1"
}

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

# --- state left by an interrupted update -------------------------------------
# A failed new engine is kept for diagnosis, but it must not be mistaken for the
# installed module, and a surviving backup must never be overwritten by this run.
if [ -d "$TMP" ]; then
    rescue "$TMP" new_engine || fail rescue_failed
fi
if [ -d "$OLD" ]; then
    if [ -d "$MODPATH" ]; then
        # The installed module and a backup coexist: the backup comes from an
        # earlier run. It is preserved, never deleted, and this run starts with a
        # free $OLD.
        rescue "$OLD" backup || fail rescue_failed
    else
        # The module is missing but its backup survived: put it back, and prove
        # that it still works before touching anything else.
        mv "$OLD" "$MODPATH" 2>/dev/null || fail restore_interrupted_failed
        if ! validate_engine "$MODPATH" 0; then
            VSTEP=old_engine
            fail old_engine_unproven
        fi
        echo "RESCUED_interrupted=$MODPATH"
    fi
fi

# A configuration is needed to validate the engine. A fresh install has none:
# bootstrap the canonical "protection off" file. An existing one is never touched.
if [ ! -f "$STATE/rules.conf" ]; then
    mkdir -p "$STATE" 2>/dev/null
    printf 'CELLGUARD 1\nenabled=0\nmode=reject\n' > "$STATE/rules.conf" 2>/dev/null
fi
read_config "$STATE/rules.conf" || fail config_invalid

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
for f in bin/cellguardctl bin/cellguardd bin/cellguard-install.sh bin/cellguard-proof.sh; do
    [ -s "$TMP/$f" ] || fail missing_engine
done

chmod 755 "$TMP" "$TMP/bin"
chmod 644 "$TMP/module.prop" 2>/dev/null
chmod 755 "$TMP/bin/cellguardctl" "$TMP/bin/cellguardd" \
    "$TMP/bin/cellguard-install.sh" "$TMP/bin/cellguard-proof.sh" 2>/dev/null
chmod 755 "$TMP"/*.sh 2>/dev/null
for f in bin/cellguardctl bin/cellguardd bin/cellguard-install.sh bin/cellguard-proof.sh; do
    [ -x "$TMP/$f" ] || fail bad_permissions
done

# --- stop the running engine -------------------------------------------------
# The kernel rules stay installed during the swap, so protection is never
# interrupted, and rules.conf is left untouched. A daemon that cannot be stopped
# is a refusal, not a detail: it would keep writing to the table while the module
# it belongs to is being replaced.
VSTEP=stop_old
if [ -x "$MODPATH/bin/cellguardctl" ]; then
    out=$("$MODPATH/bin/cellguardctl" daemon stop 2>/dev/null)
    rc=$?
    if [ "$rc" -ne 0 ] || [ "$(key_of RESULT "$out")" != "ok" ] ||
        [ "$(key_of daemon "$out")" != "0" ]; then
        # The old engine could not prove the stop. That is not fatal by itself —
        # a damaged engine can have no daemon left — but a live daemon is, and so
        # is one that cannot be inspected: "unknown" is not "gone".
        case "$(daemon_state)" in
            alive) fail old_daemon_running ;;
            unknown) fail old_daemon_unknown ;;
        esac
    fi
fi
VSTEP=none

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
if ! validate_engine "$MODPATH" 1; then
    fail new_engine_unproven
fi
# Both families were proven and the engine's selftest succeeded: this is the
# only place where "the firewall is installed" becomes true.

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
echo "VERIFY_ERROR="
echo "FAMILIES=$FAMILIES"
# Reported so the app can prove the user configuration survived the update.
echo "STATE_ENABLED=$(key_of enabled "$STATUS")"
echo "STATE_MODE=$(key_of mode "$STATUS")"
echo "STATE_BLOCKED=$(key_of blocked_uids "$STATUS")"
exit 0

