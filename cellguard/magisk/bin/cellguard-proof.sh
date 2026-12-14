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
#   unverified  the reply is not a complete, stable, unambiguous snapshot
#
# "absent" and "unverified" are deliberately not "clean": the caller must decide,
# and both shipped callers refuse to claim a cleanup on a family they could not
# read.
#
# The reply is parsed strictly. A proof is never inferred from a partially
# understood answer: a duplicated key, a missing key, an unknown line, a listing
# without its end marker, an unstable snapshot or a non-zero exit code all make
# the whole reply unusable, whatever else it says.
set -u

CTL=${1:-}
IPT4=${2:-}
IPT6=${3:-}

# Every key a status must carry, exactly once.
REQ_KEYS="proto version module daemon enabled mode cell_ifaces interfaces_source
snapshot blocked_uids blocked_set config_gen iptables rules_dump_4 rules_v4
chains_v4 foreign_jumps_v4 unparsed_v4 jump_v4 ip6tables rules_dump_6 rules_v6
chains_v6 foreign_jumps_v6 unparsed_v6 jump_v6 last_apply pending last_error
warnings RESULT END"

PROOF_ERROR=""

pair_count() { printf '%s\n' "$1" | grep -c "^$2=" 2>/dev/null; }
pair_value() { printf '%s\n' "$1" | sed -n "s/^$2=//p"; }

# val <key>: the single value of a required key; fails when it is absent or
# appears more than once (two contradictory answers are not an answer).
val() {
    [ "$(pair_count "$REPLY" "$1")" = "1" ] || return 1
    pair_value "$REPLY" "$1"
}

# Lines that are neither a known key nor a known record. Records are the
# per-family listing ("J|4|...", "C|4|...", "R|4|...") and its end marker.
unknown_lines() {
    printf '%s\n' "$1" | awk -v keys="$REQ_KEYS" '
        BEGIN { n = split(keys, a, " "); for (i = 1; i <= n; i++) ok[a[i]] = 1 }
        $0 == "" { next }
        /^[A-Za-z_][A-Za-z0-9_]*=/ { k = $0; sub(/=.*/, "", k); if (!(k in ok)) print "key:" k; next }
        /^[JCRU]\|[0-9]\|/ { next }
        /^E\|[0-9]\|[0-9]+$/ { next }
        { print "line:" $0 }
    '
}

# Duplicated keys, whatever their value.
dup_keys() {
    printf '%s\n' "$1" | sed -n 's/^\([A-Za-z_][A-Za-z0-9_]*\)=.*/\1/p' | sort | uniq -d
}

record_count() { printf '%s\n' "$REPLY" | grep -c "^[JCRU]|$1|" 2>/dev/null; }
end_markers() { printf '%s\n' "$REPLY" | sed -n "s/^E|$1|//p"; }

# The reply is complete, stable and unambiguous.
reply_usable() {
    [ -n "$REPLY" ] || { PROOF_ERROR=status_empty; return 1; }
    d=$(dup_keys "$REPLY")
    [ -z "$d" ] || { PROOF_ERROR="duplicate_key:$d"; return 1; }
    u=$(unknown_lines "$REPLY")
    [ -z "$u" ] || { PROOF_ERROR="unexpected:$u"; return 1; }
    for k in $REQ_KEYS; do
        [ "$(pair_count "$REPLY" "$k")" = "1" ] ||
            { PROOF_ERROR="missing_key:$k"; return 1; }
    done
    [ "$(val proto)" = "2" ] || { PROOF_ERROR=bad_protocol; return 1; }
    [ "$(val RESULT)" = "ok" ] || { PROOF_ERROR=status_not_ok; return 1; }
    [ "$(val END)" = "ok" ] || { PROOF_ERROR=status_truncated; return 1; }
    # A snapshot taken outside the engine lock can describe a table that no
    # longer exists: it can never prove a cleanup.
    [ "$(val snapshot)" = "stable" ] || { PROOF_ERROR=snapshot_unstable; return 1; }
    return 0
}

# Is the listing of one family complete? A listing without its end marker, or
# whose marker disagrees with the records it carries, is truncated: that family
# is unverified, never clean.
listing_complete() { # listing_complete <family>
    e=$(end_markers "$1")
    case "$e" in ''|*[!0-9]*) return 1 ;; esac
    [ "$e" = "$(record_count "$1")" ]
}

verdict() { # verdict <family> <ipt> -> prints the verdict
    fam=$1
    ipt=$2
    if [ -z "$ipt" ] || [ "$ipt" = "-" ]; then
        echo absent
        return
    fi
    if [ "$fam" = "4" ]; then
        be=$(val iptables) || { echo unverified; return; }
    else
        be=$(val ip6tables) || { echo unverified; return; }
    fi
    [ "$be" = "1" ] || { echo absent; return; }
    listing_complete "$fam" || { echo unverified; return; }
    # The engine's own counters, then the table itself: two independent reads.
    [ "$(val "rules_dump_$fam")" = "1" ] || { echo dirty; return; }
    for k in "unparsed_v$fam" "rules_v$fam" "jump_v$fam" "chains_v$fam" "foreign_jumps_v$fam"; do
        v=$(val "$k") || { echo unverified; return; }
        # "?" is the engine saying it could not read: unknown is never clean.
        [ "$v" = "?" ] && { echo unverified; return; }
        [ "$v" = "0" ] || { echo dirty; return; }
    done
    [ "$(record_count "$fam")" = "0" ] || { echo dirty; return; }
    listing=$("$ipt" -S 2>/dev/null)
    case "$listing" in
        '') echo dirty; return ;;
        *CELLGUARD*) echo dirty; return ;;
    esac
    echo clean
}

REPLY=""
RC=1
if [ -n "$CTL" ] && [ -x "$CTL" ]; then
    REPLY=$("$CTL" status 2>/dev/null)
    RC=$?
fi

if [ "$RC" -ne 0 ]; then
    # The engine did not answer: nothing about the kernel can be claimed.
    echo "CLEAN_V4=unverified"
    echo "CLEAN_V6=unverified"
    echo "PROOF_ERROR=status_failed"
    exit 1
fi

if ! reply_usable; then
    echo "CLEAN_V4=unverified"
    echo "CLEAN_V6=unverified"
    echo "PROOF_ERROR=$PROOF_ERROR"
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
