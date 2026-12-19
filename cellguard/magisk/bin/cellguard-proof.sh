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
# Two independent reads are required per family, and both must be complete:
#   - `iptables -S`, parsed structurally (policies, declared chains, rules);
#   - `iptables-save -t filter`, which ends with COMMIT and is therefore the only
#     read that proves the whole table was dumped. `-S` has no end marker: a
#     listing cut after the built-in policies is still syntactically valid, and an
#     unreferenced custom chain would simply be missing from it. Without a dump
#     that ends with COMMIT, a family is `unverified`, never `clean`.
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

# Keys a reply may carry without being required: config_error is a diagnostic of
# the configuration layer, not a statement about the kernel, so it neither
# invalidates the reply nor is needed to read it.
OPT_KEYS="config_error daemon_state"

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
    printf '%s\n' "$1" | awk -v keys="$REQ_KEYS $OPT_KEYS" '
        BEGIN { n = split(keys, a, " "); for (i = 1; i <= n; i++) ok[a[i]] = 1 }
        $0 == "" { next }
        /^[A-Za-z_][A-Za-z0-9_]*=/ { k = $0; sub(/=.*/, "", k); if (!(k in ok)) print "key:" k; next }
        /^[JCRUF]\|[0-9]\|/ { next }
        /^E\|[0-9]\|[0-9]+$/ { next }
        { print "line:" $0 }
    '
}

# Duplicated keys, whatever their value.
dup_keys() {
    printf '%s\n' "$1" | sed -n 's/^\([A-Za-z_][A-Za-z0-9_]*\)=.*/\1/p' | sort | uniq -d
}

# Records are parsed by field, not by pattern: "|" is literal in a basic regex,
# but a pattern cannot check that a record belongs to one family only, nor that
# its shape is the one the protocol defines.
#   records <family>  -> "<count> <bad>"   bad = a record with a wrong family or shape
records() {
    printf '%s\n' "$REPLY" | awk -F'|' -v fam="$1" '
        /^[JCRUF]\|/ {
            if (NF < 3 || $2 != fam) { if ($2 == "4" || $2 == "6") next; bad++; next }
            n++; next
        }
        /^E\|/ {
            # The marker of the other family belongs to that family, not to this
            # one: it is neither counted nor held against it.
            if ($2 != fam) { if ($2 == "4" || $2 == "6") next; bad++; next }
            if (NF != 3 || $3 !~ /^[0-9]+$/) bad++
            next
        }
        { next }
        END { printf "%d %d\n", n + 0, bad + 0 }'
}
# shellcheck disable=SC2046  # records answers exactly two words: count and bad.
record_count() { set -- $(records "$1"); echo "${1:-0}"; }
# shellcheck disable=SC2046
record_bad() { set -- $(records "$1"); echo "${2:-0}"; }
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

# A CELLGUARD chain, a rule inside one, or a jump/goto to one, is residue whatever
# the rest of the listing looks like: a damaged listing that still shows one is
# dirty, not merely unverified. A comment that mentions CELLGUARD is not a chain
# and does not match; neither does a rule another component owns.
raw_residue() { # raw_residue <listing> -> "residue" or nothing
    printf '%s\n' "$1" | awk '
        {
            if ($1 == "-N" || $1 == "-A" || $1 ~ /^:/) {
                n = ($1 ~ /^:/) ? substr($1, 2) : $2
                if (n ~ /^CELLGUARD/) { print "residue"; exit }
            }
            if ($1 == "-A") {
                for (i = 3; i < NF; i++)
                    if (($i == "-j" || $i == "-g" || $i == "--jump" || $i == "--goto") &&
                        $(i + 1) ~ /^CELLGUARD/) { print "residue"; exit }
            }
        }' 2>/dev/null
}

# What each read says the table holds, in a form the two can be compared with:
# the custom chains it declares and the chain each rule belongs to. The text of a
# rule is not compared (the two tools format options differently), only the shape
# of the table they both claim to describe.
canon_listing() { # canon_listing <listing>
    printf '%s\n' "$1" | awk '
        $1 == "-N" { print "C " $2; next }
        $1 == "-A" { print "R " $2; next }' 2>/dev/null | sort
}
canon_dump() { # canon_dump <dump>
    printf '%s\n' "$1" | awk '
        $1 ~ /^:/ { n = substr($1, 2); if ($2 == "-") print "C " n; next }
        $1 == "-A" { print "R " $2; next }' 2>/dev/null | sort
}

# The dump tool that proves completeness, derived from the listing backend: a
# device or a test may ship them side by side under any directory.
save_binary() { # save_binary <ipt> -> path, or nothing when absent
    case "$1" in
        */*) cand="$1-save" ;;
        *) cand=$(command -v "$1-save" 2>/dev/null) || cand="" ;;
    esac
    [ -n "$cand" ] && [ -x "$cand" ] && printf '%s\n' "$cand"
}

# Is the listing of one family complete? A listing without its end marker, or
# whose marker disagrees with the records it carries, is truncated: that family
# is unverified, never clean.
listing_complete() { # listing_complete <family>
    e=$(end_markers "$1")
    case "$e" in ''|*[!0-9]*) return 1 ;; esac
    [ "$e" = "$(record_count "$1")" ]
}

# Prints the verdict, then why. The caller reads both from the same
# substitution: a shell function cannot hand back a variable from a subshell.
v_out() { printf '%s\n%s\n' "$1" "${DETAIL:-unknown}"; }

verdict() { # verdict <family> <ipt> -> "<verdict>\n<reason>"
    fam=$1
    ipt=$2
    DETAIL=""
    if [ -z "$ipt" ] || [ "$ipt" = "-" ]; then
        DETAIL="no_backend_v$fam"
        v_out absent
        return
    fi
    if [ "$fam" = "4" ]; then
        be=$(val iptables) || { DETAIL="backend_unknown_v$fam"; v_out unverified; return; }
    else
        be=$(val ip6tables) || { DETAIL="backend_unknown_v$fam"; v_out unverified; return; }
    fi
    [ "$be" = "1" ] || { DETAIL="backend_missing_v$fam"; v_out absent; return; }
    [ "$(record_bad "$fam")" = "0" ] || { DETAIL="record_malformed_v$fam"; v_out unverified; return; }
    listing_complete "$fam" || { DETAIL="listing_truncated_v$fam"; v_out unverified; return; }
    # The engine's own counters, then the table itself: two independent reads.
    [ "$(val "rules_dump_$fam")" = "1" ] || { DETAIL="dump_failed_v$fam"; v_out dirty; return; }
    for k in "unparsed_v$fam" "rules_v$fam" "jump_v$fam" "chains_v$fam" "foreign_jumps_v$fam"; do
        v=$(val "$k") || { DETAIL="counter_unreadable_v$fam"; v_out unverified; return; }
        # "?" is the engine saying it could not read: unknown is never clean.
        [ "$v" = "?" ] && { DETAIL="counter_unknown_v$fam"; v_out unverified; return; }
        [ "$v" = "0" ] || { DETAIL="residue_v$fam"; v_out dirty; return; }
    done
    [ "$(record_count "$fam")" = "0" ] || { DETAIL="residue_v$fam"; v_out dirty; return; }
    # An absolute path that is not executable cannot be run, whatever the engine
    # believes: "cannot run" is unverified, never a clean table.
    case "$ipt" in
        */*) [ -x "$ipt" ] || { DETAIL="backend_not_executable_v$fam"; v_out unverified; return; } ;;
    esac
    # The exit code is the first thing read, and it is never inferred from the
    # text: a command that failed may still have printed a partial table, and a
    # partial table that happens to look empty is not a clean kernel.
    listing=$("$ipt" -S 2>/dev/null)
    rc=$?
    if [ "$rc" -ne 0 ]; then
        DETAIL="listing_failed_v$fam:$rc"
        v_out unverified
        return
    fi
    if [ -z "$listing" ]; then
        # A real table always lists at least its chains: an empty answer with a
        # zero status is a stub or a truncated read, not a proof.
        DETAIL="listing_empty_v$fam"
        v_out unverified
        return
    fi
    # Residue is decided by structure, never by a text search: a comment that
    # mentions CELLGUARD is a comment, a rule another module owns stays its own.
    # Only a CELLGUARD chain, a rule inside one, or a jump/goto to one is residue,
    # and one that is visible is residue even when the listing is otherwise torn.
    if [ "$(raw_residue "$listing")" = "residue" ]; then
        DETAIL="residue_v$fam"
        v_out dirty
        return
    fi
    # A non-empty listing that does not hold CELLGUARD is not a proof by itself:
    # `iptables -S` has no end marker, so completeness is only ever *structural*.
    # What is checked is what the filter table must contain whatever it holds:
    #   - one policy line for each of the three built-in chains;
    #   - every -N chain declared once, with a name the kernel accepts;
    #   - every -A naming a built-in or a declared chain (a rule aimed at a chain
    #     the listing never declares is the signature of a listing cut short);
    #   - no line outside that grammar, and no line ending on a bare option (a
    #     line cut in the middle of its arguments).
    # Android's own chains, netd's, a VPN's or another module's rules all fit the
    # grammar: nothing here looks at what a rule *says*, only that the table can
    # be read as a whole. A listing that fails any of these is unverified.
    why=$(printf '%s\n' "$listing" | awk '
        BEGIN { n = split("INPUT FORWARD OUTPUT", b, " "); for (i = 1; i <= n; i++) seen[b[i]] = 0 }
        /^[ \t]*$/ { next }
        /^#/ { next }
        {
            if (gsub(/"/, "&") % 2) { bad = "quote_unbalanced"; exit }
            if ($1 == "-P") {
                if (NF != 3) { bad = "policy_shape"; exit }
                if (!($2 in seen)) { bad = "policy_chain:" $2; exit }
                if ($3 != "ACCEPT" && $3 != "DROP") { bad = "policy_value:" $3; exit }
                if (seen[$2]++ > 0) { bad = "policy_duplicate:" $2; exit }
                next
            }
            if ($1 == "-N") {
                if (NF != 2) { bad = "chain_shape"; exit }
                if ($2 !~ /^[A-Za-z0-9_][A-Za-z0-9_.-]*$/) { bad = "chain_name:" $2; exit }
                if ($2 in declared) { bad = "chain_duplicate:" $2; exit }
                declared[$2] = 1
                if ($2 ~ /^CELLGUARD/) residue = 1
                next
            }
            if ($1 == "-A") {
                if (NF < 3) { bad = "rule_shape"; exit }
                if ($2 !~ /^[A-Za-z0-9_][A-Za-z0-9_.-]*$/) { bad = "rule_chain:" $2; exit }
                # A line cut on its last option ends with a bare option token; a
                # quoted argument that ends with "-" does not match this shape.
                if ($NF ~ /^-{1,2}[A-Za-z][A-Za-z0-9-]*$/) { bad = "rule_truncated"; exit }
                used[$2] = 1
                if ($2 ~ /^CELLGUARD/) residue = 1
                for (i = 3; i < NF; i++)
                    if (($i == "-j" || $i == "-g" || $i == "--jump" || $i == "--goto") &&
                        $(i + 1) ~ /^CELLGUARD/) residue = 1
                next
            }
            { bad = "unknown_line:" $1; exit }
        }
        END {
            if (bad != "") { print bad; exit 1 }
            for (i = 1; i <= n; i++)
                if (seen[b[i]] == 0) { print "policy_missing:" b[i]; exit 1 }
            for (c in used)
                if (!(c in seen) && !(c in declared)) { print "undeclared_chain:" c; exit 1 }
            if (residue) { print "residue"; exit 1 }
            print "ok"
        }' 2>/dev/null)
    if [ "$why" = "residue" ]; then
        DETAIL="residue_v$fam"
        v_out dirty
        return
    fi
    [ "$why" = "ok" ] || { DETAIL="listing_${why:-unparsed}_v$fam"; v_out unverified; return; }

    # Second read: only a dump that ends with COMMIT proves the whole table was
    # read. A listing without it may have been cut after the built-in policies,
    # and a custom chain nothing references would not appear in it at all.
    save=$(save_binary "$ipt")
    if [ -z "$save" ]; then
        DETAIL="no_completeness_v$fam"
        v_out unverified
        return
    fi
    dump=$("$save" -t filter 2>/dev/null)
    rc=$?
    if [ "$rc" -ne 0 ]; then
        DETAIL="save_failed_v$fam:$rc"
        v_out unverified
        return
    fi
    if [ -z "$dump" ]; then
        DETAIL="save_empty_v$fam"
        v_out unverified
        return
    fi
    if [ "$(raw_residue "$dump")" = "residue" ]; then
        DETAIL="residue_v$fam"
        v_out dirty
        return
    fi
    # The dump is read by field, exactly like the listing: one table header, every
    # chain declared once with its policy and counters, every rule aimed at a
    # declared chain, exactly one COMMIT, and nothing after it.
    why=$(printf '%s\n' "$dump" | awk '
        BEGIN {
            n = split("INPUT FORWARD OUTPUT", b, " ")
            for (i = 1; i <= n; i++) { pol[b[i]] = 0 }
            table = 0; commits = 0; closed = 0; residue = 0; bad = ""
        }
        /^[ \t]*$/ { next }
        /^#/ { next }
        {
            if (bad != "") { next }
            if (gsub(/"/, "&") % 2) { bad = "quote_unbalanced"; next }
            if ($1 == "COMMIT") {
                if (NF != 1) { bad = "commit_shape"; next }
                commits++
                if (commits > 1) { bad = "commit_duplicate"; next }
                closed = 1
                next
            }
            if (closed) { bad = "line_after_commit"; next }
            if ($1 ~ /^\*/) {
                if (table) { bad = "table_duplicate"; next }
                if ($1 != "*filter") { bad = "table_name:" substr($1, 2); next }
                table = 1
                next
            }
            if (!table) { bad = "before_table:" $1; next }
            if ($1 ~ /^:/) {
                name = substr($1, 2)
                if (name !~ /^[A-Za-z0-9_][A-Za-z0-9_.-]*$/) { bad = "chain_name:" name; next }
                if (name in declared) { bad = "chain_duplicate:" name; next }
                declared[name] = 1
                if (NF != 3) { bad = "chain_shape:" name; next }
                if ($3 !~ /^\[[0-9]+:[0-9]+\]$/) { bad = "chain_counters:" name; next }
                if ($2 == "-") { next }
                if ($2 == "ACCEPT" || $2 == "DROP") {
                    if (!(name in pol)) { bad = "policy_chain:" name; next }
                    pol[name]++
                    next
                }
                bad = "policy_value:" $2
                next
            }
            if ($1 == "-A") {
                if (NF < 3) { bad = "rule_shape"; next }
                if ($2 !~ /^[A-Za-z0-9_][A-Za-z0-9_.-]*$/) { bad = "rule_chain:" $2; next }
                if ($NF ~ /^-{1,2}[A-Za-z][A-Za-z0-9-]*$/) { bad = "rule_truncated"; next }
                used[$2] = 1
                if ($2 ~ /^CELLGUARD/) residue = 1
                for (i = 3; i < NF; i++)
                    if (($i == "-j" || $i == "-g" || $i == "--jump" || $i == "--goto") &&
                        $(i + 1) ~ /^CELLGUARD/) residue = 1
                next
            }
            { bad = "unknown_line:" $1 }
        }
        END {
            if (bad != "") { print bad; exit 1 }
            if (!table) { print "no_table"; exit 1 }
            if (commits == 0) { print "no_commit"; exit 1 }
            if (!closed) { print "no_commit"; exit 1 }
            for (i = 1; i <= n; i++)
                if (pol[b[i]] != 1) { print "policy_missing:" b[i]; exit 1 }
            for (c in used)
                if (!(c in declared)) { print "undeclared_chain:" c; exit 1 }
            if (residue) { print "residue"; exit 1 }
            print "ok"
        }' 2>/dev/null)
    if [ "$why" = "residue" ]; then
        DETAIL="residue_v$fam"
        v_out dirty
        return
    fi
    [ "$why" = "ok" ] || { DETAIL="save_${why:-unparsed}_v$fam"; v_out unverified; return; }
    # A dump that ends with COMMIT is complete; a listing that describes another
    # table than the dump was cut short, whatever its own grammar says. Comparing
    # the two is the only way to see a listing that hides an unreferenced chain.
    if [ "$(canon_listing "$listing")" != "$(canon_dump "$dump")" ]; then
        DETAIL="reads_disagree_v$fam"
        v_out unverified
        return
    fi
    v_out clean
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

o4=$(verdict 4 "$IPT4")
C4=$(printf '%s\n' "$o4" | sed -n 1p)
D4=$(printf '%s\n' "$o4" | sed -n 2p)
o6=$(verdict 6 "$IPT6")
C6=$(printf '%s\n' "$o6" | sed -n 1p)
D6=$(printf '%s\n' "$o6" | sed -n 2p)
echo "CLEAN_V4=$C4"
echo "CLEAN_V6=$C6"
# Why a family was not proven clean: a verdict without a reason is not a report.
[ "$C4" = "clean" ] || echo "DETAIL_V4=${D4:-unknown}"
[ "$C6" = "clean" ] || echo "DETAIL_V6=${D6:-unknown}"

if [ "$C4" = "clean" ] && [ "$C6" = "clean" ]; then
    exit 0
fi
exit 1
