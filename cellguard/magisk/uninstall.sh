#!/system/bin/sh
# Magisk uninstall hook: leave the device exactly as it was before install.
#
# Nothing is deleted while the cleanup is unproven: the state directory holds the
# configuration, the logs and the diagnostics needed to finish the job by hand.
# Only CELLGUARD's own chains are touched, and their absence is proven by an
# independent read of both families. A family whose backend is absent cannot be
# read at all: it is reported "unverified", never "clean", and the state is kept.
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
PROOF="$MODDIR/bin/cellguard-proof.sh"

refuse() { # refuse <reason> <kept-verdicts>
    echo "RESULT=error"
    echo "ERROR=$1"
    echo "CLEAN_V4=$2"
    echo "CLEAN_V6=$3"
    echo "STATE_KEPT=$STATE"
    ui_print "CELLGUARD: removal not proven ($1, ipv4=$2 ipv6=$3)."
    ui_print "State and logs kept in $STATE so the cleanup can be finished."
    exit 1
}

# 1. The engine is asked to clean up, and its answer is checked like any other.
if [ -x "$CTL" ]; then
    PANIC_OUT=$("$CTL" panic 2>/dev/null)
    PANIC_RC=$?
    if [ "$PANIC_RC" -ne 0 ] || [ "$(key_of RESULT "$PANIC_OUT")" != "ok" ] ||
        [ "$(key_of END "$PANIC_OUT")" != "ok" ]; then
        # A partial cleanup is still worth reporting, and the proof below says
        # what is really left.
        echo "PANIC=partial"
    fi
    # 2. The daemon must be stopped, and its stop must be proven.
    STOP_OUT=$("$CTL" daemon stop 2>/dev/null)
    STOP_RC=$?
    if [ "$STOP_RC" -ne 0 ] || [ "$(key_of RESULT "$STOP_OUT")" != "ok" ] ||
        [ "$(key_of daemon "$STOP_OUT")" != "0" ]; then
        refuse daemon_running unknown unknown
    fi
fi

# 3. Remove any residual CELLGUARD chain, one family at a time. Only the two
#    chains this project creates are named; each operation is checked.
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

remove_family "$IPT4" 4
remove_family "$IPT6" 6

# 4. Independent proof: both families read, nothing of ours in either.
if [ -x "$PROOF" ]; then
    PROOF_OUT=$(sh "$PROOF" "$CTL" "$IPT4" "$IPT6" 2>/dev/null)
    PROOF_RC=$?
else
    PROOF_OUT=""
    PROOF_RC=1
fi
C4=$(key_of CLEAN_V4 "$PROOF_OUT")
C6=$(key_of CLEAN_V6 "$PROOF_OUT")
C4=${C4:-unverified}
C6=${C6:-unverified}

if [ "$PROOF_RC" -ne 0 ] || [ "$C4" != "clean" ] || [ "$C6" != "clean" ]; then
    refuse cleanup_not_verified "$C4" "$C6"
fi

rm -rf "$STATE" 2>/dev/null
if [ -d "$STATE" ]; then
    refuse state_not_removed clean clean
fi
echo "RESULT=ok"
echo "CLEAN_V4=$C4"
echo "CLEAN_V6=$C6"
ui_print "CELLGUARD: removed. No CELLGUARD rule is left in the kernel."
exit 0
