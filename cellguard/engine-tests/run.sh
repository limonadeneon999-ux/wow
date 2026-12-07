#!/usr/bin/env bash
# CELLGUARD engine integration test suite.
#
# Runs the real cellguardctl / cellguardd scripts against a simulated
# iptables/ip6tables filter table (engine-tests/fakebin). This validates the
# rule generation, chain isolation, interface targeting, idempotence, recovery
# and daemon repair logic without requiring a rooted phone.
set -u

HERE=$(cd "$(dirname "$0")" && pwd)
SRC=$HERE/../magisk/bin
WORK=$(mktemp -d /tmp/cellguard-tests.XXXXXX)
PASS=0
FAIL=0
FAILED_NAMES=""

export FAKE_IPT_STATE=$WORK/iptables.json
export CELLGUARD_MODDIR=$WORK/mod
export CELLGUARD_STATE=$WORK/state
export CELLGUARD_SYSFS=$WORK/sysnet
export CELLGUARD_IPT4=$HERE/fakebin/iptables
export CELLGUARD_IPT6=$HERE/fakebin/ip6tables

mkdir -p "$CELLGUARD_MODDIR/bin" "$CELLGUARD_STATE" "$CELLGUARD_SYSFS"
cp "$SRC/cellguardctl" "$SRC/cellguardd" "$CELLGUARD_MODDIR/bin/"
# The shipped scripts target /system/bin/sh; the harness runs on a Linux host.
sed -i '1s|.*|#!/usr/bin/env sh|' "$CELLGUARD_MODDIR/bin/cellguardctl" "$CELLGUARD_MODDIR/bin/cellguardd"
chmod 755 "$CELLGUARD_MODDIR/bin/"*
echo "id=cellguard" > "$CELLGUARD_MODDIR/module.prop"

CTL=$CELLGUARD_MODDIR/bin/cellguardctl
IPT=$CELLGUARD_IPT4
IPT6=$CELLGUARD_IPT6

ok() { PASS=$((PASS + 1)); printf '  \033[32mPASS\033[0m %s\n' "$1"; }
ko() { FAIL=$((FAIL + 1)); FAILED_NAMES="$FAILED_NAMES\n  - $1"; printf '  \033[31mFAIL\033[0m %s\n' "$1"; }
check() { # check <desc> <expected> <actual>
    if [ "$2" = "$3" ]; then ok "$1"; else ko "$1 (expected [$2] got [$3])"; fi
}
section() { printf '\n\033[1m%s\033[0m\n' "$1"; }

reset_env() {
    python3 "$HERE/seed.py" "$FAKE_IPT_STATE" >/dev/null
    rm -f "$CELLGUARD_STATE"/*.conf "$CELLGUARD_STATE"/applied.sig "$CELLGUARD_STATE"/refresh
    printf 'CELLGUARD 1\nenabled=1\nmode=reject\nblocked=10123\nblocked=10145\n' > "$CELLGUARD_STATE/rules.conf"
    printf 'rmnet_data0\n' > "$CELLGUARD_STATE/interfaces.conf"
}

sim() { # sim <uid> <iface>
    "$IPT" -S OUTPUT --simulate "$1" "$2"
}

status_field() { # status_field <key>
    "$CTL" status | grep "^$1=" | head -n 1 | cut -d= -f2-
}

rules_of() { # rules_of <fam>
    if [ "$1" = "6" ]; then bin=$IPT6; else bin=$IPT; fi
    act=$("$bin" -S OUTPUT 2>/dev/null | grep -o "CELLGUARD$1_[AB]" | head -1)
    [ -n "$act" ] || { echo 0; return; }
    "$bin" -S "$act" 2>/dev/null | grep -c '^-A'
}

inactive_rules_of() { # inactive_rules_of <fam>
    if [ "$1" = "6" ]; then bin=$IPT6; else bin=$IPT; fi
    act=$("$bin" -S OUTPUT 2>/dev/null | grep -o "CELLGUARD$1_[AB]" | head -1)
    if [ "$act" = "CELLGUARD$1_A" ]; then other="CELLGUARD$1_B"; else other="CELLGUARD$1_A"; fi
    "$bin" -S "$other" 2>/dev/null | grep -c '^-A'
}

chains_of() { # chains_of <fam>
    if [ "$1" = "6" ]; then bin=$IPT6; else bin=$IPT; fi
    "$bin" -S 2>/dev/null | grep -c "^-N CELLGUARD$1_"
}

count_jumps() {
    "$IPT" -S OUTPUT | grep -c 'CELLGUARD'
}

netd_intact() {
    # fw_OUTPUT rule and jump must survive every operation.
    if "$IPT" -C OUTPUT -j fw_OUTPUT >/dev/null 2>&1 &&
        "$IPT" -C fw_OUTPUT -m owner --uid-owner 10100 -j REJECT >/dev/null 2>&1; then
        echo yes
    else
        echo no
    fi
}

# ---------------------------------------------------------------------------
section "T1 - apply rules for two blocked UIDs"
reset_env
OUT=$("$CTL" apply force)
check "apply returns ok" "ok" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "ipv4 rules created" "2" "$(rules_of 4)"
check "ipv6 rules created" "2" "$(rules_of 6)"
check "single jump in OUTPUT" "1" "$(count_jumps)"
check "netd chains untouched" "yes" "$(netd_intact)"
check "blocked app on cellular => REJECT" "REJECT" "$(sim 10123 rmnet_data0)"
check "blocked app on wifi => ACCEPT" "ACCEPT" "$(sim 10123 wlan0)"
check "allowed app on cellular => ACCEPT" "ACCEPT" "$(sim 10199 rmnet_data0)"
check "allowed app on wifi => ACCEPT" "ACCEPT" "$(sim 10199 wlan0)"
check "no rule references wlan0" "0" "$("$IPT" -S CELLGUARD4_A | grep -c wlan0)"

# ---------------------------------------------------------------------------
section "T2 - idempotence"
before=$("$IPT" -S OUTPUT)
"$CTL" apply >/dev/null
"$CTL" apply >/dev/null
after=$("$IPT" -S OUTPUT)
check "rule count stable" "2" "$(rules_of 4)"
check "still one jump" "1" "$(count_jumps)"
check "OUTPUT chain byte-identical after repeated applies" "$before" "$after"
check "only one CELLGUARD chain retained" "1" "$(chains_of 4)"

# ---------------------------------------------------------------------------
section "T3 - drop mode"
reset_env
sed -i 's/^mode=reject/mode=drop/' "$CELLGUARD_STATE/rules.conf"
"$CTL" apply >/dev/null
check "drop target used" "DROP" "$(sim 10123 rmnet_data0)"
check "allowed app unaffected" "ACCEPT" "$(sim 10199 rmnet_data0)"
reset_env

# ---------------------------------------------------------------------------
section "T4 - cellular interface change"
"$CTL" interfaces rmnet_data0,rmnet_data1 >/dev/null
check "rules cover both interfaces" "4" "$(rules_of 4)"
check "new interface blocked" "REJECT" "$(sim 10123 rmnet_data1)"
check "wifi still allowed" "ACCEPT" "$(sim 10123 wlan0)"
"$CTL" interfaces rmnet_data0 >/dev/null
check "rules shrink when interface disappears" "2" "$(rules_of 4)"

# ---------------------------------------------------------------------------
section "T5 - invalid configurations are rejected"
reset_env
printf 'CELLGUARD 1\nenabled=1\nblocked=1000\n' > "$WORK/bad1.conf"
OUT=$("$CTL" sync "$WORK/bad1.conf")
check "system UID rejected" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "error reported" "invalid_config" "$(echo "$OUT" | grep '^ERROR=' | cut -d= -f2)"
printf 'CELLGUARD 1\nenabled=1\nblocked=0\n' > "$WORK/bad2.conf"
check "root UID rejected" "error" "$("$CTL" sync "$WORK/bad2.conf" | grep '^RESULT=' | cut -d= -f2)"
printf 'CELLGUARD 1\nenabled=1\nblocked=999999\n' > "$WORK/bad3.conf"
check "non app UID rejected" "error" "$("$CTL" sync "$WORK/bad3.conf" | grep '^RESULT=' | cut -d= -f2)"
printf 'rm -rf /; blocked=10123\n' > "$WORK/bad4.conf"
check "header required" "error" "$("$CTL" sync "$WORK/bad4.conf" | grep '^RESULT=' | cut -d= -f2)"
printf 'CELLGUARD 1\nenabled=1\nblocked=10123\n' > "$WORK/bad5.conf"
check "valid config accepted" "ok" "$("$CTL" sync "$WORK/bad5.conf" | grep '^RESULT=' | cut -d= -f2)"
check "valid config applied" "1" "$(rules_of 4)"

# ---------------------------------------------------------------------------
section "T6 - panic recovery"
reset_env
"$CTL" apply force >/dev/null
check "rules present before panic" "2" "$(rules_of 4)"
OUT=$("$CTL" panic)
check "panic returns ok" "ok" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "no CELLGUARD jump left" "0" "$(count_jumps)"
check "no CELLGUARD chain left (v4)" "0" "$(chains_of 4)"
check "no CELLGUARD chain left (v6)" "0" "$(chains_of 6)"
check "blocked app regains access" "ACCEPT" "$(sim 10123 rmnet_data0)"
check "netd chains untouched" "yes" "$(netd_intact)"
check "config marked disabled" "0" "$(grep '^enabled=' "$CELLGUARD_STATE/rules.conf" | cut -d= -f2)"
OUT=$("$CTL" status)
check "status reports disabled" "0" "$(echo "$OUT" | grep '^enabled=' | cut -d= -f2)"

section "T7 - re-enable after panic"
"$CTL" enable >/dev/null
check "rules restored" "2" "$(rules_of 4)"
check "blocked again" "REJECT" "$(sim 10123 rmnet_data0)"

# ---------------------------------------------------------------------------
section "T8 - unknown interface is never blocked"
reset_env
rm -rf "$CELLGUARD_SYSFS"/*
: > "$CELLGUARD_STATE/interfaces.conf"
"$CTL" panic >/dev/null
printf 'CELLGUARD 1\nenabled=1\nmode=reject\nblocked=10123\nblocked=10145\n' > "$CELLGUARD_STATE/rules.conf"
OUT=$("$CTL" apply force)
check "apply still succeeds" "ok" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "no rules without cellular interface" "0" "$(count_jumps)"
check "warning reported" "no_cell_interface" "$(echo "$OUT" | grep '^warnings=' | cut -d= -f2)"
check "traffic unaffected" "ACCEPT" "$(sim 10123 wlan0)"

section "T9 - heuristic discovery of cellular interfaces"
reset_env
: > "$CELLGUARD_STATE/interfaces.conf"
mkdir -p "$CELLGUARD_SYSFS/rmnet_data0" "$CELLGUARD_SYSFS/wlan0" "$CELLGUARD_SYSFS/eth0"
"$CTL" apply force >/dev/null
check "heuristic finds rmnet_data0" "2" "$(rules_of 4)"
check "heuristic ignores wlan0/eth0" "0" "$("$IPT" -S CELLGUARD4_A | grep -cE 'wlan0|eth0')"
check "blocked on heuristic interface" "REJECT" "$(sim 10123 rmnet_data0)"
rm -rf "$CELLGUARD_SYSFS"/*

# ---------------------------------------------------------------------------
section "T10 - daemon repairs an externally deleted jump"
reset_env
"$CTL" apply force >/dev/null
"$IPT" -D OUTPUT -j "$("$IPT" -S OUTPUT | grep -o 'CELLGUARD4_[AB]' | head -1)" >/dev/null
check "jump deleted externally" "0" "$(count_jumps)"
CELLGUARD_INTERVAL=1 CELLGUARD_VERIFY_EVERY=1 "$CELLGUARD_MODDIR/bin/cellguardd" &
DPID=$!
sleep 5
check "daemon re-inserted the jump" "1" "$(count_jumps)"
check "daemon heartbeat present" "yes" "$([ -f "$CELLGUARD_STATE/daemon.heartbeat" ] && echo yes || echo no)"
check "blocking effective again" "REJECT" "$(sim 10123 rmnet_data0)"
touch "$CELLGUARD_STATE/stop"
sleep 2
kill "$DPID" 2>/dev/null
check "daemon stopped" "0" "$([ -f "$CELLGUARD_STATE/daemon.pid" ] && echo 1 || echo 0)"
rm -f "$CELLGUARD_STATE/stop"

# ---------------------------------------------------------------------------
section "T11 - concurrent applies stay consistent"
reset_env
"$CTL" apply force >/dev/null &
P1=$!
"$CTL" apply force >/dev/null &
P2=$!
"$CTL" apply >/dev/null &
P3=$!
wait $P1 $P2 $P3
check "single jump after concurrency" "1" "$(count_jumps)"
check "rule count intact" "2" "$(rules_of 4)"
check "no orphan rules in inactive chain" "0" "$(inactive_rules_of 4)"
check "at most two engine chains (double buffer)" "yes" "$([ "$(chains_of 4)" -le 2 ] && echo yes || echo no)"

# ---------------------------------------------------------------------------
section "T12 - engine self test"
OUT=$("$CTL" selftest)
check "owner match supported (v4)" "1" "$(echo "$OUT" | grep '^owner_match_v4=' | cut -d= -f2)"
check "output interface match (v4)" "1" "$(echo "$OUT" | grep '^oif_match_v4=' | cut -d= -f2)"
check "selftest ok" "ok" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "selftest leaves no chain" "0" "$("$IPT" -S | grep -c 'CELLGUARD_TEST')"

# ---------------------------------------------------------------------------
section "T13 - status contract"
OUT=$("$CTL" status)
for key in version module daemon enabled mode cell_ifaces blocked_uids iptables jump_v4 rules_v4 ip6tables jump_v6 rules_v6 last_apply last_error warnings; do
    if echo "$OUT" | grep -q "^$key="; then ok "status exposes $key"; else ko "status missing $key"; fi
done
check "blocked_uids count" "2" "$(echo "$OUT" | grep '^blocked_uids=' | cut -d= -f2)"
check "cell_ifaces reported" "rmnet_data0" "$(echo "$OUT" | grep '^cell_ifaces=' | cut -d= -f2)"

# ---------------------------------------------------------------------------
section "T14 - uninstall leaves no trace"
reset_env
"$CTL" apply force >/dev/null
cp "$HERE/../magisk/uninstall.sh" "$CELLGUARD_MODDIR/uninstall.sh"
sed -i '1s|.*|#!/usr/bin/env sh|' "$CELLGUARD_MODDIR/uninstall.sh"
sh "$CELLGUARD_MODDIR/uninstall.sh" >/dev/null 2>&1
check "no CELLGUARD jump" "0" "$(count_jumps)"
check "no CELLGUARD chains (v4)" "0" "$(chains_of 4)"
check "no CELLGUARD chains (v6)" "0" "$(chains_of 6)"
check "netd rules preserved" "yes" "$(netd_intact)"
check "state directory removed" "0" "$([ -d "$CELLGUARD_STATE" ] && echo 1 || echo 0)"

# ---------------------------------------------------------------------------
printf '\n==========================================\n'
printf 'PASS: %d   FAIL: %d\n' "$PASS" "$FAIL"
if [ "$FAIL" -ne 0 ]; then
    printf 'Failed tests:%b\n' "$FAILED_NAMES"
    printf 'Work dir kept: %s\n' "$WORK"
    exit 1
fi
rm -rf "$WORK"
printf '\033[32mAll engine tests passed\033[0m\n'
exit 0
