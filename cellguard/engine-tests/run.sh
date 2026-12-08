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
    rm -rf "$CELLGUARD_STATE"/*.conf "$CELLGUARD_STATE"/rules.pending "$CELLGUARD_STATE"/applied.sig "$CELLGUARD_STATE"/refresh
    printf 'CELLGUARD 1\nenabled=1\nmode=reject\nblocked=10123\nblocked=10145\n' > "$CELLGUARD_STATE/rules.conf"
    printf 'rmnet_data0\n' > "$CELLGUARD_STATE/interfaces.conf"
}


make_module_zip() { # make_module_zip -> $WORK/mod.zip, scripts made host-runnable
    rm -rf "$WORK/modsrc" "$WORK/mod.zip"
    mkdir -p "$WORK/modsrc"
    cp -r "$HERE/../magisk/." "$WORK/modsrc/"
    sed -i '1s|.*|#!/usr/bin/env sh|' "$WORK/modsrc/bin/cellguardctl" "$WORK/modsrc/bin/cellguardd" "$WORK/modsrc/bin/cellguard-install.sh"
    chmod 755 "$WORK/modsrc"/bin/*
    ( cd "$WORK/modsrc" && python3 -m zipfile -c "$WORK/mod.zip" . >/dev/null )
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
section "T4b - disabled configuration"
reset_env
printf 'CELLGUARD 1\nenabled=0\nmode=reject\n' > "$WORK/off.conf"
OUT=$("$CTL" sync "$WORK/off.conf")
check "disabled sync accepted" "ok" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "no rule for a disabled engine" "0" "$(rules_of 4)"
check "no jump for a disabled engine" "0" "$(count_jumps)"
check "disabled engine reports no effective UID" "0" "$(status_field blocked_uids)"
printf 'CELLGUARD 1\nenabled=0\nmode=reject\nblocked=10123\n' > "$WORK/off-uids.conf"
OUT=$("$CTL" sync "$WORK/off-uids.conf")
check "disabled sync with stored UIDs accepted" "ok" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "stored UID is inert while disabled" "0" "$(status_field blocked_uids)"
check "stored UID applies no rule" "0" "$(rules_of 4)"
check "traffic allowed while disabled" "ACCEPT" "$(sim 10123 rmnet_data0)"

# ---------------------------------------------------------------------------
section "T4c - canonical rule listing for the app verifier"
reset_env
"$CTL" apply force >/dev/null
LIST=$("$CTL" status)
check "one v4 line per uid and interface" "2" "$(echo "$LIST" | grep -c '^R|4|')"
check "v4 line carries every field" \
    "4|CELLGUARD4_A|10123|rmnet_data0|REJECT|icmp-port-unreachable" \
    "$(echo "$LIST" | grep '^R|4|' | grep '|10123|' | head -n 1 | sed 's/^R|//')"
check "v6 line uses the icmp6 reject code" "icmp6-port-unreachable" \
    "$(echo "$LIST" | grep '^R|6|' | head -n 1 | cut -d'|' -f7)"
check "the jump is reported with its position" "J|4|OUTPUT|CELLGUARD4_A|1|jump|0" "$(echo "$LIST" | grep '^J|4|')"
check "v4 listing is readable" "1" "$(echo "$LIST" | grep '^rules_dump_4=' | cut -d= -f2)"
check "v6 listing is readable" "1" "$(echo "$LIST" | grep '^rules_dump_6=' | cut -d= -f2)"
"$CTL" interfaces rmnet_data0,rmnet_data1 >/dev/null
check "a new interface appears in the listing" "2" "$("$CTL" status | grep -c '^R|4|.*rmnet_data1')"
"$CTL" interfaces rmnet_data0 >/dev/null
check "a removed interface leaves no line" "0" "$("$CTL" status | grep -c '^R|4|.*rmnet_data1')"
printf 'CELLGUARD 1\nenabled=1\nmode=drop\nblocked=10123\nblocked=10145\n' > "$CELLGUARD_STATE/rules.conf"
"$CTL" apply force >/dev/null
check "drop mode is listed without a reject code" "DROP|-" \
    "$("$CTL" status | grep '^R|4|' | head -n 1 | cut -d'|' -f6,7 | sed 's/^DROP-$/DROP|-/')"
ACT=$("$CTL" status | grep '^J|4|' | cut -d'|' -f4)
"$IPT" -A "$ACT" -m owner --uid-owner 10123 -o rmnet_data0 -j ACCEPT
check "a foreign rule is not described as a CELLGUARD rule" "0" "$("$CTL" status | grep -c '^R|4|.*|ACCEPT|')"
check "a foreign rule is reported as unverifiable" "1" "$("$CTL" status | grep -c '^U|4|')"
"$IPT" -F "$ACT"
"$IPT" -A "$ACT" -j LOG
check "an unknown rule shape is flagged" "1" "$("$CTL" status | grep -c '^U|4|')"
"$IPT" -F "$ACT"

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
check "config without mode rejected" "error" "$("$CTL" sync "$WORK/bad5.conf" | grep '^RESULT=' | cut -d= -f2)"
check "missing mode reported" "missing_mode" "$("$CTL" sync "$WORK/bad5.conf" | grep '^ERROR=' | cut -d= -f2)"
printf 'CELLGUARD 1\nenabled=1\nmode=reject\nblocked=10123\n' > "$WORK/good.conf"
check "valid config accepted" "ok" "$("$CTL" sync "$WORK/good.conf" | grep '^RESULT=' | cut -d= -f2)"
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
section "T15 - rejected configuration leaves engine and config untouched"
reset_env
"$CTL" apply force >/dev/null
conf_before=$(cat "$CELLGUARD_STATE/rules.conf")
kernel_before=$("$IPT" -S OUTPUT)
printf 'CELLGUARD 1\nenabled=1\nblocked=999\n' > "$WORK/bad-sync.conf"
OUT=$("$CTL" sync "$WORK/bad-sync.conf")
check "invalid candidate rejected" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "reason is invalid_config" "invalid_config" "$(echo "$OUT" | grep '^ERROR=' | cut -d= -f2)"
check "rules.conf untouched" "$conf_before" "$(cat "$CELLGUARD_STATE/rules.conf")"
check "kernel untouched" "$kernel_before" "$("$IPT" -S OUTPUT)"
check "no candidate left behind" "0" "$(status_field pending)"

# ---------------------------------------------------------------------------
section "T16 - IPv4 chain failure rolls back to the previous configuration"
reset_env
"$CTL" apply force >/dev/null
conf_before=$(cat "$CELLGUARD_STATE/rules.conf")
printf 'CELLGUARD 1\nenabled=1\nmode=reject\nblocked=10123\nblocked=10145\nblocked=10155\n' > "$WORK/cand3.conf"
OUT=$(FAKE_FAIL=N:CELLGUARD4_A,N:CELLGUARD4_B,A:CELLGUARD4_A,A:CELLGUARD4_B "$CTL" sync "$WORK/cand3.conf")
check "sync reports error" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "rollback reported ok" "ok" "$(echo "$OUT" | grep '^ROLLBACK=' | cut -d= -f2)"
check "rules.conf keeps the previous config" "$conf_before" "$(cat "$CELLGUARD_STATE/rules.conf")"
check "previous rules still installed" "2" "$(rules_of 4)"
check "previous blocking still effective" "REJECT" "$(sim 10123 rmnet_data0)"
check "candidate uid not blocked" "ACCEPT" "$(sim 10155 rmnet_data0)"
check "no candidate left behind" "0" "$(status_field pending)"

# ---------------------------------------------------------------------------
section "T17 - IPv6 failure after a successful IPv4 pass restores both families"
reset_env
"$CTL" apply force >/dev/null
conf_before=$(cat "$CELLGUARD_STATE/rules.conf")
OUT=$(FAKE_FAIL=N:CELLGUARD6_A,N:CELLGUARD6_B,A:CELLGUARD6_A,A:CELLGUARD6_B "$CTL" sync "$WORK/cand3.conf")
check "sync reports error" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "rollback reported ok" "ok" "$(echo "$OUT" | grep '^ROLLBACK=' | cut -d= -f2)"
check "ipv4 restored to 2 rules" "2" "$(rules_of 4)"
check "ipv6 restored to 2 rules" "2" "$(rules_of 6)"
check "candidate uid not blocked (v4)" "ACCEPT" "$(sim 10155 rmnet_data0)"
check "previous uid still blocked (v4)" "REJECT" "$(sim 10123 rmnet_data0)"
check "config unchanged" "$conf_before" "$(cat "$CELLGUARD_STATE/rules.conf")"

# ---------------------------------------------------------------------------
section "T18 - jump switch failure keeps the previous chain in front of traffic"
reset_env
"$CTL" apply force >/dev/null
OUT=$(FAKE_FAIL=I:OUTPUT "$CTL" sync "$WORK/cand3.conf")
check "sync reports error" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "rollback reported ok" "ok" "$(echo "$OUT" | grep '^ROLLBACK=' | cut -d= -f2)"
check "one jump only" "1" "$(count_jumps)"
check "previous rule count still effective" "2" "$(rules_of 4)"
check "candidate uid not blocked" "ACCEPT" "$(sim 10155 rmnet_data0)"
check "previous uid blocked" "REJECT" "$(sim 10123 rmnet_data0)"

# ---------------------------------------------------------------------------
section "T19 - promotion failure never keeps unvalidated rules"
reset_env
"$CTL" apply force >/dev/null
rm -f "$CELLGUARD_STATE/rules.conf"
mkdir -p "$CELLGUARD_STATE/rules.conf"
chmod 500 "$CELLGUARD_STATE/rules.conf"
OUT=$("$CTL" sync "$WORK/cand3.conf")
check "sync reports error" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "reason is write_failed" "write_failed" "$(echo "$OUT" | grep '^ERROR=' | cut -d= -f2)"
check "unvalidated rules removed" "0" "$(count_jumps)"
chmod 700 "$CELLGUARD_STATE/rules.conf"
rm -rf "$CELLGUARD_STATE/rules.conf"
reset_env

# ---------------------------------------------------------------------------
section "T20 - the daemon never applies an unvalidated candidate"
reset_env
"$CTL" apply force >/dev/null
printf 'CELLGUARD 1\nenabled=1\nmode=reject\nblocked=10123\nblocked=10145\nblocked=10155\n' > "$CELLGUARD_STATE/rules.pending"
check "candidate visible in status" "1" "$(status_field pending)"
CELLGUARD_INTERVAL=1 CELLGUARD_VERIFY_EVERY=1 "$CELLGUARD_MODDIR/bin/cellguardd" &
DPID=$!
sleep 5
check "daemon ignored the candidate" "2" "$(rules_of 4)"
check "candidate uid still allowed" "ACCEPT" "$(sim 10155 rmnet_data0)"
check "candidate dropped by the daemon" "0" "$(status_field pending)"
touch "$CELLGUARD_STATE/stop"
sleep 2
kill "$DPID" 2>/dev/null
rm -f "$CELLGUARD_STATE/stop"

# ---------------------------------------------------------------------------
section "T21 - rapid successive updates converge"
reset_env
for n in 3 4 5 2 6; do
    {
        printf 'CELLGUARD 1\nenabled=1\nmode=reject\n'
        i=1
        while [ "$i" -le "$n" ]; do echo "blocked=1010$i"; i=$((i + 1)); done
    } > "$WORK/rapid.conf"
    "$CTL" sync "$WORK/rapid.conf" >/dev/null
done
check "final rule count matches last config" "6" "$(rules_of 4)"
check "no orphan in the inactive chain" "0" "$(inactive_rules_of 4)"
check "single jump after rapid updates" "1" "$(count_jumps)"
check "rules.conf matches the last update" "6" "$(grep -c '^blocked=' "$CELLGUARD_STATE/rules.conf")"

# ---------------------------------------------------------------------------
section "T22 - configuration without cellular interface is pending, applied on return"
reset_env
: > "$CELLGUARD_STATE/interfaces.conf"
rm -rf "$CELLGUARD_SYSFS"/*
"$CTL" panic >/dev/null
printf 'CELLGUARD 1\nenabled=1\nmode=reject\nblocked=10123\nblocked=10145\n' > "$WORK/noif.conf"
OUT=$("$CTL" sync "$WORK/noif.conf")
check "sync accepted without interface" "ok" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "warning reported" "no_cell_interface" "$(echo "$OUT" | grep '^warnings=' | cut -d= -f2)"
check "configuration committed" "2" "$(status_field blocked_uids)"
check "no rules while no interface" "0" "$(count_jumps)"
printf 'rmnet_data0\n' > "$CELLGUARD_STATE/interfaces.conf"
"$CTL" apply force >/dev/null
check "rules applied when the interface returns" "2" "$(rules_of 4)"
check "blocking effective after return" "REJECT" "$(sim 10123 rmnet_data0)"

# ---------------------------------------------------------------------------
section "T23 - module update preserves the user configuration"
reset_env
"$CTL" apply force >/dev/null
sed -i 's/^mode=reject/mode=drop/' "$CELLGUARD_STATE/rules.conf"
"$CTL" apply force >/dev/null
conf_before=$(cat "$CELLGUARD_STATE/rules.conf")
make_module_zip
SHA=$(sha256sum "$WORK/mod.zip" | cut -d' ' -f1)
OUT=$(sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "$SHA")
check "update succeeds" "ok" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "rules.conf preserved" "$conf_before" "$(cat "$CELLGUARD_STATE/rules.conf")"
check "enabled state preserved" "1" "$(echo "$OUT" | grep '^STATE_ENABLED=' | cut -d= -f2)"
check "mode preserved" "drop" "$(echo "$OUT" | grep '^STATE_MODE=' | cut -d= -f2)"
check "blocked count preserved" "2" "$(echo "$OUT" | grep '^STATE_BLOCKED=' | cut -d= -f2)"
check "rules still applied after update" "2" "$(rules_of 4)"
check "drop mode still effective" "DROP" "$(sim 10123 rmnet_data0)"
check "no temporary module directory" "0" "$([ -d "$CELLGUARD_MODDIR.new" ] && echo 1 || echo 0)"
"$CELLGUARD_MODDIR/bin/cellguardctl" daemon stop >/dev/null 2>&1

# ---------------------------------------------------------------------------
section "T24 - failed update keeps the working engine and its rules"
reset_env
"$CTL" apply force >/dev/null
conf_before=$(cat "$CELLGUARD_STATE/rules.conf")
OUT=$(sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "0000000000000000000000000000000000000000000000000000000000000000")
check "bad checksum rejected" "checksum_mismatch" "$(echo "$OUT" | grep '^ERROR=' | cut -d= -f2)"
check "engine still installed" "yes" "$([ -x "$CELLGUARD_MODDIR/bin/cellguardctl" ] && echo yes || echo no)"
check "configuration intact" "$conf_before" "$(cat "$CELLGUARD_STATE/rules.conf")"
check "rules still applied" "2" "$(rules_of 4)"
check "daemon restarted after failure" "yes" "$([ -f "$CELLGUARD_STATE/daemon.pid" ] && echo yes || echo no)"
"$CELLGUARD_MODDIR/bin/cellguardctl" daemon stop >/dev/null 2>&1


# ---------------------------------------------------------------------------
section "T25 - a restore that cannot be proven is reported as failed"
reset_env
"$CTL" apply force >/dev/null
conf_before=$(cat "$CELLGUARD_STATE/rules.conf")
"$IPT" -F CELLGUARD4_A   # external damage: the live chain lost its rules
OUT=$(FAKE_FAIL=N:CELLGUARD4_A,N:CELLGUARD4_B "$CTL" sync "$WORK/cand3.conf")
check "sync reports error" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "rollback is reported failed, not ok" "failed" "$(echo "$OUT" | grep '^ROLLBACK=' | cut -d= -f2)"
check "config unchanged after a failed restore" "$conf_before" "$(cat "$CELLGUARD_STATE/rules.conf")"
check "the damage stays visible in the status" "0" "$(status_field rules_v4)"

# ---------------------------------------------------------------------------
section "T26 - a rule with an extra condition is not a CELLGUARD rule"
reset_env
"$CTL" apply force >/dev/null
ACT=$("$IPT" -S OUTPUT | grep -o 'CELLGUARD4_[AB]' | head -1)
"$IPT" -F "$ACT"
"$IPT" -A "$ACT" -s 10.0.0.1 -m owner --uid-owner 10123 -o rmnet_data0 -j REJECT --reject-with icmp-port-unreachable
check "source-restricted rule is not described as R" "0" "$("$CTL" status | grep -c '^R|4|')"
check "source-restricted rule is reported as unverifiable" "1" "$("$CTL" status | grep -c '^U|4|')"
check "unparsed count reported" "1" "$(status_field unparsed_v4)"
"$IPT" -F "$ACT"
"$IPT" -A "$ACT" '!' -o rmnet_data0 -m owner --uid-owner 10123 -j REJECT --reject-with icmp-port-unreachable
check "negated interface is not described as R" "0" "$("$CTL" status | grep -c '^R|4|')"
check "negated interface is reported as unverifiable" "1" "$("$CTL" status | grep -c '^U|4|')"
"$IPT" -F "$ACT"
"$IPT" -A "$ACT" -p tcp -m owner --uid-owner 10123 -o rmnet_data0 -j REJECT --reject-with icmp-port-unreachable
check "protocol-restricted rule is reported as unverifiable" "1" "$("$CTL" status | grep -c '^U|4|')"
"$IPT" -F "$ACT"
"$IPT" -A "$ACT" -m owner --uid-owner 10123 -o rmnet_data0 -j ACCEPT
check "wrong target is reported as unverifiable" "1" "$("$CTL" status | grep -c '^U|4|')"

# ---------------------------------------------------------------------------
section "T27 - the jump must be the first rule of OUTPUT"
reset_env
"$CTL" apply force >/dev/null
ACT=$("$IPT" -S OUTPUT | grep -o 'CELLGUARD4_[AB]' | head -1)
"$IPT" -D OUTPUT -j "$ACT"
"$IPT" -I OUTPUT 1 -j ACCEPT
"$IPT" -A OUTPUT -j "$ACT"
check "a jump after ACCEPT is not counted as protecting" "0" "$(status_field jump_v4)"
check "the jump position is reported" "3" "$("$CTL" status | grep '^J|4|' | cut -d'|' -f5)"
check "apply repairs the position" "ok" "$("$CTL" apply force | grep '^RESULT=' | cut -d= -f2)"
check "the jump is first again" "1" "$(status_field jump_v4)"
check "the foreign ACCEPT rule is preserved" "1" "$("$IPT" -S OUTPUT | grep -c '^-A OUTPUT -j ACCEPT')"
check "blocking effective" "REJECT" "$(sim 10123 rmnet_data0)"

# ---------------------------------------------------------------------------
section "T28 - a foreign CELLGUARD chain is detected and never touched"
reset_env
"$CTL" apply force >/dev/null
"$IPT" -N CELLGUARD4_C
"$IPT" -A CELLGUARD4_C -m owner --uid-owner 10123 -j DROP
check "foreign chain is reported" "1" "$("$CTL" status | grep -c '^C|4|CELLGUARD4_C')"
check "apply refuses to report success" "error" "$("$CTL" apply force | grep '^RESULT=' | cut -d= -f2)"
check "foreign chain content untouched" "1" "$("$IPT" -S CELLGUARD4_C | grep -c '^-A')"
"$IPT" -F CELLGUARD4_C; "$IPT" -X CELLGUARD4_C
check "apply succeeds once the foreign chain is gone" "ok" "$("$CTL" apply force | grep '^RESULT=' | cut -d= -f2)"

# ---------------------------------------------------------------------------
section "T29 - an unreadable family is never an empty family"
reset_env
"$CTL" apply force >/dev/null
check "readable family reports its rules" "2" "$(status_field rules_v4)"
OUT=$(FAKE_FAIL=S:OUTPUT "$CTL" status)
check "unreadable family is flagged" "0" "$(echo "$OUT" | grep '^rules_dump_4=' | cut -d= -f2)"
check "unreadable family is not counted as empty" "0" "$(echo "$OUT" | grep '^jump_v4=' | cut -d= -f2)"
check "apply fails when a family cannot be read" "error" "$(FAKE_FAIL=S:OUTPUT "$CTL" apply force | grep '^RESULT=' | cut -d= -f2)"

# ---------------------------------------------------------------------------
section "T30 - selftest never touches a chain it did not create"
reset_env
"$IPT" -N CELLGUARD_TEST
"$IPT" -A CELLGUARD_TEST -m owner --uid-owner 10111 -j ACCEPT
OUT=$("$CTL" selftest)
check "selftest passes" "ok" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "pre-existing chain still exists" "1" "$("$IPT" -S CELLGUARD_TEST | grep -c '^-A')"
check "pre-existing chain content unchanged" "-A CELLGUARD_TEST -m owner --uid-owner 10111 -j ACCEPT" "$("$IPT" -S CELLGUARD_TEST | grep '^-A')"
check "no temporary chain left" "0" "$("$IPT" -S | grep -c 'CELLGUARD_T[0-9]')"
"$IPT" -F CELLGUARD_TEST; "$IPT" -X CELLGUARD_TEST

# ---------------------------------------------------------------------------
section "T31 - panic proves the kernel is clean or fails"
reset_env
"$CTL" apply force >/dev/null
"$IPT" -N CELLGUARD4_Z
"$IPT" -A CELLGUARD4_Z -j DROP
OUT=$("$CTL" panic)
check "panic refuses a residual chain" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "residual chain still there" "1" "$("$IPT" -S | grep -c '^-N CELLGUARD4_Z')"
"$IPT" -F CELLGUARD4_Z; "$IPT" -X CELLGUARD4_Z
OUT=$("$CTL" panic)
check "panic succeeds on a clean table" "ok" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "no CELLGUARD chain left" "0" "$("$IPT" -S | grep -c '^-N CELLGUARD')"
check "no CELLGUARD rule left" "0" "$("$IPT" -S | grep -c 'CELLGUARD')"
check "configuration disabled" "0" "$(status_field enabled)"
check "panic without a backend fails" "error" "$(CELLGUARD_IPT4=/nonexistent "$CTL" panic | grep '^RESULT=' | cut -d= -f2)"

# ---------------------------------------------------------------------------
section "T32 - a corrupted configuration never tears the firewall down"
reset_env
"$CTL" apply force >/dev/null
before=$("$IPT" -S CELLGUARD4_A | grep -c '^-A')
printf 'GARBAGE\n' > "$CELLGUARD_STATE/rules.conf"
check "apply reports the config error" "error" "$("$CTL" apply force | grep '^RESULT=' | cut -d= -f2)"
check "rules are still installed" "$before" "$("$IPT" -S CELLGUARD4_A | grep -c '^-A')"
check "blocking still effective" "REJECT" "$(sim 10123 rmnet_data0)"
printf 'CELLGUARD 1\nenabled=1\nmode=garbage\nblocked=10123\n' > "$CELLGUARD_STATE/rules.conf"
check "unknown mode is rejected" "config_bad_mode" "$("$CTL" apply force | grep '^ERROR=' | cut -d= -f2)"
check "rules still installed after a bad mode" "$before" "$("$IPT" -S CELLGUARD4_A | grep -c '^-A')"
printf 'CELLGUARD 1\nenabled=1\nmode=reject\nmode=drop\nblocked=10123\n' > "$CELLGUARD_STATE/rules.conf"
check "duplicate mode is rejected" "config_duplicate_mode" "$("$CTL" apply force | grep '^ERROR=' | cut -d= -f2)"
printf 'CELLGUARD 1\nenabled=1\nmode=reject\nblocked=10123\nblocked=notauid\n' > "$CELLGUARD_STATE/rules.conf"
check "invalid uid is rejected" "config_bad_uid" "$("$CTL" apply force | grep '^ERROR=' | cut -d= -f2)"

# ---------------------------------------------------------------------------
section "T33 - the status carries a protocol version and an end marker"
reset_env
OUT=$("$CTL" status)
check "protocol version" "2" "$(echo "$OUT" | grep '^proto=' | cut -d= -f2)"
check "end marker" "ok" "$(echo "$OUT" | grep '^END=' | cut -d= -f2)"
check "end marker terminates the listing" "END=ok" "$(echo "$OUT" | grep -A0 '^END=ok' | tail -n 1)"

# ---------------------------------------------------------------------------
section "T34 - the daemon repairs a same-count content change"
reset_env
"$CTL" apply force >/dev/null
ACT=$("$IPT" -S OUTPUT | grep -o 'CELLGUARD4_[AB]' | head -1)
# Same number of rules, wrong UID: a counter-based check cannot see it.
"$IPT" -D "$ACT" -m owner --uid-owner 10123 -o rmnet_data0 -j REJECT --reject-with icmp-port-unreachable
"$IPT" -A "$ACT" -m owner --uid-owner 10199 -o rmnet_data0 -j REJECT --reject-with icmp-port-unreachable
check "the damage keeps the rule count" "2" "$(rules_of 4)"
check "the damaged uid is not blocked as configured" "ACCEPT" "$(sim 10123 rmnet_data0)"
CELLGUARD_INTERVAL=1 CELLGUARD_VERIFY_EVERY=1 "$CELLGUARD_MODDIR/bin/cellguardd" &
DPID=$!
sleep 5
check "daemon restored the configured rule" "REJECT" "$(sim 10123 rmnet_data0)"
check "daemon removed the foreign uid rule" "ACCEPT" "$(sim 10199 rmnet_data0)"
touch "$CELLGUARD_STATE/stop"
sleep 2
kill "$DPID" 2>/dev/null
check "daemon stopped" "0" "$([ -f "$CELLGUARD_STATE/daemon.pid" ] && echo 1 || echo 0)"
rm -f "$CELLGUARD_STATE/stop"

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
