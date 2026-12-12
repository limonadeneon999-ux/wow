#!/system/bin/sh
# Magisk uninstall hook: leave the device exactly as it was before install.
#
# Nothing is deleted while the cleanup is unproven: the state directory holds the
# configuration, the logs and the diagnostics needed to finish the job by hand.
# Only CELLGUARD's own chains are touched, and their absence is verified.
MODDIR=${CELLGUARD_MODDIR:-${0%/*}}
STATE=${CELLGUARD_STATE:-/data/adb/cellguard}
IPT4=${CELLGUARD_IPT4:-iptables}
IPT6=${CELLGUARD_IPT6:-ip6tables}

if ! command -v ui_print >/dev/null 2>&1; then
    ui_print() { printf '%s\n' "$*"; }
fi

key_of() { printf '%s\n' "$2" | grep "^$1=" | head -n 1 | cut -d= -f2-; }

have() { command -v "$1" >/dev/null 2>&1; }

CTL="$MODDIR/bin/cellguardctl"
PANIC_OUT=""
if [ -x "$CTL" ]; then
    PANIC_OUT=$("$CTL" panic 2>/dev/null)
    "$CTL" daemon stop >/dev/null 2>&1
fi

# Remove any residual CELLGUARD chain, one family at a time. Only the two chains
# this project creates are named, and each removal is verified below.
remove_family() { # remove_family <ipt-binary> <family>
    ipt=$1
    fam=$2
    have "$ipt" || return 0
    for ch in "CELLGUARD${fam}_A" "CELLGUARD${fam}_B"; do
        i=0
        while "$ipt" -C OUTPUT -j "$ch" >/dev/null 2>&1 && [ "$i" -lt 8 ]; do
            "$ipt" -D OUTPUT -j "$ch" >/dev/null 2>&1 || break
            i=$((i + 1))
        done
        "$ipt" -F "$ch" >/dev/null 2>&1
        "$ipt" -X "$ch" >/dev/null 2>&1
    done
}

# A family is clean when its table can be read and names nothing of ours. An
# unreadable table is not a clean table.
family_clean() { # family_clean <ipt-binary> <family>
    ipt=$1
    fam=$2
    if ! have "$ipt"; then
        # No backend: this family cannot hold our rules on this device.
        echo "absent"
        return 0
    fi
    dump=$("$ipt" -S 2>/dev/null) || { echo "unreadable"; return 1; }
    case "$dump" in
        *CELLGUARD*) echo "dirty"; return 1 ;;
    esac
    echo "clean"
    return 0
}

remove_family "$IPT4" 4
remove_family "$IPT6" 6

C4=$(family_clean "$IPT4" 4) || true
C6=$(family_clean "$IPT6" 6) || true

# The scan above is the ground truth. The engine's own proof can only veto a
# family that exists on this device: a family without a backend is "absent", not
# "dirty", and the engine reports 0 for it because it could not check.
P4=$(key_of CLEAN_V4 "$PANIC_OUT")
P6=$(key_of CLEAN_V6 "$PANIC_OUT")
[ "$P4" = "0" ] && [ "$C4" != "absent" ] && C4=dirty
[ "$P6" = "0" ] && [ "$C6" != "absent" ] && C6=dirty

echo "CLEAN_V4=$C4"
echo "CLEAN_V6=$C6"

case "$C4" in clean|absent) : ;; *) CLEAN=0 ;; esac
case "$C6" in clean|absent) : ;; *) CLEAN=0 ;; esac
CLEAN=${CLEAN:-1}

if [ "$CLEAN" = "1" ]; then
    rm -rf "$STATE" 2>/dev/null
    echo "RESULT=ok"
    ui_print "CELLGUARD: removed. No CELLGUARD rule is left in the kernel."
    exit 0
fi

echo "RESULT=error"
echo "ERROR=cleanup_not_verified"
echo "STATE_KEPT=$STATE"
ui_print "CELLGUARD: some rules could not be removed (ipv4=$C4 ipv6=$C6)."
ui_print "State and logs kept in $STATE so the cleanup can be finished."
exit 1
