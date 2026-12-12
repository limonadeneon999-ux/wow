#!/system/bin/sh
# Independent proof that nothing of CELLGUARD is left in the kernel.
#
# usage: cellguard-proof.sh <cellguardctl> <iptables|-> <ip6tables|->
#
# Prints one verdict per family and exits 0 only when both are proven clean:
#
#   clean       the table was read, no CELLGUARD chain, rule or reference is in it
#   dirty       something of CELLGUARD is still there, or the table is unreadable
#   absent      the device has no backend for this family: nothing can be read,
#               so nothing is proven
#   unverified  the engine could not produce a complete, stable snapshot
#
# "absent" is deliberately not "clean": the caller must decide, and both shipped
# callers refuse to claim a cleanup on a family they could not read.
set -u

CTL=${1:-}
IPT4=${2:-}
IPT6=${3:-}

key_of() { printf '%s\n' "$2" | grep "^$1=" | head -n 1 | cut -d= -f2-; }

verdict() { # verdict <family> <ipt> -> prints the verdict
    fam=$1
    ipt=$2
    if [ -z "$ipt" ] || [ "$ipt" = "-" ]; then
        echo absent
        return
    fi
    if [ "$fam" = "4" ]; then
        [ "$(key_of iptables "$ST")" = "1" ] || { echo unverified; return; }
    else
        [ "$(key_of ip6tables "$ST")" = "1" ] || { echo unverified; return; }
    fi
    # The engine's own counters, then the table itself: two independent reads.
    [ "$(key_of "rules_dump_$fam" "$ST")" = "1" ] || { echo dirty; return; }
    [ "$(key_of "rules_v$fam" "$ST")" = "0" ] || { echo dirty; return; }
    [ "$(key_of "jump_v$fam" "$ST")" = "0" ] || { echo dirty; return; }
    [ "$(key_of "chains_v$fam" "$ST")" = "0" ] || { echo dirty; return; }
    [ "$(key_of "foreign_jumps_v$fam" "$ST")" = "0" ] || { echo dirty; return; }
    [ "$(key_of "unparsed_v$fam" "$ST")" = "0" ] || { echo dirty; return; }
    listing=$("$ipt" -S 2>/dev/null) || { echo dirty; return; }
    [ -n "$listing" ] || { echo dirty; return; }
    case "$listing" in
        *CELLGUARD*) echo dirty; return ;;
    esac
    echo clean
}

ST=""
if [ -n "$CTL" ] && [ -x "$CTL" ]; then
    ST=$("$CTL" status 2>/dev/null)
fi

if [ "$(key_of RESULT "$ST")" != "ok" ] || [ "$(key_of END "$ST")" != "ok" ]; then
    # No complete snapshot: nothing about the kernel can be claimed.
    echo "CLEAN_V4=unverified"
    echo "CLEAN_V6=unverified"
    echo "PROOF_ERROR=status_incomplete"
    exit 1
fi

C4=$(verdict 4 "$IPT4")
C6=$(verdict 6 "$IPT6")
echo "CLEAN_V4=$C4"
echo "CLEAN_V6=$C6"

if [ "$C4" = "clean" ] && [ "$C6" = "clean" ]; then
    exit 0
fi
exit 1
