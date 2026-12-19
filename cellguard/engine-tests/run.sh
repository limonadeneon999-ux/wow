#!/usr/bin/env bash
# CELLGUARD engine integration test suite.
#
# Runs the real cellguardctl / cellguardd scripts against a simulated
# iptables/ip6tables filter table (engine-tests/fakebin). This validates the
# rule generation, chain isolation, interface targeting, idempotence, recovery
# and daemon repair logic without requiring a rooted phone.
set -u

HERE=$(cd "$(dirname "$0")" && pwd)
SRC=${CELLGUARD_SRC:-$HERE/../magisk/bin}
WORK=$(mktemp -d /tmp/cellguard-tests.XXXXXX)
PASS=0
FAIL=0
FAILED_NAMES=""

export WORK
export FAKE_IPT_STATE=$WORK/iptables.json
export CELLGUARD_MODDIR=$WORK/mod
export CELLGUARD_STATE=$WORK/state
export CELLGUARD_SYSFS=$WORK/sysnet
export CELLGUARD_IPT4=$HERE/fakebin/iptables
export CELLGUARD_IPT6=$HERE/fakebin/ip6tables

# The suite also provides the tools a device ships (unzip via Magisk's busybox):
# the installer's real extraction path is exercised instead of being skipped.
export PATH="$HERE/fakebin:$PATH"

mkdir -p "$CELLGUARD_MODDIR/bin" "$CELLGUARD_STATE" "$CELLGUARD_SYSFS"
# Every runtime script the module ships, so the fixture is a real install.
cp "$SRC"/* "$CELLGUARD_MODDIR/bin/"
# The shipped scripts target /system/bin/sh; the harness runs on a Linux host.
for f in "$CELLGUARD_MODDIR/bin"/*; do
    sed -i '1s|.*|#!/usr/bin/env sh|' "$f"
done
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

# A daemon left over from a previous section would recreate the state directory
# behind a test and hide real behaviour: stop only the daemons that belong to
# this fixture (same CELLGUARD_STATE in their environment).
kill_stray_daemons() {
    for d in /proc/[0-9]*; do
        p=${d#/proc/}
        [ -r "$d/cmdline" ] || continue
        case "$(tr '\000' ' ' < "$d/cmdline" 2>/dev/null)" in
            *cellguardd*) : ;;
            *) continue ;;
        esac
        if tr '\000' '\n' < "$d/environ" 2>/dev/null |
            grep -qx "CELLGUARD_STATE=$CELLGUARD_STATE"; then
            kill "$p" 2>/dev/null
        fi
    done
}

reset_env() {
    mkdir -p "$CELLGUARD_STATE" "$CELLGUARD_SYSFS"
    # A lock left by the previous test must not leak into the next one.
    rm -rf "$CELLGUARD_STATE/.lock"
    # No daemon is expected between sections: a lock left by a dying instance
    # would silently prevent the next start from creating one.
    rm -rf "$CELLGUARD_STATE/.daemon.lock"
    python3 "$HERE/seed.py" "$FAKE_IPT_STATE" >/dev/null
    kill_stray_daemons
    rm -f "$CELLGUARD_STATE/stop" "$CELLGUARD_STATE/daemon.pid" \
        "$CELLGUARD_STATE/daemon.heartbeat"
    rm -rf "$CELLGUARD_STATE"/*.conf "$CELLGUARD_STATE"/rules.pending "$CELLGUARD_STATE"/applied.sig "$CELLGUARD_STATE"/refresh
    printf 'CELLGUARD 1\nenabled=1\nmode=reject\nblocked=10123\nblocked=10145\n' > "$CELLGUARD_STATE/rules.conf"
    printf 'rmnet_data0\n' > "$CELLGUARD_STATE/interfaces.conf"
}


make_module_zip() { # make_module_zip -> $WORK/mod.zip, scripts made host-runnable
    rm -rf "$WORK/modsrc" "$WORK/mod.zip"
    mkdir -p "$WORK/modsrc"
    # Copy the engine under test, not the working tree: CELLGUARD_SRC may point
    # to another release (audit reproduction).
    cp -r "$(dirname "$SRC")/." "$WORK/modsrc/"
    sed -i '1s|.*|#!/usr/bin/env sh|' "$WORK/modsrc/bin/cellguardctl" "$WORK/modsrc/bin/cellguardd" \
        "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/modsrc/bin/cellguard-proof.sh"
    chmod 755 "$WORK/modsrc"/bin/*
    ( cd "$WORK/modsrc" && python3 -m zipfile -c "$WORK/mod.zip" . >/dev/null )
}

# Simulate another process holding the engine lock. The lock is a file naming
# its owner (pid + start time), so the fixture names a live instance.
# A barrier, not a delay: wait until an event file exists. The bound is only a
# guard so a broken test fails instead of hanging — the event itself is the
# synchronisation.
wait_for_file() { # wait_for_file <path> <seconds>
    i=0
    lim=$(( $2 * 20 ))
    while [ ! -e "$1" ]; do
        i=$((i + 1))
        [ "$i" -ge "$lim" ] && return 1
        sleep 0.05
    done
    return 0
}

# Wait until the engine reports no daemon: the event is the engine's own answer,
# the bound is only a guard. A stopped process is a zombie until it is reaped, so
# "the PID is gone" is not a usable event here.
wait_daemon_gone() { # wait_daemon_gone <seconds>
    i=0
    lim=$(( $1 * 10 ))
    while [ "$i" -lt "$lim" ]; do
        [ "$(status_field daemon)" = "0" ] && return 0
        i=$((i + 1))
        sleep 0.1
    done
    return 1
}

# The same barrier, on the engine's own log: the event is the line, the bound is
# only a guard.
wait_for_log() { # wait_for_log <pattern> <seconds>
    i=0
    lim=$(( $2 * 20 ))
    while [ "$i" -lt "$lim" ]; do
        grep -q "$1" "$CELLGUARD_STATE/engine.log" 2>/dev/null && return 0
        i=$((i + 1))
        sleep 0.05
    done
    return 1
}

# The rendezvous the concurrency tests install: the engine runs it at each
# instrumented point, so a test can prove the order of two events instead of
# timing them. It announces every point in HOOK_POINTS/seen and parks at
# HOOK_PARK_AT until HOOK_POINTS/go appears.
make_hook() { # make_hook <dir>
    mkdir -p "$1"
    cat > "$1/hook" <<'HOOK'
#!/usr/bin/env sh
[ -n "${HOOK_POINTS:-}" ] || exit 0
printf '%s\n' "${1:-}" >> "$HOOK_POINTS/seen"
[ "${1:-}" = "${HOOK_PARK_AT:-}" ] || exit 0
: > "$HOOK_POINTS/parked"
i=0
while [ ! -e "$HOOK_POINTS/go" ]; do
    i=$((i + 1))
    [ "$i" -gt 1200 ] && exit 0
    sleep 0.05
done
exit 0
HOOK
    chmod 755 "$1/hook"
}

hold_lock() { # hold_lock <pid>
    printf '%s\n%s\n' "$1" "$(sed 's/^.*) //' "/proc/$1/stat" 2>/dev/null | cut -d' ' -f20)" \
        > "$CELLGUARD_STATE/.lock"
}

drop_lock() {
    rm -f "$CELLGUARD_STATE/.lock" 2>/dev/null
    rm -rf "$CELLGUARD_STATE/.lock" 2>/dev/null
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
check "error reported" "bad_uid" "$(echo "$OUT" | grep '^ERROR=' | cut -d= -f2)"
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
rm -rf "${CELLGUARD_SYSFS:?}"/*
: > "$CELLGUARD_STATE/interfaces.conf"
"$CTL" panic >/dev/null
printf 'CELLGUARD 1\nenabled=1\nmode=reject\nblocked=10123\nblocked=10145\n' > "$CELLGUARD_STATE/rules.conf"
OUT=$("$CTL" apply force)
check "apply still succeeds" "ok" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "no rules without cellular interface" "0" "$(count_jumps)"
check "warning reported" "no_cell_interface" "$(echo "$OUT" | grep '^warnings=' | cut -d= -f2)"
check "traffic unaffected" "ACCEPT" "$(sim 10123 wlan0)"

section "T9 - interface list authority: app list, empty list, sysfs fallback"
reset_env
mkdir -p "$CELLGUARD_SYSFS/rmnet_data0" "$CELLGUARD_SYSFS/wlan0" "$CELLGUARD_SYSFS/eth0"
# (a) an explicitly empty list means "no cellular interface": sysfs must NOT be
# used to invent one.
: > "$CELLGUARD_STATE/interfaces.conf"
"$CTL" apply force >/dev/null
check "empty list applies no rule" "0" "$(rules_of 4)"
check "empty list is reported" "no_cell_interface" "$(status_field warnings)"
check "empty list keeps traffic free" "ACCEPT" "$(sim 10123 rmnet_data0)"
# (b) without interfaces.conf the module discovers interfaces itself (first boot).
rm -f "$CELLGUARD_STATE/interfaces.conf"
"$CTL" apply force >/dev/null
check "sysfs fallback finds rmnet_data0" "2" "$(rules_of 4)"
check "sysfs fallback ignores wlan0/eth0" "0" "$("$IPT" -S CELLGUARD4_A | grep -cE 'wlan0|eth0')"
check "sysfs fallback blocks on rmnet_data0" "REJECT" "$(sim 10123 rmnet_data0)"
# (c) the app list wins over sysfs as soon as it exists.
printf 'rmnet_data1\n' > "$CELLGUARD_STATE/interfaces.conf"
"$CTL" apply force >/dev/null
ACT9=$("$IPT" -S OUTPUT | grep -o 'CELLGUARD4_[AB]' | head -1)
check "app list replaces the sysfs list" "2" "$("$IPT" -S "$ACT9" | grep -c 'rmnet_data1')"
check "app list drops the sysfs interface" "0" "$("$IPT" -S "$ACT9" | grep -c 'rmnet_data0')"
# (d) a partially unreadable list is unknown: nothing is applied.
printf 'rmnet_data0\nbad iface!\n' > "$CELLGUARD_STATE/interfaces.conf"
OUT=$("$CTL" apply force)
check "invalid interface line refuses the apply" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "invalid interface reason" "interfaces_invalid" "$(echo "$OUT" | grep '^ERROR=' | cut -d= -f2)"
# (e) a list that exists but cannot be read is unknown, not empty.
printf 'rmnet_data0\n' > "$CELLGUARD_STATE/interfaces.conf"
chmod 000 "$CELLGUARD_STATE/interfaces.conf"
OUT=$("$CTL" apply force)
check "unreadable list refuses the apply" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "unreadable list is not an empty list" "2" "$(rules_of 4)"
chmod 600 "$CELLGUARD_STATE/interfaces.conf"
rm -rf "${CELLGUARD_SYSFS:?}"/*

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
# A stop request names an instance; the command writes one and waits for it.
"$CTL" daemon stop >/dev/null 2>&1 || kill "$DPID" 2>/dev/null
wait_daemon_gone 15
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
check "reason is the precise config error" "bad_uid" "$(echo "$OUT" | grep '^ERROR=' | cut -d= -f2)"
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
rm -rf "${CELLGUARD_SYSFS:?}"/*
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
check "nothing was swapped" "not_needed" "$(echo "$OUT" | grep '^ROLLBACK=' | cut -d= -f2)"
check "the installed engine was never touched" "yes" "$([ -x "$CELLGUARD_MODDIR/bin/cellguardctl" ] && echo yes || echo no)"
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
# A stop request names an instance; the command writes one and waits for it.
"$CTL" daemon stop >/dev/null 2>&1 || kill "$DPID" 2>/dev/null
wait_daemon_gone 15
check "daemon stopped" "0" "$([ -f "$CELLGUARD_STATE/daemon.pid" ] && echo 1 || echo 0)"
rm -f "$CELLGUARD_STATE/stop"

# ---------------------------------------------------------------------------
# 1.0.6 audit: failure scenarios that the 1.0.5 engine got wrong.
# ---------------------------------------------------------------------------

section "T35 - the previous chain is never emptied before the new one is proven"
reset_env
"$CTL" apply force >/dev/null
# Make the previous chain the A chain, so the next apply targets B.
"$CTL" apply force >/dev/null
ACT=$(rules_of 4)
check "two rules before the failure" "2" "$ACT"
# Break only the canonical snapshot: the jump switch still works, so the engine
# reaches the point where 1.0.5 flushed the old chain before proving the new one.
OUT=$(FAKE_FAIL=S:TABLE "$CTL" sync "$WORK/cand3.conf")
check "sync reports error" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "previous blocking still effective" "REJECT" "$(sim 10123 rmnet_data0)"
check "previous rules still installed" "2" "$(rules_of 4)"
check "candidate uid not blocked" "ACCEPT" "$(sim 10155 rmnet_data0)"

section "T36 - an unreadable OUTPUT aborts the change without touching a chain"
reset_env
"$CTL" apply force >/dev/null
OUT=$(FAKE_FAIL=S:OUTPUT "$CTL" sync "$WORK/cand3.conf")
check "sync reports error" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "protection untouched" "REJECT" "$(sim 10123 rmnet_data0)"
check "previous rules still installed" "2" "$(rules_of 4)"

section "T37 - panic cleans IPv4 even when IPv6 is unavailable"
reset_env
"$CTL" apply force >/dev/null
check "rules installed before the panic" "2" "$(rules_of 4)"
OUT=$(CELLGUARD_IPT6=/nonexistent/ip6tables "$CTL" panic)
check "panic reports an error" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "panic cleaned ipv4" "0" "$(rules_of 4)"
check "ipv4 traffic restored" "ACCEPT" "$(sim 10123 rmnet_data0)"
check "panic reports which family is clean" "1" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "panic reports the unclean family" "0" "$(echo "$OUT" | grep '^CLEAN_V6=' | cut -d= -f2)"
check "configuration disabled" "0" "$(status_field enabled)"
check "blocked list preserved" "2" "$(grep -c '^blocked=' "$CELLGUARD_STATE/rules.conf")"

section "T38 - configuration grammar is strict and identical everywhere"
reset_env
"$CTL" apply force >/dev/null
run_conf() { # run_conf <body> -> "RESULT|ERROR"
    printf '%b' "$1" > "$WORK/g.conf"
    out=$("$CTL" sync "$WORK/g.conf")
    printf '%s|%s' "$(echo "$out" | grep '^RESULT=' | cut -d= -f2)" "$(echo "$out" | grep '^ERROR=' | cut -d= -f2)"
}
check "header with a suffix is rejected" "error|bad_header" "$(run_conf 'CELLGUARD 1x\nenabled=1\nmode=reject\n')"
check "header 10 is rejected" "error|bad_header" "$(run_conf 'CELLGUARD 10\nenabled=1\nmode=reject\n')"
check "a second header is rejected" "error|unknown_line" "$(run_conf 'CELLGUARD 1\nenabled=1\nmode=reject\nCELLGUARD 1\n')"
check "duplicate enabled is rejected" "error|duplicate_enabled" "$(run_conf 'CELLGUARD 1\nenabled=1\nenabled=0\nmode=reject\n')"
check "duplicate uid is rejected" "error|duplicate_uid" "$(run_conf 'CELLGUARD 1\nenabled=1\nmode=reject\nblocked=10123\nblocked=10123\n')"
check "unknown field is rejected" "error|unknown_line" "$(run_conf 'CELLGUARD 1\nenabled=1\nmode=reject\nblocked=10123\nfoo=1\n')"
check "missing mode is rejected" "error|missing_mode" "$(run_conf 'CELLGUARD 1\nenabled=1\nblocked=10123\n')"
check "an empty file is rejected" "error|config_empty" "$(run_conf '')"
check "no invalid candidate replaced the config" "2" "$(grep -c '^blocked=' "$CELLGUARD_STATE/rules.conf")"
check "a valid file is accepted" "ok|" "$(run_conf 'CELLGUARD 1\nenabled=1\nmode=reject\nblocked=10123\n')"
check "the accepted candidate is committed" "1" "$(grep -c '^blocked=' "$CELLGUARD_STATE/rules.conf")"

section "T39 - status is safe under concurrency and reports unreadable families"
reset_env
"$CTL" apply force >/dev/null
i=0
bad=0
while [ "$i" -lt 8 ]; do
    "$CTL" status > "$WORK/st.$i" 2>/dev/null &
    i=$((i + 1))
done
wait
i=0
while [ "$i" -lt 8 ]; do
    ends=$(grep -c '^END=ok$' "$WORK/st.$i")
    protos=$(grep -c '^proto=2$' "$WORK/st.$i")
    rules=$(grep '^rules_v4=' "$WORK/st.$i" | cut -d= -f2)
    [ "$ends" = "1" ] && [ "$protos" = "1" ] && [ "$rules" = "2" ] || bad=$((bad + 1))
    i=$((i + 1))
done
check "8 concurrent status replies are each complete and correct" "0" "$bad"
set -- "$CELLGUARD_STATE"/.status*
if [ -e "$1" ]; then snapshots=$#; else snapshots=0; fi
check "no snapshot file left behind" "0" "$snapshots"
OUT=$(FAKE_FAIL=S:TABLE "$CTL" status)
check "an unreadable family is not counted as empty" "?" "$(echo "$OUT" | grep '^rules_v4=' | cut -d= -f2)"
check "an unreadable family is flagged" "0" "$(echo "$OUT" | grep '^rules_dump_4=' | cut -d= -f2)"

section "T40 - a stale lock never blocks the engine forever"
reset_env
mkdir -p "$CELLGUARD_STATE/.lock"
echo 999999 > "$CELLGUARD_STATE/.lock/pid"
OUT=$("$CTL" apply force)
check "a lock owned by a dead pid is broken" "ok" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
rm -rf "$CELLGUARD_STATE/.lock"
mkdir -p "$CELLGUARD_STATE/.lock"
touch -d '90 seconds ago' "$CELLGUARD_STATE/.lock" 2>/dev/null || touch -t 200001010000 "$CELLGUARD_STATE/.lock"
OUT=$("$CTL" apply force)
check "an orphan lock is broken after its age limit" "ok" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"

section "T41 - selftest proves each family independently"
reset_env
OUT=$(CELLGUARD_IPT6=/nonexistent/ip6tables "$CTL" selftest)
check "selftest still proves ipv4" "1" "$(echo "$OUT" | grep '^owner_match_v4=' | cut -d= -f2)"
check "selftest reports the missing family" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "selftest names the missing family" "1" "$(echo "$OUT" | grep -c 'v6-no-backend')"

section "T42 - disable and re-enable keep the blocked list and the mode"
reset_env
"$CTL" apply force >/dev/null
printf 'CELLGUARD 1\nenabled=1\nmode=drop\nblocked=10123\nblocked=10145\n' > "$CELLGUARD_STATE/rules.conf"
"$CTL" apply force >/dev/null
check "drop mode applied" "DROP" "$(sim 10123 rmnet_data0)"
"$CTL" disable >/dev/null
check "disable removes the rules" "0" "$(rules_of 4)"
check "disable keeps the list" "2" "$(grep -c '^blocked=' "$CELLGUARD_STATE/rules.conf")"
check "disable keeps the mode" "drop" "$(grep '^mode=' "$CELLGUARD_STATE/rules.conf" | cut -d= -f2)"
"$CTL" enable >/dev/null
check "enable restores the rules" "2" "$(rules_of 4)"
check "enable keeps drop mode" "DROP" "$(sim 10123 rmnet_data0)"
check "enable keeps the list" "2" "$(grep -c '^blocked=' "$CELLGUARD_STATE/rules.conf")"

# ---------------------------------------------------------------------------
section "T43 - an unrecoverable previous state is reported, never hidden"
reset_env
"$CTL" apply force >/dev/null
# Double fault: a third party empties the live chain AND chain creation is
# broken. The engine cannot rebuild anything: it must say so instead of
# reporting a rollback it did not perform.
ACT43=$("$IPT" -S OUTPUT | grep -o 'CELLGUARD4_[AB]' | head -1)
"$IPT" -F "$ACT43" >/dev/null
check "live chain emptied by a third party" "0" "$("$IPT" -S "$ACT43" | grep -c 'uid-owner')"
printf 'CELLGUARD 1\nenabled=1\nmode=reject\nblocked=10123\nblocked=10145\nblocked=10155\n' > "$WORK/cand43.conf"
OUT=$(FAKE_FAIL=N:CELLGUARD4_A,N:CELLGUARD4_B "$CTL" sync "$WORK/cand43.conf")
check "sync reports error" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "rollback is not claimed" "failed" "$(echo "$OUT" | grep '^ROLLBACK=' | cut -d= -f2)"
check "candidate uid never blocked" "ACCEPT" "$(sim 10155 rmnet_data0)"
check "config keeps the previous list" "2" "$(grep -c '^blocked=' "$CELLGUARD_STATE/rules.conf")"

# ---------------------------------------------------------------------------
section "T44 - a rejected candidate is rolled back and recovers on the next pass"
reset_env
"$CTL" apply force >/dev/null
# The alternative chain cannot be built: the candidate is rejected, the previous
# configuration stays live and proven, and a later pass re-applies it.
printf 'CELLGUARD 1\nenabled=1\nmode=reject\nblocked=10123\nblocked=10145\nblocked=10155\n' > "$WORK/cand44.conf"
OUT=$(FAKE_FAIL=A:CELLGUARD4_B,A:CELLGUARD6_B "$CTL" sync "$WORK/cand44.conf")
check "sync reports error" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "previous state proven after the rejection" "ok" "$(echo "$OUT" | grep '^ROLLBACK=' | cut -d= -f2)"
check "config keeps the previous list" "2" "$(grep -c '^blocked=' "$CELLGUARD_STATE/rules.conf")"
check "previous blocking still effective" "REJECT" "$(sim 10123 rmnet_data0)"
check "candidate uid never blocked" "ACCEPT" "$(sim 10155 rmnet_data0)"
# Fault cleared: one pass of the engine restores the validated configuration.
"$CTL" apply force >/dev/null
check "validated rules restored" "2" "$(rules_of 4)"
check "previous blocking effective again" "REJECT" "$(sim 10123 rmnet_data0)"
check "candidate uid still allowed" "ACCEPT" "$(sim 10155 rmnet_data0)"

# ---------------------------------------------------------------------------
count_lines() { # count_lines <pattern> <file>
    n=$(grep -c "$1" "$2" 2>/dev/null)
    [ -n "$n" ] || n=0
    echo "$n"
}

is_live() { # a zombie holds its PID but runs nothing
    st=$(sed 's/^[^)]*) //' "/proc/$1/stat" 2>/dev/null | cut -d' ' -f1)
    case "$st" in ''|Z|X|x) return 1 ;; esac
    return 0
}

daemon_lock_owner() { sed -n '1p' "$CELLGUARD_STATE/.daemon.lock" 2>/dev/null; }

count_daemons() { # daemons started by this harness, whatever else runs on the host
    n=0
    for d in /proc/[0-9]*; do
        [ -r "$d/cmdline" ] || continue
        case "$(tr '\000' ' ' < "$d/cmdline" 2>/dev/null)" in
            *cellguardd*) : ;;
            *) continue ;;
        esac
        if tr '\000' '\n' < "$d/environ" 2>/dev/null |
            grep -qx "CELLGUARD_STATE=$CELLGUARD_STATE"; then
            n=$((n + 1))
        fi
    done
    printf '%s\n' "$n"
}

section "T45 - a snapshot is stable only when it was read under the lock"
reset_env
"$CTL" apply force >/dev/null
OUT=$("$CTL" status)
check "status taken under the lock is stable" "stable" "$(echo "$OUT" | grep '^snapshot=' | cut -d= -f2)"
check "status listing is complete" "ok" "$(echo "$OUT" | grep '^END=' | cut -d= -f2)"
# A competing holder: the lock is owned by another live process.
sleep 30 &
HOLDER=$!
hold_lock "$HOLDER"
OUT=$("$CTL" status)
check "status that could not take the lock is racy" "racy" "$(echo "$OUT" | grep '^snapshot=' | cut -d= -f2)"
kill "$HOLDER" 2>/dev/null
wait "$HOLDER" 2>/dev/null
drop_lock
# The listing read by an operation happens while that operation holds the lock:
# the fake iptables records the lock state at every full-table listing.
PROBE=$WORK/probe45
rm -f "$PROBE"
OUT=$(FAKE_PROBE_LOCK=$PROBE "$CTL" apply force)
check "apply produced a stable snapshot" "stable" "$(echo "$OUT" | grep '^snapshot=' | cut -d= -f2)"
check "apply listed the table under the lock" "0" "$(count_lines 'lock=0' "$PROBE")"
check "apply listing was actually taken" "yes" "$([ "$(count_lines 'lock=1' "$PROBE")" -gt 0 ] && echo yes || echo no)"

section "T46 - sync, panic and dump never read the table outside the lock"
reset_env
"$CTL" apply force >/dev/null
printf 'CELLGUARD 1\nenabled=1\nmode=reject\nblocked=10123\n' > "$WORK/cand46.conf"
PROBE=$WORK/probe46
rm -f "$PROBE"
OUT=$(FAKE_PROBE_LOCK=$PROBE "$CTL" sync "$WORK/cand46.conf")
check "sync snapshot stable" "stable" "$(echo "$OUT" | grep '^snapshot=' | cut -d= -f2)"
check "sync listing complete" "ok" "$(echo "$OUT" | grep '^END=' | cut -d= -f2)"
check "sync listed the table under the lock" "0" "$(count_lines 'lock=0' "$PROBE")"
PROBE=$WORK/probe46b
rm -f "$PROBE"
OUT=$(FAKE_PROBE_LOCK=$PROBE "$CTL" panic)
check "panic snapshot stable" "stable" "$(echo "$OUT" | grep '^snapshot=' | cut -d= -f2)"
check "panic listed the table under the lock" "0" "$(count_lines 'lock=0' "$PROBE")"
PROBE=$WORK/probe46c
rm -f "$PROBE"
OUT=$(FAKE_PROBE_LOCK=$PROBE "$CTL" dump)
check "dump snapshot stable" "stable" "$(echo "$OUT" | grep '^snapshot=' | cut -d= -f2)"
check "dump listed the table under the lock" "0" "$(count_lines 'lock=0' "$PROBE")"

section "T47 - an unreadable family makes the reply partial, never complete"
reset_env
"$CTL" apply force >/dev/null
OUT=$(FAKE_FAIL=S:TABLE "$CTL" status)
check "reply is partial" "partial" "$(echo "$OUT" | grep '^END=' | cut -d= -f2)"
check "v4 listing is not claimed" "0" "$(echo "$OUT" | grep '^rules_dump_4=' | cut -d= -f2)"
check "v4 rule count is unknown" "?" "$(echo "$OUT" | grep '^rules_v4=' | cut -d= -f2)"
check "the read itself was locked" "stable" "$(echo "$OUT" | grep '^snapshot=' | cut -d= -f2)"

section "T48 - every listing carries its own record marker"
reset_env
"$CTL" apply force >/dev/null
OUT=$("$CTL" status)
check "one marker per family" "2" "$(echo "$OUT" | grep -c '^E|')"
n4=$(echo "$OUT" | grep -c '^[RCJFU]|4|')
m4=$(echo "$OUT" | grep '^E|4|' | cut -d'|' -f3)
check "v4 marker matches its records" "$n4" "$m4"
n6=$(echo "$OUT" | grep -c '^[RCJFU]|6|')
m6=$(echo "$OUT" | grep '^E|6|' | cut -d'|' -f3)
check "v6 marker matches its records" "$n6" "$m6"
check "records were actually listed" "yes" "$([ "$n4" -gt 0 ] && echo yes || echo no)"

section "T49 - one daemon, a real heartbeat, a stop that waits"
reset_env
"$CTL" apply force >/dev/null
"$CTL" daemon stop >/dev/null 2>&1
rm -rf "$CELLGUARD_STATE/.daemon.lock" "$CELLGUARD_STATE/daemon.pid" "$CELLGUARD_STATE/daemon.heartbeat"
( "$CTL" daemon start >/dev/null 2>&1 & "$CTL" daemon start >/dev/null 2>&1 & wait )
check "one daemon after two concurrent starts" "1" "$(count_daemons)"
check "daemon reported running" "1" "$(status_field daemon)"
"$CTL" daemon start >/dev/null 2>&1
check "a third start adds no instance" "1" "$(count_daemons)"
rm -f "$CELLGUARD_STATE/daemon.heartbeat"
check "missing heartbeat is not a running daemon" "0" "$(status_field daemon)"
printf 'abc\n' > "$CELLGUARD_STATE/daemon.heartbeat"
check "malformed heartbeat is not a running daemon" "0" "$(status_field daemon)"
printf '%s\n' "$(( $(date +%s) + 600 ))" > "$CELLGUARD_STATE/daemon.heartbeat"
check "future heartbeat is not a running daemon" "0" "$(status_field daemon)"
printf '%s\n' "$(( $(date +%s) - 600 ))" > "$CELLGUARD_STATE/daemon.heartbeat"
check "stale heartbeat is not a running daemon" "0" "$(status_field daemon)"
date +%s > "$CELLGUARD_STATE/daemon.heartbeat"
check "fresh heartbeat is a running daemon" "1" "$(status_field daemon)"
PID=$(cat "$CELLGUARD_STATE/daemon.pid" 2>/dev/null)
OUT=$("$CTL" daemon stop)
check "stop reports success" "ok" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the process is gone when stop returns" "0" "$(is_live "$PID" && echo 1 || echo 0)"
check "no daemon left" "0" "$(count_daemons)"
# A PID file pointing at a foreign process is neither trusted nor signalled.
sleep 60 &
FOREIGN=$!
echo "$FOREIGN" > "$CELLGUARD_STATE/daemon.pid"
check "a foreign pid is not a daemon" "0" "$(status_field daemon)"
"$CTL" daemon stop >/dev/null 2>&1
check "the foreign process survived stop" "1" "$(kill -0 "$FOREIGN" 2>/dev/null && echo 1 || echo 0)"
kill "$FOREIGN" 2>/dev/null
wait "$FOREIGN" 2>/dev/null
rm -f "$CELLGUARD_STATE/daemon.pid"
"$CTL" daemon start >/dev/null 2>&1
OLD=$(cat "$CELLGUARD_STATE/daemon.pid" 2>/dev/null)
OUT=$("$CTL" daemon restart)
NEW=$(cat "$CELLGUARD_STATE/daemon.pid" 2>/dev/null)
check "restart reports success" "ok" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "restart replaced the process" "yes" "$([ -n "$OLD" ] && [ "$OLD" != "$NEW" ] && echo yes || echo no)"
check "the old process is gone" "0" "$(is_live "$OLD" && echo 1 || echo 0)"
check "one daemon after restart" "1" "$(count_daemons)"
"$CTL" daemon stop >/dev/null 2>&1

section "T50 - panic removes indirect jumps and keeps foreign chains"
reset_env
"$CTL" apply force >/dev/null
ACT=$("$IPT" -S OUTPUT | grep -o 'CELLGUARD4_[AB]' | head -1)
"$IPT" -A FORWARD -j "$ACT" >/dev/null
check "indirect jump installed" "1" "$("$IPT" -S FORWARD | grep -c 'CELLGUARD4_')"
OUT=$("$CTL" panic)
check "panic verified" "ok" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "no CELLGUARD reference anywhere" "0" "$("$IPT" -S | grep -c 'CELLGUARD')"
check "the foreign chain is kept" "1" "$("$IPT" -S FORWARD | grep -c -- '-j fw_FORWARD')"
check "panic snapshot stable" "stable" "$(echo "$OUT" | grep '^snapshot=' | cut -d= -f2)"
# Panic left the configuration disabled: re-enable it before the failing attempt.
printf 'CELLGUARD 1\nenabled=1\nmode=reject\nblocked=10123\n' > "$CELLGUARD_STATE/rules.conf"
"$CTL" apply force >/dev/null
check "rules reinstalled before the failing panic" "1" "$(count_jumps)"
printf 'probe\n' > "$CELLGUARD_STATE/keepme"
OUT=$(FAKE_FAIL="D:OUTPUT" "$CTL" panic)
check "panic with a failing delete is an error" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the state directory is preserved on failure" "yes" "$([ -f "$CELLGUARD_STATE/keepme" ] && echo yes || echo no)"
rm -f "$CELLGUARD_STATE/keepme"
"$CTL" panic >/dev/null 2>&1

section "T51 - last_apply is a real timestamp or nothing"
reset_env
rm -f "$CELLGUARD_STATE/last_apply"
"$CTL" apply force >/dev/null
LA=$(status_field last_apply)
check "timestamp is a positive integer" "yes" "$(printf '%s' "$LA" | grep -qE '^[0-9]+$' && [ "$LA" -gt 0 ] && echo yes || echo no)"
printf 'abc\n' > "$CELLGUARD_STATE/last_apply"
check "a malformed file is reported raw" "abc" "$(status_field last_apply)"

# ---------------------------------------------------------------------------

make_failing_engine() { # make_failing_engine <shell-condition-on-$1/$2> <body>
    # A module whose cellguardctl refuses one specific step, to prove that the
    # installer validates each step instead of trusting "version".
    rm -rf "$WORK/modsrc"
    mkdir -p "$WORK/modsrc"
    cp -r "$(dirname "$SRC")/." "$WORK/modsrc/"
    cp "$WORK/modsrc/bin/cellguardctl" "$WORK/realctl"
    sed -i '1s|.*|#!/usr/bin/env sh|' "$WORK/realctl"
    chmod 755 "$WORK/realctl"
    {
        printf '#!/usr/bin/env sh\n'
        printf 'if %s; then\n' "$1"
        printf '%s\n' "$2"
        printf 'fi\n'
        printf 'exec %s "$@"\n' "$WORK/realctl"
    } > "$WORK/modsrc/bin/cellguardctl"
    sed -i '1s|.*|#!/usr/bin/env sh|' "$WORK/modsrc/bin/cellguardd" \
        "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/modsrc/bin/cellguard-proof.sh"
    chmod 755 "$WORK/modsrc"/bin/*
}

rezip() { # rezip -> rebuilds $WORK/mod.zip from the current modsrc, prints its sha
    rm -f "$WORK/mod.zip"
    ( cd "$WORK/modsrc" && python3 -m zipfile -c "$WORK/mod.zip" . >/dev/null )
    sha256sum "$WORK/mod.zip" | cut -d' ' -f1
}

section "T52 - an update whose engine cannot run is rolled back"
reset_env
"$CTL" apply force >/dev/null
make_module_zip
old_sha=$(sha256sum "$CELLGUARD_MODDIR/bin/cellguardctl" | cut -d' ' -f1)
# The archive is valid (its checksum matches) but the new engine cannot answer.
printf '#!/bin/sh\nexit 1\n' > "$WORK/modsrc/bin/cellguardctl"
rm -f "$WORK/mod.zip"
( cd "$WORK/modsrc" && python3 -m zipfile -c "$WORK/mod.zip" . >/dev/null )
sha=$(sha256sum "$WORK/mod.zip" | cut -d' ' -f1)
OUT=$(sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "$sha")
check "broken engine refused" "new_engine_unproven" "$(echo "$OUT" | grep '^ERROR=' | cut -d= -f2)"
check "the failing step is named" "version" "$(echo "$OUT" | grep '^FAILED_STEP=' | cut -d= -f2)"
check "rollback reported as proven" "ok" "$(echo "$OUT" | grep '^ROLLBACK=' | cut -d= -f2)"
check "previous engine restored" "$old_sha" "$(sha256sum "$CELLGUARD_MODDIR/bin/cellguardctl" | cut -d' ' -f1)"
check "rules still applied" "2" "$(rules_of 4)"
check "daemon restarted on the old engine" "yes" "$([ -f "$CELLGUARD_STATE/daemon.pid" ] && echo yes || echo no)"
check "no leftover .new" "0" "$([ -d "$CELLGUARD_MODDIR.new" ] && echo 1 || echo 0)"
check "no leftover .old" "0" "$([ -d "$CELLGUARD_MODDIR.old" ] && echo 1 || echo 0)"
"$CTL" daemon stop >/dev/null 2>&1

section "T53 - the installer refuses unexpected entries and links"
reset_env
"$CTL" apply force >/dev/null
make_module_zip
printf '#!/bin/sh\nrm -rf /\n' > "$WORK/modsrc/evil.sh"
sha=$(rezip)
OUT=$(sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "$sha")
check "unexpected entry refused" "unexpected_entry" "$(echo "$OUT" | grep '^ERROR=' | cut -d= -f2)"
check "module untouched" "0" "$([ -e "$CELLGUARD_MODDIR/evil.sh" ] && echo 1 || echo 0)"
check "rules still applied" "2" "$(rules_of 4)"
rm -f "$WORK/modsrc/evil.sh"
# A real symlink entry: python's zipfile stores a link as a regular file, so the
# archive is rewritten with the link mode bit that unzip honours.
python3 - "$WORK/modsrc" "$WORK/mod.zip" <<'PYZIP'
import os, sys, zipfile
root, out = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
    for base, _, files in os.walk(root):
        for name in files:
            path = os.path.join(base, name)
            z.write(path, os.path.relpath(path, root))
    info = zipfile.ZipInfo("bin/link")
    info.create_system = 3
    info.external_attr = (0o120777 << 16)
    z.writestr(info, "/system/bin/sh")
PYZIP
sha=$(sha256sum "$WORK/mod.zip" | cut -d' ' -f1)
OUT=$(sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "$sha")
check "symlink refused" "symlink_entry" "$(echo "$OUT" | grep '^ERROR=' | cut -d= -f2)"
check "no link installed" "0" "$([ -L "$CELLGUARD_MODDIR/bin/link" ] && echo 1 || echo 0)"
rm -f "$WORK/modsrc/bin/link"
"$CTL" daemon stop >/dev/null 2>&1

section "T54 - the install reports whether the configuration could be applied"
reset_env
make_module_zip
sha=$(sha256sum "$WORK/mod.zip" | cut -d' ' -f1)
OUT=$(sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "$sha")
check "install succeeded" "ok" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "apply reported ok" "ok" "$(echo "$OUT" | grep '^APPLY=' | cut -d= -f2)"
check "version reported" "yes" "$(echo "$OUT" | grep -q '^VERSION=1\.' && echo yes || echo no)"
# A configuration the engine rejects is a failed validation: the install is
# rolled back and says which step failed, instead of claiming "installed".
printf 'CELLGUARD 1\nenabled=1\nmode=none\nblocked=10123\n' > "$CELLGUARD_STATE/rules.conf"
OUT=$(sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "$sha")
check "install refused" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the invalid configuration is named" "config_invalid" "$(echo "$OUT" | grep '^ERROR=' | cut -d= -f2)"
check "nothing was swapped for an unreadable configuration" "not_needed" "$(echo "$OUT" | grep '^ROLLBACK=' | cut -d= -f2)"
check "engine still installed after the refusal" "yes" "$([ -x "$CELLGUARD_MODDIR/bin/cellguardctl" ] && echo yes || echo no)"
printf 'CELLGUARD 1\nenabled=1\nmode=reject\nblocked=10123\n' > "$CELLGUARD_STATE/rules.conf"
"$CTL" apply force >/dev/null 2>&1
"$CTL" daemon stop >/dev/null 2>&1

# ---------------------------------------------------------------------------
# 1.0.10 audit: the install is only "ok" when the engine has proven itself.
# ---------------------------------------------------------------------------

section "T55 - an engine whose daemon does not start is rolled back"
reset_env
"$CTL" apply force >/dev/null
make_module_zip
old_sha=$(sha256sum "$CELLGUARD_MODDIR/bin/cellguardctl" | cut -d' ' -f1)
make_failing_engine '[ "${1:-}" = "daemon" ]' 'echo "RESULT=error"; echo "ERROR=start_failed"; exit 1'
sha=$(rezip)
OUT=$(sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "$sha")
check "install refused" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the daemon step is named" "daemon_start" "$(echo "$OUT" | grep '^FAILED_STEP=' | cut -d= -f2)"
check "rollback proven" "ok" "$(echo "$OUT" | grep '^ROLLBACK=' | cut -d= -f2)"
check "previous engine restored" "$old_sha" "$(sha256sum "$CELLGUARD_MODDIR/bin/cellguardctl" | cut -d' ' -f1)"
check "old daemon running again" "yes" "$([ -f "$CELLGUARD_STATE/daemon.pid" ] && echo yes || echo no)"
check "rules still applied" "2" "$(rules_of 4)"
"$CTL" daemon stop >/dev/null 2>&1

section "T56 - an engine that cannot apply is rolled back"
reset_env
"$CTL" apply force >/dev/null
old_sha=$(sha256sum "$CELLGUARD_MODDIR/bin/cellguardctl" | cut -d' ' -f1)
make_failing_engine '[ "${1:-}" = "apply" ]' 'echo "RESULT=error"; echo "ERROR=no_iptables"; exit 1'
sha=$(rezip)
OUT=$(sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "$sha")
check "install refused" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the apply step is named" "apply" "$(echo "$OUT" | grep '^FAILED_STEP=' | cut -d= -f2)"
check "previous engine restored" "$old_sha" "$(sha256sum "$CELLGUARD_MODDIR/bin/cellguardctl" | cut -d' ' -f1)"
check "no RESULT=ok anywhere" "0" "$(echo "$OUT" | grep -c '^RESULT=ok$')"
"$CTL" daemon stop >/dev/null 2>&1

section "T57 - a truncated status is not a valid engine"
reset_env
"$CTL" apply force >/dev/null
make_failing_engine '[ "${1:-}" = "status" ]' 'echo "RESULT=ok"; echo "proto=2"; exit 0'
sha=$(rezip)
OUT=$(sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "$sha")
check "install refused" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
# The reply is read by the backend check first: a truncated status is refused
# there, before any backend is read from it.
check "the failing step is named" "backends" "$(echo "$OUT" | grep '^FAILED_STEP=' | cut -d= -f2)"
check "the truncated reply is named" "status_invalid" "$(echo "$OUT" | grep '^VERIFY_ERROR=' | cut -d= -f2)"
check "rollback proven" "ok" "$(echo "$OUT" | grep '^ROLLBACK=' | cut -d= -f2)"
"$CTL" daemon stop >/dev/null 2>&1

section "T58 - a racy status is not a valid engine"
reset_env
"$CTL" apply force >/dev/null
make_failing_engine '[ "${1:-}" = "status" ]' 'echo "RESULT=ok"; echo "END=ok"; echo "snapshot=racy"; echo "daemon=1"; exit 0'
sha=$(rezip)
OUT=$(sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "$sha")
check "install refused" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the failing step is named" "backends" "$(echo "$OUT" | grep '^FAILED_STEP=' | cut -d= -f2)"
"$CTL" daemon stop >/dev/null 2>&1

section "T59 - ipv4 applied but ipv6 missing is not a valid engine"
reset_env
"$CTL" apply force >/dev/null
make_failing_engine '[ "${1:-}" = "status" ]' '$WORK/realctl "$@" | sed "s/^rules_v6=.*/rules_v6=0/"; exit 0'
sha=$(rezip)
OUT=$(sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "$sha")
check "install refused" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the rules step is named" "rules" "$(echo "$OUT" | grep '^FAILED_STEP=' | cut -d= -f2)"
check "rollback proven" "ok" "$(echo "$OUT" | grep '^ROLLBACK=' | cut -d= -f2)"
"$CTL" daemon stop >/dev/null 2>&1

section "T60 - a failed rollback keeps the backup and the diagnostics"
reset_env
"$CTL" apply force >/dev/null
# The installed engine is damaged, and the update cannot prove itself either:
# the rollback cannot restore a working engine, so nothing may be deleted.
printf '#!/bin/sh\nexit 1\n' > "$CELLGUARD_MODDIR/bin/cellguardctl"
make_failing_engine '[ "${1:-}" = "status" ]' 'echo "RESULT=ok"; exit 0'
sha=$(rezip)
OUT=$(sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "$sha")
check "install refused" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "rollback reported as failed" "failed" "$(echo "$OUT" | grep '^ROLLBACK=' | cut -d= -f2)"
check "the failing rollback step is named" "restart_old_failed" "$(echo "$OUT" | grep '^ROLLBACK_STEP=' | cut -d= -f2)"
check "diagnostics point at a kept directory" "yes" "$([ -d "$(echo "$OUT" | grep '^DIAG_NEW=' | cut -d= -f2-)" ] && echo yes || echo no)"
check "the module is still installed" "yes" "$([ -d "$CELLGUARD_MODDIR" ] && echo yes || echo no)"
rm -rf "$CELLGUARD_MODDIR.new"
make_module_zip
sha=$(rezip)
OUT=$(sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "$sha")
check "a clean reinstall recovers" "ok" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
"$CTL" daemon stop >/dev/null 2>&1

# ---------------------------------------------------------------------------
# 1.0.10 audit: the emergency button and the uninstaller tell the truth.
# ---------------------------------------------------------------------------

section "T61 - the action button only claims success when both families are clean"
reset_env
"$CTL" apply force >/dev/null
check "rules installed before the panic" "2" "$(rules_of 4)"
OUT=$(CELLGUARD_MODDIR="$CELLGUARD_MODDIR" sh "$HERE/../magisk/action.sh" 2>&1)
check "action reports ok" "ok" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "ipv4 proven clean" "clean" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "ipv6 proven clean" "clean" "$(echo "$OUT" | grep '^CLEAN_V6=' | cut -d= -f2)"
check "the success message is printed" "1" "$(echo "$OUT" | grep -c 'both families verified clean')"
check "no CELLGUARD rule left" "0" "$("$IPT" -S | grep -c 'CELLGUARD')"
check "ipv4 traffic restored" "ACCEPT" "$(sim 10123 rmnet_data0)"

section "T62 - a partial panic is never announced as a success"
reset_env
"$CTL" apply force >/dev/null
"$IPT" -N CELLGUARD4_Z
"$IPT" -A CELLGUARD4_Z -j DROP
OUT=$(CELLGUARD_MODDIR="$CELLGUARD_MODDIR" sh "$HERE/../magisk/action.sh" 2>&1)
check "action reports an error" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the failure reason is printed" "1" "$(echo "$OUT" | grep -c 'NOT fully verified')"
check "no false success message" "0" "$(echo "$OUT" | grep -c 'both families verified clean')"
check "the residual chain is left for diagnosis" "1" "$("$IPT" -S | grep -c '^-N CELLGUARD4_Z')"
"$IPT" -F CELLGUARD4_Z; "$IPT" -X CELLGUARD4_Z

section "T63 - the uninstaller removes the state only when the kernel is proven clean"
reset_env
"$CTL" apply force >/dev/null
"$CTL" daemon start >/dev/null
OUT=$(CELLGUARD_MODDIR="$CELLGUARD_MODDIR" sh "$HERE/../magisk/uninstall.sh" 2>&1)
check "uninstall reports ok" "ok" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "ipv4 reported clean" "clean" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "ipv6 reported clean" "clean" "$(echo "$OUT" | grep '^CLEAN_V6=' | cut -d= -f2)"
check "no CELLGUARD rule left" "0" "$("$IPT" -S | grep -c 'CELLGUARD')"
check "state directory removed" "0" "$([ -d "$CELLGUARD_STATE" ] && echo 1 || echo 0)"
check "the daemon is stopped" "0" "$([ -f "$CELLGUARD_STATE/daemon.pid" ] && echo 1 || echo 0)"
reset_env

section "T64 - an unproven cleanup keeps the state and fails"
reset_env
"$CTL" apply force >/dev/null
"$IPT" -N CELLGUARD4_Z
"$IPT" -A CELLGUARD4_Z -j DROP
OUT=$(CELLGUARD_MODDIR="$CELLGUARD_MODDIR" sh "$HERE/../magisk/uninstall.sh" 2>&1)
check "uninstall reports an error" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "ipv4 reported dirty" "dirty" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "state directory kept" "yes" "$(echo "$OUT" | grep -q "^STATE_KEPT=$CELLGUARD_STATE$" && echo yes || echo no)"
check "configuration still on disk" "yes" "$([ -f "$CELLGUARD_STATE/rules.conf" ] && echo yes || echo no)"
"$IPT" -F CELLGUARD4_Z; "$IPT" -X CELLGUARD4_Z

section "T65 - an unreadable family is never reported as clean"
reset_env
"$CTL" apply force >/dev/null
# The ipv6 backend cannot be read: nothing about that family is proven, so the
# removal cannot be announced and the state is kept.
OUT=$(CELLGUARD_MODDIR="$CELLGUARD_MODDIR" CELLGUARD_IPT6=/nonexistent/ip6tables sh "$HERE/../magisk/uninstall.sh" 2>&1)
check "ipv6 is absent, never clean" "absent" "$(echo "$OUT" | grep '^CLEAN_V6=' | cut -d= -f2)"
check "ipv4 alone is not a cleanup" "clean" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "the uninstall refuses" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the state is kept" "yes" "$(echo "$OUT" | grep -q "^STATE_KEPT=$CELLGUARD_STATE$" && echo yes || echo no)"
check "no false success message" "0" "$(echo "$OUT" | grep -c 'removed. No CELLGUARD rule')"
reset_env

# ---------------------------------------------------------------------------
# 1.0.10 audit: a QA build can never be published as a production artifact.
# ---------------------------------------------------------------------------

section "T66 - only the official signing identity may be published"
REL_APK=""
for f in "$HERE"/../dist/cellguard-*.apk; do
    case "$f" in *-qa.apk) continue ;; esac
    REL_APK=$f
done
if [ -n "$REL_APK" ]; then
    OUT=$("$HERE/../tools/verify-apk.sh" "$REL_APK" 2>&1)
    check "the released APK carries the official identity" "official" "$(echo "$OUT" | grep '^IDENTITY=' | cut -d= -f2)"
    check "its fingerprint is the published one" "6e69a381b65d925b967b22b782579eaca0a569f7c9223923d7b7291690fd92be" "$(echo "$OUT" | grep '^CERT_SHA256=' | cut -d= -f2)"
else
    echo "  (skipped: no release APK in dist/)"
fi
QA_APK=$(ls "$HERE"/../dist-qa/*.apk 2>/dev/null | head -1)
if [ -n "$QA_APK" ]; then
    "$HERE/../tools/verify-apk.sh" "$QA_APK" >/dev/null 2>&1
    check "a QA build is refused by the production check" "3" "$?"
    check "the QA build is not in dist/" "0" "$(ls "$HERE"/../dist/*-qa*.apk 2>/dev/null | wc -l)"
else
    echo "  (skipped: no QA APK built)"
fi

# ---------------------------------------------------------------------------
# 1.0.10 audit: a dump describes one configuration generation, or nothing.
# ---------------------------------------------------------------------------

section "T67 - the status names the configuration it was read with"
reset_env
"$CTL" apply force >/dev/null
check "the exact uid set is announced" "10123,10145" "$(status_field blocked_set)"
check "the configuration fingerprint is announced" "yes" "$(status_field config_gen | grep -qE '^(sha256-[0-9a-f]{64}|crc-[0-9]+-[0-9]+)$' && echo yes || echo no)"
check "the fingerprint is a SHA-256 when the device provides one" "sha256" "$(status_field config_gen | cut -d- -f1)"

section "T68 - a dump carries the same generation as the status"
reset_env
"$CTL" apply force >/dev/null
ST_GEN=$(status_field config_gen)
DUMP=$("$CTL" dump 2>/dev/null)
check "the dump announces the same generation" "$ST_GEN" "$(echo "$DUMP" | grep '^config_gen=' | head -1 | cut -d= -f2)"
check "the dump is stable" "stable" "$(echo "$DUMP" | grep '^snapshot=' | cut -d= -f2)"
check "the dump ends with END=ok" "ok" "$(echo "$DUMP" | grep '^END=' | cut -d= -f2)"
# A different configuration has a different fingerprint: same count, other uid.
printf 'CELLGUARD 1\nenabled=1\nmode=reject\nblocked=10123\nblocked=10199\n' > "$CELLGUARD_STATE/rules.conf"
check "a same-sized other list is a different generation" "yes" "$([ "$(status_field config_gen)" != "$ST_GEN" ] && echo yes || echo no)"

section "T69 - a dump taken while the engine is busy is marked racy"
reset_env
"$CTL" apply force >/dev/null
sleep 30 &
HOLDER=$!
hold_lock "$HOLDER"
DUMP=$("$CTL" dump 2>/dev/null)
check "the dump says it is racy" "racy" "$(echo "$DUMP" | grep '^snapshot=' | cut -d= -f2)"
check "its configuration generation is unusable" "racy" "$(echo "$DUMP" | sed -n '/^--- config ---$/{n;p;}' | cut -d= -f2)"
drop_lock
kill "$HOLDER" 2>/dev/null

# ---------------------------------------------------------------------------
# 1.0.10 audit: the daemon lifecycle is serialised with every other command.
# ---------------------------------------------------------------------------

section "T70 - stop waits for the engine lock instead of killing a running apply"
reset_env
"$CTL" apply force >/dev/null
"$CTL" daemon start >/dev/null
check "daemon running before the stop" "yes" "$([ -f "$CELLGUARD_STATE/daemon.pid" ] && echo yes || echo no)"
sleep 30 &
HOLDER=$!
hold_lock "$HOLDER"
OUT=$("$CTL" daemon stop 2>/dev/null)
check "stop reports the lock as busy" "busy" "$(echo "$OUT" | grep '^ERROR=' | cut -d= -f2)"
check "the daemon was not killed" "yes" "$([ -f "$CELLGUARD_STATE/daemon.pid" ] && echo yes || echo no)"
drop_lock
kill "$HOLDER" 2>/dev/null
OUT=$("$CTL" daemon stop 2>/dev/null)
check "stop works once the lock is free" "ok" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the daemon is stopped" "0" "$([ -f "$CELLGUARD_STATE/daemon.pid" ] && echo 1 || echo 0)"

section "T71 - restart never tears the engine down while another command holds it"
reset_env
"$CTL" apply force >/dev/null
"$CTL" daemon start >/dev/null
sleep 30 &
HOLDER=$!
hold_lock "$HOLDER"
OUT=$("$CTL" daemon restart 2>/dev/null)
check "restart reports the lock as busy" "busy" "$(echo "$OUT" | grep '^ERROR=' | cut -d= -f2)"
check "the daemon is still the same process" "yes" "$([ -f "$CELLGUARD_STATE/daemon.pid" ] && echo yes || echo no)"
check "protection still applied" "REJECT" "$(sim 10123 rmnet_data0)"
drop_lock
kill "$HOLDER" 2>/dev/null
OUT=$("$CTL" daemon restart 2>/dev/null)
check "restart works once the lock is free" "ok" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "one daemon after the restart" "1" "$([ -f "$CELLGUARD_STATE/daemon.pid" ] && echo 1 || echo 0)"
check "no lock left behind" "0" "$([ -d "$CELLGUARD_STATE/.lock" ] && echo 1 || echo 0)"
"$CTL" daemon stop >/dev/null 2>&1

section "T72 - a nested command never releases the lock of its caller"
reset_env
"$CTL" apply force >/dev/null
# daemon start takes the lock, then calls nothing that takes it again; restart
# takes it and calls stop and start. If a nested release dropped the lock, a
# concurrent command would run in the middle of the restart.
"$CTL" daemon start >/dev/null
check "lock is free after start" "0" "$([ -d "$CELLGUARD_STATE/.lock" ] && echo 1 || echo 0)"
"$CTL" daemon restart >/dev/null 2>&1
check "lock is free after restart" "0" "$([ -d "$CELLGUARD_STATE/.lock" ] && echo 1 || echo 0)"
check "still exactly one daemon" "1" "$([ -f "$CELLGUARD_STATE/daemon.pid" ] && echo 1 || echo 0)"
"$CTL" daemon stop >/dev/null 2>&1

section "T73 - a stale daemon lock whose PID was reused does not block the engine"
reset_env
"$CTL" apply force >/dev/null
# The daemon lock survives a SIGKILL. Its PID may then belong to an unrelated
# process: honouring it would keep the engine from ever starting again.
sleep 30 &
OTHER=$!
mkdir -p "$CELLGUARD_STATE/.daemon.lock"
echo "$OTHER" > "$CELLGUARD_STATE/.daemon.lock/pid"
OUT=$("$CTL" daemon start 2>>"$WORK/t73.err"); T73RC=$?
check "the daemon starts despite the foreign lock" "ok" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
[ -s "$WORK/t73.err" ] && { echo "  [t73 stderr]"; sed 's/^/    /' "$WORK/t73.err"; }
echo "  [t73 rc=$T73RC out=$OUT]"
check "the daemon is running" "1" "$([ -f "$CELLGUARD_STATE/daemon.pid" ] && echo 1 || echo 0)"
check "the lock belongs to the daemon now" "yes" "$([ "$(sed -n '1p' "$CELLGUARD_STATE/.daemon.lock" 2>/dev/null)" != "$OTHER" ] && echo yes || echo no)"
check "the legacy directory lock is gone" "0" "$([ -d "$CELLGUARD_STATE/.daemon.lock" ] && echo 1 || echo 0)"
kill "$OTHER" 2>/dev/null
"$CTL" daemon stop >/dev/null 2>&1

section "T74 - a second daemon never starts over a live one"
reset_env
"$CTL" apply force >/dev/null
"$CTL" daemon start >/dev/null
FIRST=$(sed -n '1p' "$CELLGUARD_STATE/daemon.pid" 2>/dev/null)
CELLGUARD_INTERVAL=1 "$CELLGUARD_MODDIR/bin/cellguardd" >/dev/null 2>&1
check "the second instance exited immediately" "0" "$?"
check "the first daemon is untouched" "$FIRST" "$(sed -n '1p' "$CELLGUARD_STATE/daemon.pid" 2>/dev/null)"
# A zombie of a dying instance still shows in ps: the count is of live engines.
check "exactly one daemon" "1" "$(count_daemons)"
"$CTL" daemon stop >/dev/null 2>&1

# ---------------------------------------------------------------------------
# 1.0.11 audit: a fresh install, a real update, and every refusal that must not
# touch what is already running.
# ---------------------------------------------------------------------------

section "T75 - a fresh install leaves a proven, running engine"
reset_env
make_module_zip
sha=$(sha256sum "$WORK/mod.zip" | cut -d' ' -f1)
rm -rf "$CELLGUARD_MODDIR" "$CELLGUARD_MODDIR.new" "$CELLGUARD_MODDIR.old"
OUT=$(sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "$sha")
check "install succeeded" "ok" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the engine answered its version" "yes" "$(echo "$OUT" | grep -q '^VERSION=1\.' && echo yes || echo no)"
check "the engine reports the configuration it kept" "1" "$(echo "$OUT" | grep '^STATE_ENABLED=' | cut -d= -f2)"
check "the kept configuration names both UIDs" "2" "$(echo "$OUT" | grep '^STATE_BLOCKED=' | cut -d= -f2)"
check "the engine applied the configuration" "ok" "$(echo "$OUT" | grep '^APPLY=' | cut -d= -f2)"
check "the daemon runs the installed engine" "1" "$(count_daemons)"
check "the rules are in the kernel" "2" "$(rules_of 4)"
check "the proof script is installed" "yes" "$([ -x "$CELLGUARD_MODDIR/bin/cellguard-proof.sh" ] && echo yes || echo no)"
check "no leftover .new" "0" "$([ -e "$CELLGUARD_MODDIR.new" ] && echo 1 || echo 0)"
check "no leftover .old" "0" "$([ -e "$CELLGUARD_MODDIR.old" ] && echo 1 || echo 0)"
"$CTL" daemon stop >/dev/null 2>&1

section "T76 - an update replaces the engine and the new daemon runs it"
reset_env
"$CTL" apply force >/dev/null
make_module_zip
# The new engine is the real one, stamped so the reply proves which build ran.
CUR=$(sed -n 's/^VERSION="\(.*\)"$/\1/p' "$WORK/modsrc/bin/cellguardctl" | head -1)
NEW=$(printf '%s' "$CUR" | awk -F. '{ print $1 "." $2 "." ($3 + 1) }')
sed -i "s/^VERSION=.*$/VERSION=\"$NEW\"/" "$WORK/modsrc/bin/cellguardctl"
sha=$(rezip)
OUT=$(sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "$sha")
check "update succeeded" "ok" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the new version is installed" "$NEW" "$(echo "$OUT" | grep '^VERSION=' | cut -d= -f2)"
check "the installed engine is the new one" "$NEW" "$("$CTL" status | grep '^version=' | cut -d= -f2)"
check "the daemon is the new engine" "yes" "$([ -f "$CELLGUARD_STATE/daemon.pid" ] && echo yes || echo no)"
check "the rules survived the update" "2" "$(rules_of 4)"
check "the update kept the user configuration" "2" "$(echo "$OUT" | grep '^STATE_BLOCKED=' | cut -d= -f2)"
"$CTL" daemon stop >/dev/null 2>&1

section "T77 - a configuration naming an unvalidated UID is refused before the swap"
reset_env
"$CTL" apply force >/dev/null
make_module_zip
sha=$(sha256sum "$WORK/mod.zip" | cut -d' ' -f1)
old_sha=$(sha256sum "$CELLGUARD_MODDIR/bin/cellguardctl" | cut -d' ' -f1)
printf 'CELLGUARD 1\nenabled=1\nmode=reject\nblocked=abc\n' > "$CELLGUARD_STATE/rules.conf"
OUT=$(sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "$sha")
check "install refused" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the bad UID is named" "config_invalid" "$(echo "$OUT" | grep '^ERROR=' | cut -d= -f2)"
check "nothing was swapped" "not_needed" "$(echo "$OUT" | grep '^ROLLBACK=' | cut -d= -f2)"
check "the engine is untouched" "$old_sha" "$(sha256sum "$CELLGUARD_MODDIR/bin/cellguardctl" | cut -d' ' -f1)"
check "the bad configuration is kept for diagnosis" "abc" "$(sed -n 's/^blocked=//p' "$CELLGUARD_STATE/rules.conf")"
printf 'CELLGUARD 1\nenabled=1\nmode=reject\nblocked=10123\nblocked=10145\n' > "$CELLGUARD_STATE/rules.conf"
"$CTL" apply force >/dev/null 2>&1
"$CTL" daemon stop >/dev/null 2>&1

section "T78 - an archive whose digest does not match is refused"
reset_env
"$CTL" apply force >/dev/null
make_module_zip
old_sha=$(sha256sum "$CELLGUARD_MODDIR/bin/cellguardctl" | cut -d' ' -f1)
sha=$(sha256sum "$WORK/mod.zip" | cut -d' ' -f1)
# The archive changes after its digest was announced: what is installed would not
# be what was verified.
sed -i 's/^VERSION=.*$/VERSION="9.9.9"/' "$WORK/modsrc/bin/cellguardctl"
rezip >/dev/null
OUT=$(sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "$sha")
check "install refused" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the digest is named as the cause" "checksum_mismatch" "$(echo "$OUT" | grep '^ERROR=' | cut -d= -f2)"
check "the engine is untouched" "$old_sha" "$(sha256sum "$CELLGUARD_MODDIR/bin/cellguardctl" | cut -d' ' -f1)"
check "the rules are still applied" "2" "$(rules_of 4)"
check "nothing was extracted" "0" "$([ -e "$CELLGUARD_MODDIR.new" ] && echo 1 || echo 0)"
"$CTL" daemon stop >/dev/null 2>&1

section "T79 - the uninstaller refuses while the daemon cannot be stopped"
reset_env
"$CTL" apply force >/dev/null
"$CTL" daemon start >/dev/null
# The installed engine answers every command except "daemon stop": the uninstall
# cannot prove the daemon is gone, so it must keep everything for diagnosis.
cp "$CTL" "$WORK/realctl"
chmod 755 "$WORK/realctl"
{
    printf '#!/usr/bin/env sh\n'
    printf 'if [ "${1:-}" = "daemon" ] && [ "${2:-}" = "stop" ]; then\n'
    printf '    echo "RESULT=error"\n'
    printf '    echo "ERROR=busy"\n'
    printf '    exit 1\n'
    printf 'fi\n'
    printf 'exec %s "$@"\n' "$WORK/realctl"
} > "$CELLGUARD_MODDIR/bin/cellguardctl"
chmod 755 "$CELLGUARD_MODDIR/bin/cellguardctl"
OUT=$(CELLGUARD_MODDIR="$CELLGUARD_MODDIR" sh "$HERE/../magisk/uninstall.sh" 2>&1)
check "uninstall refused" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the daemon is named as the cause" "daemon_running" "$(echo "$OUT" | grep '^ERROR=' | cut -d= -f2)"
check "the configuration is kept" "yes" "$([ -f "$CELLGUARD_STATE/rules.conf" ] && echo yes || echo no)"
check "the daemon is still alive" "1" "$(count_daemons)"
cp "$WORK/realctl" "$CELLGUARD_MODDIR/bin/cellguardctl"
chmod 755 "$CELLGUARD_MODDIR/bin/cellguardctl"
"$CTL" daemon stop >/dev/null 2>&1

section "T80 - a leftover rollback directory is rescued, never deleted, by a fresh install"
reset_env
"$CTL" apply force >/dev/null
make_module_zip
sha=$(sha256sum "$WORK/mod.zip" | cut -d' ' -f1)
mkdir -p "$CELLGUARD_MODDIR.old/bin"
printf 'kept\n' > "$CELLGUARD_MODDIR.old/bin/probe"
OUT=$(sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "$sha")
check "install succeeded" "ok" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the leftover is announced" "yes" "$(echo "$OUT" | grep -q '^RESCUED_backup=' && echo yes || echo no)"
check "the old directory is kept aside" "1" "$(ls -d "$CELLGUARD_STATE"/rescue/backup.* 2>/dev/null | wc -l | tr -d ' ')"
check "its content is intact" "1" "$(cat "$CELLGUARD_STATE"/rescue/backup.*/bin/probe 2>/dev/null | grep -c kept)"
rm -rf "$CELLGUARD_STATE"/rescue
"$CTL" daemon stop >/dev/null 2>&1

section "T81 - the published module carries the proof script it depends on"
reset_env
make_module_zip
for entry in bin/cellguard-proof.sh bin/cellguard-install.sh bin/cellguard-mutex.sh bin/cellguardd bin/cellguardctl uninstall.sh module.prop; do
    check "$entry is in the archive" "1" "$(python3 - "$WORK/mod.zip" "$entry" <<'PYZIP'
import sys, zipfile
with zipfile.ZipFile(sys.argv[1]) as z:
    print(sum(1 for n in z.namelist() if n == sys.argv[2]))
PYZIP
)"
done

# ---------------------------------------------------------------------------
# 1.0.12 audit: a proof is only a proof when it is complete, a family that cannot
# be read is never clean, an unknown daemon is never gone, and an old instance
# never deletes a new instance's lock.
# ---------------------------------------------------------------------------

proof_ctl() { # proof_ctl <filter> -> a ctl whose "status" reply goes through it
    w="$WORK/proofctl"
    {
        printf '#!/usr/bin/env sh\n'
        printf 'if [ "${1:-}" = "status" ]; then\n'
        printf '    %s status 2>/dev/null | %s\n' "$CELLGUARD_MODDIR/bin/cellguardctl" "$1"
        printf '    exit ${PROOFCTL_RC:-0}\n'
        printf 'fi\n'
        printf 'exec %s "$@"\n' "$CELLGUARD_MODDIR/bin/cellguardctl"
    } > "$w"
    chmod 755 "$w"
    echo "$w"
}

# A complete filter table, shaped the way Android presents it: the three
# built-in chains with their policies, netd's chains, and rules that belong to
# the system and to a VPN. `iptables -S` has no end marker, so a listing is only
# "complete" in a structural sense — this is the shape every check accepts.
android_table() { # android_table <dest>
    printf '%s\n' \
        '-P INPUT ACCEPT' \
        '-P FORWARD ACCEPT' \
        '-P OUTPUT ACCEPT' \
        '-N fw_INPUT' \
        '-N fw_FORWARD' \
        '-N fw_OUTPUT' \
        '-N bw_INPUT' \
        '-N bw_OUTPUT' \
        '-N natctrl_FORCE_DROP' \
        '-A INPUT -j fw_INPUT' \
        '-A FORWARD -j fw_FORWARD' \
        '-A FORWARD -j natctrl_FORCE_DROP' \
        '-A OUTPUT -j fw_OUTPUT' \
        '-A OUTPUT -j bw_OUTPUT' \
        '-A OUTPUT -o tun0 -j ACCEPT' \
        '-A fw_INPUT -j RETURN' \
        '-A fw_FORWARD -j RETURN' \
        '-A fw_OUTPUT -j RETURN' \
        '-A bw_INPUT -j RETURN' \
        '-A bw_OUTPUT -m owner --uid-owner 1000 -j REJECT --reject-with icmp-port-unreachable' \
        '-A natctrl_FORCE_DROP -j DROP' > "$1"
}

# The same table in the shape `iptables-save` prints, COMMIT included: the only
# read that proves a table was dumped in full.
save_table() { # save_table <dest>
    {
        printf '*filter\n'
        printf ':INPUT ACCEPT [0:0]\n:FORWARD ACCEPT [0:0]\n:OUTPUT ACCEPT [0:0]\n'
        printf ':fw_INPUT - [0:0]\n:fw_FORWARD - [0:0]\n:fw_OUTPUT - [0:0]\n'
        printf ':bw_INPUT - [0:0]\n:bw_OUTPUT - [0:0]\n:natctrl_FORCE_DROP - [0:0]\n'
        printf '%s\n' \
            '-A INPUT -j fw_INPUT' \
            '-A FORWARD -j fw_FORWARD' \
            '-A FORWARD -j natctrl_FORCE_DROP' \
            '-A OUTPUT -j fw_OUTPUT' \
            '-A OUTPUT -j bw_OUTPUT' \
            '-A OUTPUT -o tun0 -j ACCEPT' \
            '-A fw_INPUT -j RETURN' \
            '-A fw_FORWARD -j RETURN' \
            '-A fw_OUTPUT -j RETURN' \
            '-A bw_INPUT -j RETURN' \
            '-A bw_OUTPUT -m owner --uid-owner 1000 -j REJECT --reject-with icmp-port-unreachable' \
            '-A natctrl_FORCE_DROP -j DROP'
        printf 'COMMIT\n'
    } > "$1"
}

# Replace a wrapper's dump with an arbitrary body, so a test can damage exactly
# one property of the dump and nothing else.
set_save() { # set_save <wrapper> <body-command>
    printf '#!/usr/bin/env sh\n%s\n' "$2" > "$1-save"
    chmod 755 "$1-save"
}

run_proof() { # run_proof <ctl> [ipt4] [ipt6]
    sh "$CELLGUARD_MODDIR/bin/cellguard-proof.sh" "$1" "${2:-$IPT}" "${3:-$IPT6}" 2>/dev/null
}

section "T82 - a proof refuses an unstable snapshot, and the test proves it"
reset_env
"$CTL" apply force >/dev/null
"$CTL" panic >/dev/null
PC=$(proof_ctl "sed 's/^snapshot=stable/snapshot=racy/'")
OUT=$(run_proof "$PC")
check "a racy snapshot is never clean" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "the reason is named" "snapshot_unstable" "$(echo "$OUT" | grep '^PROOF_ERROR=' | cut -d= -f2)"
check "the proof exits non-zero" "1" "$(run_proof "$PC" >/dev/null; echo $?)"
# Mutation: the same reply must be accepted once the check is removed, otherwise
# the assertion above would not be testing the check at all.
sed '/snapshot)" = "stable"/d' "$CELLGUARD_MODDIR/bin/cellguard-proof.sh" > "$WORK/proof.mut"
chmod 755 "$WORK/proof.mut"
MUT=$(sh "$WORK/proof.mut" "$PC" "$IPT" "$IPT6" 2>/dev/null | grep '^CLEAN_V4=' | cut -d= -f2)
check "without the check the racy reply would be accepted" "clean" "$MUT"
"$CTL" daemon stop >/dev/null 2>&1

section "T83 - a proof refuses a duplicated key, and the test proves it"
reset_env
"$CTL" apply force >/dev/null
"$CTL" panic >/dev/null
PC=$(proof_ctl "sed 's/^rules_v4=0/rules_v4=0\nrules_v4=0/'")
OUT=$(run_proof "$PC")
check "a duplicated key is never clean" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "the duplicated key is named" "duplicate_key:rules_v4" "$(echo "$OUT" | grep '^PROOF_ERROR=' | cut -d= -f2)"
# Mutation: a reader that takes the first occurrence of each key, and that does
# not check the keys are present exactly once. The duplicated reply must then be
# accepted, otherwise the assertion above would not be testing the parser.
cp "$CELLGUARD_MODDIR/bin/cellguard-proof.sh" "$WORK/proof.mut"
sed -i -e '/d=$(dup_keys "$REPLY")/d' \
    -e '/-z "$d" ] || { PROOF_ERROR="duplicate_key/d' \
    -e 's,\[ "$(pair_count "$REPLY" "$1")" = "1" \] || return 1,[ "$(pair_count "$REPLY" "$1")" -ge 1 ] || return 1,' \
    -e '/for k in \$REQ_KEYS; do/,/^    done$/d' \
    -e 's,sed -n "s/\^$2=//p"; },sed -n "s/^$2=//p" | head -1; },' \
    "$WORK/proof.mut"
chmod 755 "$WORK/proof.mut"
MUT=$(sh "$WORK/proof.mut" "$PC" "$IPT" "$IPT6" 2>/dev/null | grep '^CLEAN_V4=' | cut -d= -f2)
check "a first-occurrence reader would accept it" "clean" "$MUT"
"$CTL" daemon stop >/dev/null 2>&1

section "T84 - a proof refuses a missing key, an unknown line and a truncated listing"
reset_env
"$CTL" apply force >/dev/null
"$CTL" panic >/dev/null
PC=$(proof_ctl "grep -v '^END=ok'")
OUT=$(run_proof "$PC")
check "a reply without END is unverified" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "the missing key is named" "missing_key:END" "$(echo "$OUT" | grep '^PROOF_ERROR=' | cut -d= -f2)"
PC=$(proof_ctl "sed '1i FOO=bar'")
OUT=$(run_proof "$PC")
check "an unknown key is unverified" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "the unknown key is named" "unexpected:key:FOO" "$(echo "$OUT" | grep '^PROOF_ERROR=' | cut -d= -f2)"
PC=$(proof_ctl "sed '1i nonsense line'")
OUT=$(run_proof "$PC")
check "an unknown line is unverified" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "the unknown line is named" "unexpected:line:nonsense line" "$(echo "$OUT" | grep '^PROOF_ERROR=' | cut -d= -f2)"
# A truncated listing only invalidates the family it belongs to.
PC=$(proof_ctl "grep -v '^E|4|'")
OUT=$(run_proof "$PC")
check "the truncated family is unverified" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "the other family is still proven" "clean" "$(echo "$OUT" | grep '^CLEAN_V6=' | cut -d= -f2)"
PC=$(proof_ctl "grep -v '^E|6|'")
OUT=$(run_proof "$PC")
check "a truncated ipv6 listing is unverified" "unverified" "$(echo "$OUT" | grep '^CLEAN_V6=' | cut -d= -f2)"
check "ipv4 is still proven" "clean" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
"$CTL" daemon stop >/dev/null 2>&1

section "T85 - a proof refuses a non-zero status and an absent backend"
reset_env
"$CTL" apply force >/dev/null
"$CTL" panic >/dev/null
PC=$(proof_ctl "cat")
OUT=$(PROOFCTL_RC=1 run_proof "$PC")
check "a failing status is unverified" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "the failure is named" "status_failed" "$(echo "$OUT" | grep '^PROOF_ERROR=' | cut -d= -f2)"
# No ip6tables on this device: nothing can be read, so nothing is proven.
OUT=$(CELLGUARD_IPT6=/nonexistent/ip6tables run_proof "$CELLGUARD_MODDIR/bin/cellguardctl")
check "an absent backend is not clean" "absent" "$(echo "$OUT" | grep '^CLEAN_V6=' | cut -d= -f2)"
check "the present family is still proven" "clean" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "the proof still fails" "1" "$(CELLGUARD_IPT6=/nonexistent/ip6tables run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" >/dev/null; echo $?)"
# Control: a genuine, complete, stable reply is accepted.
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl")
check "a genuine clean reply is accepted" "clean clean" "$(echo "$OUT" | grep '^CLEAN_V' | cut -d= -f2 | tr '\n' ' ' | sed 's/ $//')"
"$CTL" daemon stop >/dev/null 2>&1

section "T86 - the installer requires both families to be proven"
reset_env
"$CTL" apply force >/dev/null
make_module_zip
sha=$(sha256sum "$WORK/mod.zip" | cut -d' ' -f1)
old_sha=$(sha256sum "$CELLGUARD_MODDIR/bin/cellguardctl" | cut -d' ' -f1)
OUT=$(CELLGUARD_IPT6=/nonexistent/ip6tables sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "$sha")
check "ipv6 missing refuses the install" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the missing family is named" "v6_backend_missing" "$(echo "$OUT" | grep '^VERIFY_ERROR=' | cut -d= -f2)"
check "the previous engine is restored" "$old_sha" "$(sha256sum "$CELLGUARD_MODDIR/bin/cellguardctl" | cut -d' ' -f1)"
# The device has no IPv6 backend any more, so the previous engine cannot prove
# its own apply either: the rollback is honest about it and keeps its diagnostics.
check "the rollback is not claimed" "failed" "$(echo "$OUT" | grep '^ROLLBACK=' | cut -d= -f2)"
check "the rollback says where it stopped" "verify_old_failed" "$(echo "$OUT" | grep '^ROLLBACK_STEP=' | cut -d= -f2)"
check "the rules are still applied" "2" "$(rules_of 4)"
OUT=$(CELLGUARD_IPT4=/nonexistent/iptables sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "$sha")
check "ipv4 missing refuses the install" "v4_backend_missing" "$(echo "$OUT" | grep '^VERIFY_ERROR=' | cut -d= -f2)"
OUT=$(CELLGUARD_IPT4=/nonexistent/iptables CELLGUARD_IPT6=/nonexistent/ip6tables \
    sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "$sha")
check "no backend at all refuses the install" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the absence is named" "v4_backend_missing" "$(echo "$OUT" | grep '^VERIFY_ERROR=' | cut -d= -f2)"
# A backend that is present but cannot read its table is not a working backend.
printf '#!/usr/bin/env sh\nexit 1\n' > "$WORK/badip6"
chmod 755 "$WORK/badip6"
OUT=$(CELLGUARD_IPT6="$WORK/badip6" sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "$sha")
check "an unreadable ipv6 is refused" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
# The stub cannot answer `-S OUTPUT`, so the engine does not consider it a
# backend at all: the family is missing, not merely unreadable.
check "the unusable family is named" "v6_backend_missing" "$(echo "$OUT" | grep '^VERIFY_ERROR=' | cut -d= -f2)"
"$CTL" daemon stop >/dev/null 2>&1

section "T87 - an engine that cannot prove its backend is refused"
reset_env
"$CTL" apply force >/dev/null
make_module_zip
old_sha=$(sha256sum "$CELLGUARD_MODDIR/bin/cellguardctl" | cut -d' ' -f1)
# The engine answers everything, but its selftest cannot match a rule.
rm -rf "$WORK/modsrc"
cp -r "$(dirname "$SRC")/." "$WORK/modsrc/"
for f in "$WORK/modsrc"/bin/*; do sed -i '1s|.*|#!/usr/bin/env sh|' "$f"; done
chmod 755 "$WORK/modsrc"/bin/*
cp "$WORK/modsrc/bin/cellguardctl" "$WORK/realctl2"
chmod 755 "$WORK/realctl2"
{
    printf '#!/usr/bin/env sh\n'
    printf 'if [ "${1:-}" = "selftest" ]; then\n'
    printf '    echo "owner_match_v4=0"\n'
    printf '    echo "oif_match_v4=1"\n'
    printf '    echo "owner_match_v6=1"\n'
    printf '    echo "oif_match_v6=1"\n'
    printf '    echo "RESULT=error"\n'
    printf '    exit 1\n'
    printf 'fi\n'
    printf 'exec %s "$@"\n' "$WORK/realctl2"
} > "$WORK/modsrc/bin/cellguardctl"
chmod 755 "$WORK/modsrc/bin/cellguardctl"
rm -f "$WORK/mod.zip"
( cd "$WORK/modsrc" && python3 -m zipfile -c "$WORK/mod.zip" . >/dev/null )
sha=$(sha256sum "$WORK/mod.zip" | cut -d' ' -f1)
OUT=$(sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "$sha")
check "an unprovable backend is refused" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the selftest is named" "selftest_failed" "$(echo "$OUT" | grep '^VERIFY_ERROR=' | cut -d= -f2)"
check "the previous engine is back" "$old_sha" "$(sha256sum "$CELLGUARD_MODDIR/bin/cellguardctl" | cut -d' ' -f1)"
check "the rollback is proven" "ok" "$(echo "$OUT" | grep '^ROLLBACK=' | cut -d= -f2)"
"$CTL" daemon stop >/dev/null 2>&1

# ---------------------------------------------------------------------------
# 1.0.13 audit C1: a rollback is only claimed when the restored engine proves the
# whole protection — both families — whatever its configuration format is.
# ---------------------------------------------------------------------------

# Build a module whose engine fails at the selftest, so the installer has to roll
# back to the engine already installed. $1 wraps the *installed* engine.
install_with_failing_engine() { # install_with_failing_engine <wrapper-script>
    reset_env
    "$CTL" apply force >/dev/null
    rm -rf "$WORK/modsrc"
    cp -r "$(dirname "$SRC")/." "$WORK/modsrc/"
    for f in "$WORK/modsrc"/bin/*; do sed -i '1s|.*|#!/usr/bin/env sh|' "$f"; done
    chmod 755 "$WORK/modsrc"/bin/*
    cp "$WORK/modsrc/bin/cellguardctl" "$WORK/realctl2"
    chmod 755 "$WORK/realctl2"
    printf '#!/usr/bin/env sh\nif [ "${1:-}" = "selftest" ]; then\n    echo "owner_match_v4=0"\n    echo "RESULT=error"\n    exit 1\nfi\nexec %s "$@"\n' \
        "$WORK/realctl2" > "$WORK/modsrc/bin/cellguardctl"
    chmod 755 "$WORK/modsrc/bin/cellguardctl"
    # The engine already installed is the one the wrapper describes.
    cp "$WORK/realctl2" "$CELLGUARD_MODDIR/bin/cellguardctl.real"
    { printf '#!/usr/bin/env sh\n'; cat "$1"; printf 'exec %s "$@"\n' "$CELLGUARD_MODDIR/bin/cellguardctl.real"; } \
        > "$CELLGUARD_MODDIR/bin/cellguardctl"
    chmod 755 "$CELLGUARD_MODDIR/bin/cellguardctl" "$CELLGUARD_MODDIR/bin/cellguardctl.real"
    rm -f "$WORK/mod.zip"
    ( cd "$WORK/modsrc" && python3 -m zipfile -c "$WORK/mod.zip" . >/dev/null )
    sha=$(sha256sum "$WORK/mod.zip" | cut -d' ' -f1)
    sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "$sha"
}

section "T101 - a rollback to an engine without ipv6 is not a rollback"
reset_env
# The installed engine answers as a build that lost its ipv6 backend.
cat > "$WORK/degrade6" <<'EOS'
if [ "${1:-}" = "status" ]; then
    "$CELLGUARD_MODDIR/bin/cellguardctl.real" "$@" | sed -e 's/^ip6tables=1$/ip6tables=0/' \
        -e 's/^rules_dump_6=.*$/rules_dump_6=0/' -e 's/^rules_v6=.*$/rules_v6=?/' \
        -e 's/^chains_v6=.*$/chains_v6=?/' -e 's/^foreign_jumps_v6=.*$/foreign_jumps_v6=?/' \
        -e 's/^unparsed_v6=.*$/unparsed_v6=?/' -e 's/^jump_v6=.*$/jump_v6=?/'
    exit 0
fi
EOS
OUT=$(install_with_failing_engine "$WORK/degrade6")
check "the new engine is refused" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the rollback is not claimed" "failed" "$(echo "$OUT" | grep '^ROLLBACK=' | cut -d= -f2)"
check "the step that failed is named" "verify_old_failed" "$(echo "$OUT" | grep '^ROLLBACK_STEP=' | cut -d= -f2)"
check "the reason names ipv6" "v6_backend_missing" "$(echo "$OUT" | grep '^ROLLBACK_VERIFY_ERROR=' | cut -d= -f2)"
"$CTL" daemon stop >/dev/null 2>&1

section "T102 - the same rollback is claimed by the 1.0.12 rule"
reset_env
# Mutation: the pre-1.0.13 rule accepted a rollback whose engine had no ipv6.
rm -rf "$WORK/mutsrc"
cp -r "$(dirname "$SRC")" "$WORK/mutsrc"
for f in "$WORK/mutsrc"/bin/*; do sed -i '1s|.*|#!/usr/bin/env sh|' "$f"; done
chmod 755 "$WORK/mutsrc"/bin/*
python3 - "$WORK/mutsrc/bin/cellguard-install.sh" <<'EOP'
import pathlib, sys
p = pathlib.Path(sys.argv[1])
s = p.read_text()
one = '        [ "$be" = "1" ] || { VERR="v${fam}_backend_missing"; return 1; }'
assert one in s
s = s.replace(one, '        :', 1)
many = '            VERR="v${fam}_backend_missing"\n            return 1'
assert many in s
s = s.replace(many, '            continue', 1)
p.write_text(s)
EOP
# SRC is resolved once at startup: the mutation is selected by setting it here.
OUT=$(SRC="$WORK/mutsrc/bin"; install_with_failing_engine "$WORK/degrade6")
check "the mutated installer claims the rollback" "ok" "$(echo "$OUT" | grep '^ROLLBACK=' | cut -d= -f2)"
"$CTL" daemon stop >/dev/null 2>&1

section "T103 - a rollback to an engine whose rules differ is not a rollback"
reset_env
cat > "$WORK/degrade_rules" <<'EOS'
if [ "${1:-}" = "status" ]; then
    "$CELLGUARD_MODDIR/bin/cellguardctl.real" "$@" | sed -e 's/^rules_v4=2$/rules_v4=1/'
    exit 0
fi
EOS
OUT=$(install_with_failing_engine "$WORK/degrade_rules")
check "the new engine is refused" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the rollback is not claimed" "failed" "$(echo "$OUT" | grep '^ROLLBACK=' | cut -d= -f2)"
check "the step that failed is named" "verify_old_failed" "$(echo "$OUT" | grep '^ROLLBACK_STEP=' | cut -d= -f2)"
"$CTL" daemon stop >/dev/null 2>&1
section "T104 - flock is found as a busybox applet when PATH has none"
mkdir -p "$WORK/bb" "$WORK/emptybin"
printf '#!/bin/sh\n[ "${1:-}" = flock ] || exit 127\nshift\nexec %s "$@"\n' "$(command -v flock)" > "$WORK/bb/busybox"
chmod 755 "$WORK/bb/busybox"
OUT=$(env -u CELLGUARD_FLOCK PATH="$WORK/emptybin" MAGISKBIN="$WORK/bb" \
    /bin/sh -c '. "$1"; cg_mutex_bin' _ "$SRC/cellguard-mutex.sh" 2>/dev/null)
check "the applet is named as a command" "flock" "$(printf '%s\n' "$OUT" | awk 'NF{print $2}' | tail -1)"
check "the command is the busybox path" "$WORK/bb/busybox" "$(printf '%s\n' "$OUT" | awk 'NF{print $1}' | tail -1)"
OUT=$(env -u CELLGUARD_FLOCK PATH="$WORK/emptybin" MAGISKBIN="$WORK/nothing" \
    /bin/sh -c '. "$1"; cg_mutex_bin || echo "rc=$?"' _ "$SRC/cellguard-mutex.sh" 2>/dev/null)
check "no flock anywhere is reported" "rc=1" "$(printf '%s\n' "$OUT" | tail -1)"

# The sections below need the real engine back in place.
make_module_zip
sha=$(sha256sum "$WORK/mod.zip" | cut -d' ' -f1)
sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "$sha" >/dev/null 2>&1
"$CTL" daemon stop >/dev/null 2>&1

section "T88 - a daemon that cannot be inspected is neither alive nor dead"
reset_env
"$CTL" apply force >/dev/null
make_module_zip
sha=$(sha256sum "$WORK/mod.zip" | cut -d' ' -f1)
# The installed engine cannot prove its stop, so the installer has to decide from
# the process table alone. Three fixture tables, three different answers.
cp "$CELLGUARD_MODDIR/bin/cellguardctl" "$WORK/realctl3"
chmod 755 "$WORK/realctl3"
{
    printf '#!/usr/bin/env sh\n'
    printf 'if [ "${1:-}" = "daemon" ] && [ "${2:-}" = "stop" ]; then\n'
    printf '    echo "RESULT=error"\n'
    printf '    echo "ERROR=busy"\n'
    printf '    exit 1\n'
    printf 'fi\n'
    printf 'exec %s "$@"\n' "$WORK/realctl3"
} > "$CELLGUARD_MODDIR/bin/cellguardctl"
chmod 755 "$CELLGUARD_MODDIR/bin/cellguardctl"
pid=$$
start=$(sed 's/^.*) //' /proc/$$/stat | cut -d' ' -f20)
mkdir -p "$WORK/proc/$pid"
printf '%s\n%s\n' "$pid" "$start" > "$CELLGUARD_STATE/daemon.pid"
# alive: a live PID, named cellguardd, with the recorded start time.
printf 'cellguardd\000' > "$WORK/proc/$pid/cmdline"
python3 -c 'import sys; print("1 (cellguardd) S" + " 0"*18 + " " + sys.argv[1])' "$start" > "$WORK/proc/$pid/stat"
OUT=$(CELLGUARD_PROC="$WORK/proc" sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "$sha")
check "a live daemon blocks the install" "old_daemon_running" "$(echo "$OUT" | grep '^ERROR=' | cut -d= -f2)"
# unknown: the same PID, but its command line cannot be read.
rm -f "$WORK/proc/$pid/cmdline"
OUT=$(CELLGUARD_PROC="$WORK/proc" sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "$sha")
check "an uninspectable daemon blocks the install" "old_daemon_unknown" "$(echo "$OUT" | grep '^ERROR=' | cut -d= -f2)"
check "nothing was swapped for an unknown daemon" "not_needed" "$(echo "$OUT" | grep '^ROLLBACK=' | cut -d= -f2)"
# dead: the recorded PID belongs to a live process that is not the daemon. The
# 1.0.16 engine read /proc whatever the caller said, so the two cases below used
# the fake table all the way through; an engine that honours CELLGUARD_PROC
# cannot start a daemon it cannot see in that table, so the start phase runs
# against the real one. The recycled-PID case itself is T111.
printf 'cellguardd\000' > "$WORK/proc/$pid/cmdline"
python3 -c 'import sys; print("1 (cellguardd) S" + " 0"*18 + " 999999999")' > "$WORK/proc/$pid/stat"
printf '%s\n%s\n' "$pid" "999999999" > "$CELLGUARD_STATE/daemon.pid"
OUT=$(sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "$sha")
check "a live process that is not the daemon does not block the install" "ok" \
    "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
# dead: the recorded PID is gone. The previous case started a real daemon, so it
# is stopped first: a live daemon with a clobbered PID file is another scenario.
"$CTL" daemon stop >/dev/null 2>&1
printf '%s\n%s\n' "999999" "1" > "$CELLGUARD_STATE/daemon.pid"
OUT=$(sh "$WORK/modsrc/bin/cellguard-install.sh" "$WORK/mod.zip" "$sha")
check "a missing daemon does not block the install" "ok" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
cp "$WORK/realctl3" "$CELLGUARD_MODDIR/bin/cellguardctl"
chmod 755 "$CELLGUARD_MODDIR/bin/cellguardctl"
"$CTL" daemon stop >/dev/null 2>&1

section "T89 - an old instance never removes a lock that changed hands"
reset_env
# A lock owned by a live process (this shell): an instance that judged it stale
# (PID 999999) must not be able to delete it.
printf '%s\n%s\n' "$$" "$(sed 's/^.*) //' /proc/$$/stat | cut -d' ' -f20)" > "$CELLGUARD_STATE/.lock"
OUT=$("$CTL" lock-break 999999 1 2>/dev/null)
check "the takeover is refused" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the refusal is named" "lock_changed" "$(echo "$OUT" | grep '^ERROR=' | cut -d= -f2)"
check "the lock is untouched" "$$" "$(sed -n '1p' "$CELLGUARD_STATE/.lock")"
check "the lock still belongs to a live owner" "live" "$("$CTL" lock-state | sed -n 's/^lock_state=//p')"
# The same call with the identity that is really there does remove it.
OUT=$("$CTL" lock-break "$$" "$(sed 's/^.*) //' /proc/$$/stat | cut -d' ' -f20)" 2>/dev/null)
check "a stale lock of the named instance is removed" "removed" "$(echo "$OUT" | grep '^BREAK=' | cut -d= -f2)"
check "the lock is gone" "free" "$("$CTL" lock-state | sed -n 's/^lock_state=//p')"
check "no file was lost" "0" "$(ls -1 "$CELLGUARD_STATE"/.lock.lost.* 2>/dev/null | wc -l | tr -d ' ')"

section "T90 - concurrent daemon lifecycle stays consistent"
reset_env
"$CTL" apply force >/dev/null
"$CTL" daemon start >/dev/null 2>&1 &
p1=$!
"$CTL" daemon start >/dev/null 2>&1 &
p2=$!
wait $p1; wait $p2
check "two concurrent starts leave one daemon" "1" "$(count_daemons)"
check "the daemon lock names that daemon" "$(sed -n '1p' "$CELLGUARD_STATE/daemon.pid")" "$(daemon_lock_owner)"
"$CTL" daemon stop >/dev/null 2>&1 &
p1=$!
"$CTL" daemon stop >/dev/null 2>&1 &
p2=$!
wait $p1; wait $p2
check "two concurrent stops leave no daemon" "0" "$(count_daemons)"
check "no engine lock is left behind" "free" "$("$CTL" lock-state | sed -n 's/^lock_state=//p')"
check "no daemon lock is left behind" "" "$(daemon_lock_owner)"
# start against stop, then repeated restarts.
"$CTL" daemon start >/dev/null 2>&1 &
p1=$!
"$CTL" daemon stop >/dev/null 2>&1 &
p2=$!
wait $p1; wait $p2
check "start against stop leaves at most one daemon" "1" "$([ "$(count_daemons)" -le 1 ] && echo 1 || echo 0)"
i=0
while [ "$i" -lt 5 ]; do
    "$CTL" daemon restart >/dev/null 2>&1
    i=$((i + 1))
done
check "five restarts leave one daemon" "1" "$(count_daemons)"
check "no lock file was lost" "0" "$(ls -1 "$CELLGUARD_STATE"/.lock.lost.* "$CELLGUARD_STATE"/.daemon.lock.lost.* 2>/dev/null | wc -l | tr -d ' ')"
check "the rules are still applied" "2" "$(rules_of 4)"
"$CTL" daemon stop >/dev/null 2>&1

section "T91 - the daemon never takes over a lock it cannot prove dead"
reset_env
"$CTL" apply force >/dev/null
"$CTL" daemon start >/dev/null
FIRST=$(sed -n '1p' "$CELLGUARD_STATE/daemon.pid" 2>/dev/null)
# A second instance started while the first holds the lock must exit at once and
# leave the owner, its PID file and its lock intact.
CELLGUARD_INTERVAL=1 "$CELLGUARD_MODDIR/bin/cellguardd" >/dev/null 2>&1
check "the second daemon exits" "0" "$?"
check "the first daemon is untouched" "$FIRST" "$(sed -n '1p' "$CELLGUARD_STATE/daemon.pid" 2>/dev/null)"
check "exactly one daemon" "1" "$(count_daemons)"
check "the lock is still the first daemon's" "$FIRST" "$(daemon_lock_owner)"
"$CTL" daemon stop >/dev/null 2>&1

# ---------------------------------------------------------------------------
# 1.0.13 audit C2: a proof reads the exit code of the listing, counts records by
# family, and never turns a read error into an absence of rules.
# ---------------------------------------------------------------------------

# wrap_ipt <name> <rc> <listing-file>: answers "-S" with the file and the status,
# and everything else with the real fake backend.
wrap_ipt() { # wrap_ipt <name> <rc> <listing> [dump-source]
    w="$WORK/$1"
    {
        printf '#!/usr/bin/env sh\n'
        printf 'if [ "${1:-}" = "-S" ]; then\n'
        printf '    cat %s\n' "$3"
        printf '    exit %s\n' "$2"
        printf 'fi\n'
        printf 'exec %s "$@"\n' "$IPT"
    } > "$w"
    chmod 755 "$w"
    # The proof requires a dump that ends with COMMIT, so every fake backend gets
    # its `-save` companion. By default it describes the same table the listing
    # shows; a test that needs the two reads to disagree passes a fourth argument.
    if [ -n "${4:-}" ]; then
        dump="$4"
    else
        to_save "$3" > "$w.save"
        dump="$w.save"
    fi
    printf '#!/usr/bin/env sh\ncat %s\n' "$dump" > "$w-save"
    chmod 755 "$w-save"
    echo "$w"
}

# `iptables -S` lines -> the shape `iptables-save` prints, with its COMMIT marker.
to_save() { # to_save <listing> -> save-format dump on stdout
    awk '
        BEGIN { print "*filter" }
        /^-A / { rules[n++] = $0; next }
        /^-P / { printf ":%s %s [0:0]\n", $2, $3; next }
        /^-N / { printf ":%s - [0:0]\n", $2; next }
        END {
            for (i = 0; i < n; i++) print rules[i]
            print "COMMIT"
        }' "$1"
}

section "T92 - a failing iptables -S is never a clean family"
reset_env
"$CTL" apply force >/dev/null
"$CTL" panic >/dev/null
# A listing that looks perfect, printed by a command that failed.
android_table "$WORK/clean.list"
W=$(wrap_ipt ipt-fail 1 "$WORK/clean.list")
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W")
check "a non-zero listing is unverified" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "the failure and its code are named" "listing_failed_v4:1" "$(echo "$OUT" | grep '^DETAIL_V4=' | cut -d= -f2)"
check "the proof fails" "1" "$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" >/dev/null; echo $?)"
check "the other family is still proven" "clean" "$(echo "$OUT" | grep '^CLEAN_V6=' | cut -d= -f2)"
# Mutation: a reader that ignores the status sees a perfect table.
sed 's/^    rc=\$?/    rc=0/' "$CELLGUARD_MODDIR/bin/cellguard-proof.sh" > "$WORK/proof.mut"
chmod 755 "$WORK/proof.mut"
MUT=$(sh "$WORK/proof.mut" "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$IPT6" 2>/dev/null |
    grep '^CLEAN_V4=' | cut -d= -f2)
check "without the status check it would be clean" "clean" "$MUT"

section "T93 - an empty listing is not a clean table"
: > "$WORK/empty.list"
android_table "$WORK/empty.save"
# The dump is whole on purpose: only the emptiness of the listing is under test.
W=$(wrap_ipt ipt-empty 0 "$WORK/empty.list" "$WORK/empty.save")
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W")
check "an empty listing is unverified" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "the empty answer is named" "listing_empty_v4" "$(echo "$OUT" | grep '^DETAIL_V4=' | cut -d= -f2)"
sed -e 's/if \[ -z "\$listing" \]/if false/' \
    -e 's/^    \[ "\$why" = "ok" \] || { DETAIL=/    true || { DETAIL=/' \
    "$CELLGUARD_MODDIR/bin/cellguard-proof.sh" > "$WORK/proof.mut"
chmod 755 "$WORK/proof.mut"
MUT=$(sh "$WORK/proof.mut" "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$IPT6" 2>/dev/null)
check "without the emptiness check the grammar still refuses" "unverified" \
    "$(echo "$MUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "and the comparison names what it missed" "reads_disagree_v4" \
    "$(echo "$MUT" | grep '^DETAIL_V4=' | cut -d= -f2)"

section "T94 - records are counted per family, by field"
reset_env
"$CTL" apply force >/dev/null
"$CTL" panic >/dev/null
android_table "$WORK/clean.list"
W=$(wrap_ipt ipt-ok 0 "$WORK/clean.list")
# A record of the other family must not be counted for this one, and must not
# invalidate it either: each family has its own marker and its own count.
PC=$(proof_ctl "sed -e 's/^E|4|0/E|4|0\nJ|6|1|CELLGUARD6_A/' -e 's/^E|6|0/E|6|1/'")
OUT=$(run_proof "$PC" "$W")
check "an ipv6 record does not dirty ipv4" "clean" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "the ipv6 record dirties ipv6" "dirty" "$(echo "$OUT" | grep '^CLEAN_V6=' | cut -d= -f2)"
# A marker that disagrees with the records it carries is a truncated listing.
PC=$(proof_ctl "sed 's/^E|4|0/E|4|1/'")
OUT=$(run_proof "$PC" "$W")
check "a wrong marker count is unverified" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "the truncated family is named" "listing_truncated_v4" "$(echo "$OUT" | grep '^DETAIL_V4=' | cut -d= -f2)"
# A record of a family that does not exist is malformed, not "some other family".
PC=$(proof_ctl "sed 's/^E|4|0/E|4|0\nJ|9|1|CELLGUARD9_A/'")
OUT=$(run_proof "$PC" "$W")
check "a record of no known family is refused" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "the malformed record is named" "record_malformed_v4" "$(echo "$OUT" | grep '^DETAIL_V4=' | cut -d= -f2)"

section "T95 - only CELLGUARD residue dirties a family"
reset_env
"$CTL" apply force >/dev/null
"$CTL" panic >/dev/null
android_table "$WORK/foreign.list"
W=$(wrap_ipt ipt-foreign 0 "$WORK/foreign.list")
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W")
check "another component's rules are not residue" "clean" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
printf '%s\n' '-P INPUT ACCEPT' '-N CELLGUARD4_A' > "$WORK/residue.list"
W=$(wrap_ipt ipt-residue 0 "$WORK/residue.list")
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W")
check "a CELLGUARD chain is residue" "dirty" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "the residue is named" "residue_v4" "$(echo "$OUT" | grep '^DETAIL_V4=' | cut -d= -f2)"
# An unreadable table (permission denied) is not an empty one.
printf '#!/usr/bin/env sh\nexit 4\n' > "$WORK/ipt-denied"
chmod 755 "$WORK/ipt-denied"
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$WORK/ipt-denied")
check "an unreadable table is unverified" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "its status is kept" "listing_failed_v4:4" "$(echo "$OUT" | grep '^DETAIL_V4=' | cut -d= -f2)"

section "T105 - a partial table with a zero status is never a clean family"
reset_env
"$CTL" apply force >/dev/null
"$CTL" panic >/dev/null
android_table "$WORK/table.ok"
# 1/2. Complete IPv4 and IPv6 listings, status 0: the only shape that may be clean.
W4=$(wrap_ipt ipt-c2-ok4 0 "$WORK/table.ok")
W6=$(wrap_ipt ipt-c2-ok6 0 "$WORK/table.ok")
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W4" "$W6")
check "a complete IPv4 table is clean" "clean" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "a complete IPv6 table is clean" "clean" "$(echo "$OUT" | grep '^CLEAN_V6=' | cut -d= -f2)"
check "the proof succeeds" "0" "$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W4" "$W6" >/dev/null; echo $?)"
# 3. A partial listing that exits 0: the defect C2 names. The table stops after
#    the IPv4 chains it managed to print; nothing in it says CELLGUARD.
grep -v -e '^-P FORWARD' -e 'fw_FORWARD' "$WORK/table.ok" > "$WORK/table.partial4"
# The dump is complete and the listing is torn: that is the case the listing
# grammar exists for, and the one a save-only reader would call clean.
to_save "$WORK/table.ok" > "$WORK/table.ok.save"
W=$(wrap_ipt ipt-c2-part4 0 "$WORK/table.partial4" "$WORK/table.ok.save")
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6")
check "a partial IPv4 table is not clean" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "the missing chain is named" "listing_policy_missing:FORWARD_v4" "$(echo "$OUT" | grep '^DETAIL_V4=' | cut -d= -f2)"
check "the other family is still proven" "clean" "$(echo "$OUT" | grep '^CLEAN_V6=' | cut -d= -f2)"
# The same reply with the listing grammar removed: the comparison with the dump
# still refuses it, so the assertion above does not rest on one parser alone.
python3 "$HERE/mutate.py" proof-no-grammar "$CELLGUARD_MODDIR/bin/cellguard-proof.sh" \
    "$WORK/proof.mut"
chmod 755 "$WORK/proof.mut"
MUT=$(sh "$WORK/proof.mut" "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6" 2>/dev/null)
check "without the listing grammar the tear is still refused" "unverified" \
    "$(echo "$MUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "and the comparison names it" "reads_disagree_v4" \
    "$(echo "$MUT" | grep '^DETAIL_V4=' | cut -d= -f2)"
# 4. The same on IPv6.
grep -v -e '^-P FORWARD' -e 'fw_FORWARD' "$WORK/table.ok" > "$WORK/table.partial6"
W6P=$(wrap_ipt ipt-c2-part6 0 "$WORK/table.partial6")
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W4" "$W6P")
check "a partial IPv6 table is not clean" "unverified" "$(echo "$OUT" | grep '^CLEAN_V6=' | cut -d= -f2)"
check "its reason names the family" "listing_policy_missing:FORWARD_v6" "$(echo "$OUT" | grep '^DETAIL_V6=' | cut -d= -f2)"
# 5. A table that prints nothing but one OUTPUT policy.
printf '%s\n' '-P OUTPUT ACCEPT' > "$WORK/table.onlyout"
W=$(wrap_ipt ipt-c2-onlyout 0 "$WORK/table.onlyout")
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6")
check "a lone OUTPUT policy is not clean" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "the first missing chain is named" "listing_policy_missing:INPUT_v4" "$(echo "$OUT" | grep '^DETAIL_V4=' | cut -d= -f2)"
# 6. Only part of the built-in chains.
printf '%s\n' '-P INPUT ACCEPT' '-P OUTPUT ACCEPT' > "$WORK/table.twopolicies"
W=$(wrap_ipt ipt-c2-two 0 "$WORK/table.twopolicies")
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6")
check "two policies out of three are not clean" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
# 7. A line the grammar cannot read.
cp "$WORK/table.ok" "$WORK/table.unknown"
printf '%s\n' 'ACCEPT all traffic' >> "$WORK/table.unknown"
W=$(wrap_ipt ipt-c2-unknown 0 "$WORK/table.unknown")
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6")
check "an unknown line is not clean" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "the unknown line is named" "listing_unknown_line:ACCEPT_v4" "$(echo "$OUT" | grep '^DETAIL_V4=' | cut -d= -f2)"
# A rule aimed at a chain the listing never declares: a listing cut before its -N
# section, or before its last rules.
grep -v -e '^-N fw_OUTPUT' "$WORK/table.ok" > "$WORK/table.dangling"
W=$(wrap_ipt ipt-c2-dangling 0 "$WORK/table.dangling")
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6")
check "a jump to an undeclared chain is not clean" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "the undeclared chain is named" "listing_undeclared_chain:fw_OUTPUT_v4" "$(echo "$OUT" | grep '^DETAIL_V4=' | cut -d= -f2)"
# A line cut in the middle of its arguments.
cp "$WORK/table.ok" "$WORK/table.cut"
printf '%s\n' '-A bw_INPUT -m owner --uid-owner' >> "$WORK/table.cut"
W=$(wrap_ipt ipt-c2-cut 0 "$WORK/table.cut")
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6")
check "a truncated rule line is not clean" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "the truncation is named" "listing_rule_truncated_v4" "$(echo "$OUT" | grep '^DETAIL_V4=' | cut -d= -f2)"
# 8. Empty output with status 0 (also covered by T93: kept here for the contract).
: > "$WORK/table.empty"
W=$(wrap_ipt ipt-c2-empty 0 "$WORK/table.empty")
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6")
check "an empty listing is not clean" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "the empty answer is named" "listing_empty_v4" "$(echo "$OUT" | grep '^DETAIL_V4=' | cut -d= -f2)"
# 9. A partial listing whose command also failed: the status wins.
W=$(wrap_ipt ipt-c2-partfail 3 "$WORK/table.partial4")
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6")
check "a failed partial listing is not clean" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "its status is named" "listing_failed_v4:3" "$(echo "$OUT" | grep '^DETAIL_V4=' | cut -d= -f2)"
# 10. No backend for this family.
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "-" "$W6")
check "a missing backend is absent, not clean" "absent" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "the absence is named" "no_backend_v4" "$(echo "$OUT" | grep '^DETAIL_V4=' | cut -d= -f2)"
# 11. A backend that exists but cannot be executed.
printf '#!/usr/bin/env sh\ncat %s\n' "$WORK/table.ok" > "$WORK/ipt-noexec"
chmod 644 "$WORK/ipt-noexec"
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$WORK/ipt-noexec" "$W6")
check "a non-executable backend is not clean" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "the unusable backend is named" "backend_not_executable_v4" "$(echo "$OUT" | grep '^DETAIL_V4=' | cut -d= -f2)"
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$WORK/no-such-iptables" "$W6")
check "a missing backend path is not clean" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
# 12/13. A CELLGUARD chain, and a CELLGUARD jump, are residue.
cp "$WORK/table.ok" "$WORK/table.chain"
printf '%s\n' '-N CELLGUARD4_A' >> "$WORK/table.chain"
W=$(wrap_ipt ipt-c2-chain 0 "$WORK/table.chain")
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6")
check "a CELLGUARD chain is residue" "dirty" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "the residue is named" "residue_v4" "$(echo "$OUT" | grep '^DETAIL_V4=' | cut -d= -f2)"
cp "$WORK/table.ok" "$WORK/table.jump"
printf '%s\n' '-A OUTPUT -j CELLGUARD4_B' >> "$WORK/table.jump"
W=$(wrap_ipt ipt-c2-jump 0 "$WORK/table.jump")
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6")
check "a CELLGUARD jump is residue" "dirty" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
# 14. Another module's chains and a VPN's rules are accepted, whatever they say.
cp "$WORK/table.ok" "$WORK/table.other"
printf '%s\n' '-N other_module' '-A other_module -p tcp --dport 443 -j DROP' \
    '-A OUTPUT -o tun1 -m owner --uid-owner 10123 -j ACCEPT' >> "$WORK/table.other"
W=$(wrap_ipt ipt-c2-other 0 "$WORK/table.other")
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6")
check "other components' rules stay clean" "clean" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "and the proof succeeds" "0" "$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6" >/dev/null; echo $?)"

# ---------------------------------------------------------------------------
# 1.0.13 audit C6: the lock is only ever broken under a real mutex, and a stop
# request belongs to the instance it names.
# ---------------------------------------------------------------------------

section "T96 - no proven mutex, no takeover"
reset_env
"$CTL" apply force >/dev/null
# A dead instance holds the lock: the recovery path is exactly the one that used
# to run without any mutual exclusion.
sleep 0.2 & DEAD=$!
wait $DEAD 2>/dev/null
hold_lock "$DEAD"
OUT=$(CELLGUARD_FLOCK=/nonexistent/flock "$CTL" apply force 2>&1)
check "without a mutex the command refuses" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the refusal names the missing mutex" "lock_unverifiable" "$(echo "$OUT" | grep '^ERROR=' | cut -d= -f2)"
check "the stale lock is left alone" "$DEAD" "$(sed -n '1p' "$CELLGUARD_STATE/.lock" 2>/dev/null)"
# A binary that accepts every lock is not a mutex: the self-test must reject it.
printf '#!/usr/bin/env sh\nexit 0\n' > "$WORK/flock-liar"
chmod 755 "$WORK/flock-liar"
OUT=$(CELLGUARD_FLOCK="$WORK/flock-liar" "$CTL" apply force 2>&1)
check "a mutex that is not exclusive is refused" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the stale lock is still there" "$DEAD" "$(sed -n '1p' "$CELLGUARD_STATE/.lock" 2>/dev/null)"
drop_lock
"$CTL" apply force >/dev/null
check "a proven mutex lets the engine work" "0" "$?"

section "T97 - A reads a stale lock, B takes it, A must not move B's lock"
reset_env
"$CTL" apply force >/dev/null
sleep 0.2 & DEAD=$!
wait $DEAD 2>/dev/null
hold_lock "$DEAD"
rm -f "$CELLGUARD_STATE/engine.log"
rm -rf "$WORK/t97"
make_hook "$WORK/t97"
# A parks inside the critical section, right after it read the identity of the
# lock it is about to break. No delay is involved: the harness waits for the
# event and then releases A when it decides to.
( CELLGUARD_TEST_HOOK="$WORK/t97/hook" HOOK_POINTS="$WORK/t97" HOOK_PARK_AT=takeover-read \
    "$CTL" apply force > "$WORK/a.out" 2>&1; echo $? > "$WORK/a.rc" ) &
A=$!
wait_for_file "$WORK/t97/parked" 15
check "A reached the critical section" "yes" "$([ -e "$WORK/t97/parked" ] && echo yes || echo no)"
# A holds the mutex: a second instance cannot enter the same section.
flock -x -n "$CELLGUARD_STATE/.mutex" true 2>/dev/null
check "the mutex is held while A is parked" "1" "$?"
# B is started and announces that it is at the mutex; it then blocks on it. The
# order of the two events is proven by the barriers, not by their timing.
mkdir -p "$WORK/t97b"
( CELLGUARD_TEST_HOOK="$WORK/t97/hook" HOOK_POINTS="$WORK/t97b" \
    "$CTL" apply force > "$WORK/b.out" 2>&1; echo $? > "$WORK/b.rc" ) &
B=$!
wait_for_file "$WORK/t97b/seen" 15
check "B is at the mutex while A holds it" "yes" "$([ -e "$WORK/t97b/seen" ] && echo yes || echo no)"
check "B cannot finish while A holds the mutex" "no" "$([ -e "$WORK/b.rc" ] && echo yes || echo no)"
: > "$WORK/t97/go"
wait $A
wait $B
check "A completed" "0" "$(cat "$WORK/a.rc" 2>/dev/null)"
check "B completed" "0" "$(cat "$WORK/b.rc" 2>/dev/null)"
check "A never moved a lock it did not own" "0" "$(grep -c 'lock takeover refused' "$CELLGUARD_STATE/engine.log" 2>/dev/null)"
aside_n=0
for f in "$CELLGUARD_STATE"/.lock.lost.* "$CELLGUARD_STATE"/.lock.stale.*; do
    [ -e "$f" ] && aside_n=$((aside_n + 1))
done
check "no lock was moved aside" "0" "$aside_n"
check "exactly one owner at the end" "free" "$("$CTL" lock-state | sed -n 's/^lock_state=//p')"
# Mutation: the same interleaving with the mutex disabled — the 1.0.13 defect.
# A still reads the stale identity and parks; B takes the lock in that window.
sed 's/if ! cg_mutex_acquire "\$STATE" 20; then/if ! true; then/' \
    "$CELLGUARD_MODDIR/bin/cellguardctl" > "$WORK/ctl.mut"
chmod 755 "$WORK/ctl.mut"
reset_env
"$CTL" apply force >/dev/null
hold_lock "$DEAD"
rm -f "$CELLGUARD_STATE/engine.log"
rm -rf "$WORK/t97m"
make_hook "$WORK/t97m"
( CELLGUARD_TEST_HOOK="$WORK/t97m/hook" HOOK_POINTS="$WORK/t97m" HOOK_PARK_AT=takeover-read \
    sh "$WORK/ctl.mut" apply force > "$WORK/am.out" 2>&1; echo $? > "$WORK/am.rc" ) &
A=$!
wait_for_file "$WORK/t97m/parked" 15
flock -x -n "$CELLGUARD_STATE/.mutex" true 2>/dev/null
check "without the mutex nothing is held" "0" "$?"
# B takes the lock and parks while it holds it, so A resumes into the window the
# defect needs: a lock owned by someone else.
mkdir -p "$WORK/t97mb"
( CELLGUARD_TEST_HOOK="$WORK/t97m/hook" HOOK_POINTS="$WORK/t97mb" HOOK_PARK_AT=lock-acquired \
    sh "$WORK/ctl.mut" apply force > "$WORK/bm.out" 2>&1; echo $? > "$WORK/bm.rc" ) &
B=$!
wait_for_file "$WORK/t97mb/parked" 15
check "B holds the lock while A is parked" "live" "$(sh "$WORK/ctl.mut" lock-state | sed -n 's/^lock_state=//p')"
: > "$WORK/t97m/go"
wait_for_log 'lock takeover refused' 15
check "without the mutex A moves a lock it does not own" "1" "$(grep -c 'lock takeover refused' "$CELLGUARD_STATE/engine.log" 2>/dev/null)"
: > "$WORK/t97mb/go"
wait $A
wait $B
check "A still ends cleanly" "0" "$(cat "$WORK/am.rc" 2>/dev/null)"

section "T98 - a start never erases a stop request aimed at the running daemon"
reset_env
"$CTL" apply force >/dev/null
"$CTL" daemon start >/dev/null
P=$(sed -n '1p' "$CELLGUARD_STATE/daemon.pid" 2>/dev/null)
S=$(sed -n '2p' "$CELLGUARD_STATE/daemon.pid" 2>/dev/null)
check "the daemon runs" "1" "$(count_daemons)"
printf '%s\n%s\n' "$P" "$S" > "$CELLGUARD_STATE/stop"
# A second daemon starts while the first is still running: it must exit without
# clearing the request that belongs to the running instance.
CELLGUARD_INTERVAL=1 "$CELLGUARD_MODDIR/bin/cellguardd" >/dev/null 2>&1
check "the second daemon exits" "0" "$?"
check "the request is still addressed to the first" "$P" "$(sed -n '1p' "$CELLGUARD_STATE/stop" 2>/dev/null)"
# ...and the running daemon honours it.
i=0
while [ "$i" -lt 40 ] && [ "$(count_daemons)" != "0" ]; do sleep 0.25; i=$((i + 1)); done
check "the running daemon stops" "0" "$(count_daemons)"
check "the daemon files are gone" "no" \
    "$([ -e "$CELLGUARD_STATE/daemon.pid" ] && echo yes || echo no)"

section "T99 - a request naming another instance does not stop this one"
reset_env
"$CTL" apply force >/dev/null
"$CTL" daemon start >/dev/null
P=$(sed -n '1p' "$CELLGUARD_STATE/daemon.pid" 2>/dev/null)
printf '%s\n%s\n' "$$" "1" > "$CELLGUARD_STATE/stop"
sleep 2.5
check "the daemon ignores a request for another instance" "$P" "$(sed -n '1p' "$CELLGUARD_STATE/daemon.pid" 2>/dev/null)"
check "it is still the only daemon" "1" "$(count_daemons)"
"$CTL" daemon stop >/dev/null 2>&1
check "an explicit stop still works" "0" "$(count_daemons)"

section "T100 - two starts and two stops at the same time"
reset_env
"$CTL" apply force >/dev/null
"$CTL" daemon start > "$WORK/s1.out" 2>&1 &
"$CTL" daemon start > "$WORK/s2.out" 2>&1 &
wait
check "one daemon is running" "1" "$(count_daemons)"
# Both may answer ok — the command is idempotent — but they must name the same
# single instance, which the next check proves.
check "both starts answered ok" "2" "$(grep -l 'RESULT=ok' "$WORK/s1.out" "$WORK/s2.out" 2>/dev/null | wc -l | tr -d ' ')"
check "the lock names that daemon" "$(sed -n '1p' "$CELLGUARD_STATE/daemon.pid" 2>/dev/null)" "$(daemon_lock_owner)"
"$CTL" daemon stop > "$WORK/t1.out" 2>&1 &
"$CTL" daemon stop > "$WORK/t2.out" 2>&1 &
wait
check "no daemon is left" "0" "$(count_daemons)"
check "both stops answered ok" "2" "$(grep -l 'RESULT=ok' "$WORK/t1.out" "$WORK/t2.out" 2>/dev/null | wc -l | tr -d ' ')"

section "T106 - a stop request must name the instance, not just the PID"
reset_env
"$CTL" apply force >/dev/null
# The loop reacts within a second, so a negative assertion has a short bound.
export CELLGUARD_INTERVAL=1
"$CTL" daemon start >/dev/null
check "the daemon is running" "1" "$(status_field daemon)"
pid=$(sed -n '1p' "$CELLGUARD_STATE/daemon.pid" 2>/dev/null)
start=$(sed -n '2p' "$CELLGUARD_STATE/daemon.pid" 2>/dev/null)
check "the PID file carries a full identity" "yes" \
    "$(case "$pid$start" in ''|*[!0-9]*) echo no ;; *) echo yes ;; esac)"
# 1. The same PID with another start time: that identity is another process.
printf '%s\n%s\n' "$pid" "$((start + 1))" > "$CELLGUARD_STATE/stop"
# A negative assertion has no event to wait for: the bound is an observation
# window, and the control at the end proves the daemon was reading the file
# during it.
sleep 3
check "a foreign start time does not stop the daemon" "1" "$(status_field daemon)"
# 2. A file carrying only the PID: the 1.0.13 shape, no longer a request.
printf '%s\n' "$pid" > "$CELLGUARD_STATE/stop"
sleep 3
check "a PID-only request does not stop the daemon" "1" "$(status_field daemon)"
# 3. A start time that is not a number.
printf '%s\n%s\n' "$pid" "notanumber" > "$CELLGUARD_STATE/stop"
sleep 3
check "an unreadable start time does not stop the daemon" "1" "$(status_field daemon)"
# 4. A file with a third line is not a request this engine writes.
printf '%s\n%s\n%s\n' "$pid" "$start" "extra" > "$CELLGUARD_STATE/stop"
sleep 3
check "an over-long request does not stop the daemon" "1" "$(status_field daemon)"
# Control: the exact identity stops it, so the file was read all along.
printf '%s\n%s\n' "$pid" "$start" > "$CELLGUARD_STATE/stop"
wait_daemon_gone 15
check "the exact identity stops the daemon" "0" "$("$CTL" status | sed -n 's/^daemon=//p')"
"$CTL" daemon stop >/dev/null 2>&1
# Mutation: the 1.0.13 stop_requested (a PID alone) is stopped by the PID-only
# file, otherwise the assertions above would not test the identity at all.
cp "$CELLGUARD_MODDIR/bin/cellguardd" "$WORK/cellguardd.orig"
python3 "$HERE/mutate.py" daemon-stop "$WORK/cellguardd.orig" "$CELLGUARD_MODDIR/bin/cellguardd"
chmod 755 "$CELLGUARD_MODDIR/bin/cellguardd"
reset_env
"$CTL" daemon start >/dev/null
pid=$(sed -n '1p' "$CELLGUARD_STATE/daemon.pid" 2>/dev/null)
printf '%s\n' "$pid" > "$CELLGUARD_STATE/stop"
wait_daemon_gone 15
check "a PID-only request stops the 1.0.13 daemon" "0" "$("$CTL" status | sed -n 's/^daemon=//p')"
cp "$WORK/cellguardd.orig" "$CELLGUARD_MODDIR/bin/cellguardd"
chmod 755 "$CELLGUARD_MODDIR/bin/cellguardd"
"$CTL" daemon stop >/dev/null 2>&1
unset CELLGUARD_INTERVAL

section "T107 - a refused stop leaves no request behind"
reset_env
"$CTL" apply force >/dev/null
"$CTL" daemon start >/dev/null
check "the daemon is running" "1" "$(status_field daemon)"
pid=$(sed -n '1p' "$CELLGUARD_STATE/daemon.pid" 2>/dev/null)
start=$(sed -n '2p' "$CELLGUARD_STATE/daemon.pid" 2>/dev/null)
# A PID file naming the same number with another start time: the PID was reused,
# so the stop must be refused *and* leave nothing that could stop the process
# holding that number now.
printf '%s\n%s\n' "$pid" "$((start + 1))" > "$CELLGUARD_STATE/daemon.pid"
rm -f "$CELLGUARD_STATE/stop"
OUT=$("$CTL" daemon stop 2>&1)
check "a reused PID is refused" "pid_reused" "$(echo "$OUT" | sed -n 's/^ERROR=//p')"
check "no stop request is left" "no" "$([ -e "$CELLGUARD_STATE/stop" ] && echo yes || echo no)"
check "the daemon is untouched" "yes" "$(kill -0 "$pid" 2>/dev/null && echo yes || echo no)"
# Mutation: the 1.0.13 order — the request is written before the identity is
# checked, so a refusal leaves a file naming a process it must not stop.
python3 "$HERE/mutate.py" ctl-stop-order "$CELLGUARD_MODDIR/bin/cellguardctl" "$WORK/ctl.order"
chmod 755 "$WORK/ctl.order"
OUT=$(sh "$WORK/ctl.order" daemon stop 2>&1)
check "the mutant refuses too" "pid_reused" "$(echo "$OUT" | sed -n 's/^ERROR=//p')"
check "the mutant leaves a stop request behind" "yes" "$([ -e "$CELLGUARD_STATE/stop" ] && echo yes || echo no)"
rm -f "$CELLGUARD_STATE/stop"
# A PID file naming a process that is not a daemon at all: nothing is stopped,
# and no request is written for that number either.
printf '%s\n%s\n' "$$" "$(sed 's/^.*) //' "/proc/$$/stat" | cut -d' ' -f20)" > "$CELLGUARD_STATE/daemon.pid"
rm -f "$CELLGUARD_STATE/stop"
OUT=$("$CTL" daemon stop 2>&1)
check "a foreign PID is not a daemon to stop" "0" "$(echo "$OUT" | sed -n 's/^daemon=//p')"
check "no request is written for it" "no" "$([ -e "$CELLGUARD_STATE/stop" ] && echo yes || echo no)"
check "the real daemon is still there" "yes" "$(kill -0 "$pid" 2>/dev/null && echo yes || echo no)"
# Restore the truth and stop it.
printf '%s\n%s\n' "$pid" "$start" > "$CELLGUARD_STATE/daemon.pid"
"$CTL" daemon stop >/dev/null 2>&1
check "no daemon is left" "0" "$(count_daemons)"

section "T108 - a stale request never reaches the next instance"
reset_env
"$CTL" apply force >/dev/null
export CELLGUARD_INTERVAL=1
# A request naming an instance that no longer exists, left before a start.
sleep 0.2 & DEAD=$!
wait $DEAD 2>/dev/null
printf '%s\n%s\n' "$DEAD" "1" > "$CELLGUARD_STATE/stop"
"$CTL" daemon start >/dev/null
check "the new daemon starts with a stale request present" "1" "$(status_field daemon)"
sleep 3
check "and the stale request does not stop it" "1" "$(status_field daemon)"
check "the request is cleared once the instance owns the lock" "no" \
    "$([ -e "$CELLGUARD_STATE/stop" ] && echo yes || echo no)"
# A start during a stop, and a stop during a start: whatever the interleaving,
# the state must stay consistent and never hold two engines.
"$CTL" daemon stop >/dev/null 2>&1
( "$CTL" daemon start >/dev/null 2>&1 ) &
S1=$!
( "$CTL" daemon stop >/dev/null 2>&1 ) &
wait $S1
wait
running=$(count_daemons)
check "never more than one daemon after a stop during a start" "yes" \
    "$([ "$running" -le 1 ] && echo yes || echo no)"
if [ "$running" = 1 ]; then
    p=$(sed -n '1p' "$CELLGUARD_STATE/daemon.pid" 2>/dev/null)
    check "the PID file names the running daemon" "yes" "$(kill -0 "$p" 2>/dev/null && echo yes || echo no)"
    check "the lock names it too" "$p" "$(daemon_lock_owner)"
fi
"$CTL" daemon stop >/dev/null 2>&1
check "a stop after the race leaves nothing running" "0" "$(count_daemons)"
# Two restarts at the same time: the mutex makes them one after the other.
( "$CTL" daemon restart >/dev/null 2>&1 ) &
( "$CTL" daemon restart >/dev/null 2>&1 ) &
wait
check "two restarts leave exactly one daemon" "1" "$(count_daemons)"
check "its lock is the one it claims" "$(sed -n '1p' "$CELLGUARD_STATE/daemon.pid" 2>/dev/null)" "$(daemon_lock_owner)"
"$CTL" daemon stop >/dev/null 2>&1
check "and it stops cleanly" "0" "$(count_daemons)"
unset CELLGUARD_INTERVAL

# ---------------------------------------------------------------------------
# 1.0.15 audit C2: `iptables -S` has no end marker, so a listing that looks valid
# can still be truncated. A dump that ends with COMMIT is the only read that
# proves the whole table was read, and both reads must describe the same table.

section "T109 - completeness is proven by a dump that ends with COMMIT"
reset_env
"$CTL" apply force >/dev/null
"$CTL" panic >/dev/null
android_table "$WORK/c2.list"
save_table "$WORK/c2.save"
W4=$(wrap_ipt ipt-c2-full4 0 "$WORK/c2.list" "$WORK/c2.save")
W6=$(wrap_ipt ipt-c2-full6 0 "$WORK/c2.list" "$WORK/c2.save")
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W4" "$W6")
check "1. IPv4 is clean when the dump ends with COMMIT" "clean" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "2. IPv6 is clean when the dump ends with COMMIT" "clean" "$(echo "$OUT" | grep '^CLEAN_V6=' | cut -d= -f2)"
check "   and the proof succeeds" "0" "$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W4" "$W6" >/dev/null; echo $?)"

# 3. A dump that fails after printing a complete table: the status wins.
W=$(wrap_ipt ipt-c2-nok 0 "$WORK/c2.list" "$WORK/c2.save")
set_save "$W" "cat $WORK/c2.save; exit 7"
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6")
check "3. a failed dump is unverified" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "   its status is named" "save_failed_v4:7" "$(echo "$OUT" | grep '^DETAIL_V4=' | cut -d= -f2)"

# 4. No COMMIT: the dump may have been cut anywhere, so nothing is proven.
grep -v '^COMMIT$' "$WORK/c2.save" > "$WORK/c2.nocommit"
W=$(wrap_ipt ipt-c2-nocommit 0 "$WORK/c2.list" "$WORK/c2.nocommit")
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6")
check "4. a dump without COMMIT is unverified" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "   the missing marker is named" "save_no_commit_v4" "$(echo "$OUT" | grep '^DETAIL_V4=' | cut -d= -f2)"

# 5. Two COMMITs: an ambiguous dump is not a complete one.
cp "$WORK/c2.save" "$WORK/c2.twocommit"
printf 'COMMIT\n' >> "$WORK/c2.twocommit"
W=$(wrap_ipt ipt-c2-twocommit 0 "$WORK/c2.list" "$WORK/c2.twocommit")
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6")
check "5. a duplicated COMMIT is unverified" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "   the duplication is named" "save_commit_duplicate_v4" "$(echo "$OUT" | grep '^DETAIL_V4=' | cut -d= -f2)"

# 6. Another table: the filter table was not the one dumped.
sed '1s/^\*filter$/*nat/' "$WORK/c2.save" > "$WORK/c2.nat"
W=$(wrap_ipt ipt-c2-nat 0 "$WORK/c2.list" "$WORK/c2.nat")
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6")
check "6. another table is unverified" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "   the wrong table is named" "save_table_name:nat_v4" "$(echo "$OUT" | grep '^DETAIL_V4=' | cut -d= -f2)"

# 7. The listing stops after the three built-in policies: syntactically valid,
#    and exactly what the 1.0.15 reader accepted.
printf '%s\n' '-P INPUT ACCEPT' '-P FORWARD ACCEPT' '-P OUTPUT ACCEPT' > "$WORK/c2.policies"
W=$(wrap_ipt ipt-c2-policies 0 "$WORK/c2.policies" "$WORK/c2.save")
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6")
check "7. a listing cut after the policies is unverified" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "   the two reads are compared" "reads_disagree_v4" "$(echo "$OUT" | grep '^DETAIL_V4=' | cut -d= -f2)"
# Mutation: without the listing grammar the comparison still refuses the torn
# listing, and without both the table is called clean — the 1.0.15 reader.
python3 "$HERE/mutate.py" proof-no-grammar "$CELLGUARD_MODDIR/bin/cellguard-proof.sh" \
    "$WORK/proof.mut"
chmod 755 "$WORK/proof.mut"
MUT=$(sh "$WORK/proof.mut" "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6" 2>/dev/null)
check "   without the grammar the comparison still refuses" "unverified" \
    "$(echo "$MUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "   and it says why" "reads_disagree_v4" "$(echo "$MUT" | grep '^DETAIL_V4=' | cut -d= -f2)"
python3 "$HERE/mutate.py" proof-no-reader "$WORK/proof.mut" "$WORK/proof.mut2"
chmod 755 "$WORK/proof.mut2"
MUT=$(sh "$WORK/proof.mut2" "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6" 2>/dev/null |
    grep '^CLEAN_V4=' | cut -d= -f2)
check "   without either a torn listing would be clean" "clean" "$MUT"

# 8. A custom chain nothing references is missing from the listing: the dump
#    still has it, and that is the only way to see the cut.
grep -v -e '^-N bw_INPUT' -e 'bw_INPUT' "$WORK/c2.list" > "$WORK/c2.hidden"
W=$(wrap_ipt ipt-c2-hidden 0 "$WORK/c2.hidden" "$WORK/c2.save")
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6")
check "8. an unreferenced chain missing from the listing is unverified" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "   the disagreement is named" "reads_disagree_v4" "$(echo "$OUT" | grep '^DETAIL_V4=' | cut -d= -f2)"

# 9/10. A rule aimed at a chain the listing never declares is a listing cut short.
grep -v '^-N natctrl_FORCE_DROP' "$WORK/c2.list" > "$WORK/c2.undeclared"
W=$(wrap_ipt ipt-c2-undeclared 0 "$WORK/c2.undeclared" "$WORK/c2.save")
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6")
check "9. a rule for an undeclared chain is unverified" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "   the undeclared chain is named" "listing_undeclared_chain:natctrl_FORCE_DROP_v4" "$(echo "$OUT" | grep '^DETAIL_V4=' | cut -d= -f2)"
cp "$WORK/c2.list" "$WORK/c2.refundeclared"
printf '%s\n' '-A other_module -j DROP' >> "$WORK/c2.refundeclared"
W=$(wrap_ipt ipt-c2-refundeclared 0 "$WORK/c2.refundeclared" "$WORK/c2.save")
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6")
check "10. a rule referencing a chain nobody declared is unverified" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"

# 11. An empty dump: nothing was read, so nothing is proven.
: > "$WORK/c2.emptysave"
W=$(wrap_ipt ipt-c2-emptysave 0 "$WORK/c2.list" "$WORK/c2.emptysave")
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6")
check "11. an empty dump is unverified" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "   the empty dump is named" "save_empty_v4" "$(echo "$OUT" | grep '^DETAIL_V4=' | cut -d= -f2)"

# 12/13/14. No dump tool at all: completeness cannot be proven, so the family is
#           never clean. An unusable tool is not an absent one.
W=$(wrap_ipt ipt-c2-nosave 0 "$WORK/c2.list" "$WORK/c2.save")
rm -f "$W-save"
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6")
check "12. no dump tool is never clean" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "   the missing tool is named" "no_completeness_v4" "$(echo "$OUT" | grep '^DETAIL_V4=' | cut -d= -f2)"
W=$(wrap_ipt ipt-c2-savedenied 0 "$WORK/c2.list" "$WORK/c2.save")
set_save "$W" "exit 4"
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6")
check "13. an inaccessible dump is unverified" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "   its status is kept" "save_failed_v4:4" "$(echo "$OUT" | grep '^DETAIL_V4=' | cut -d= -f2)"
W=$(wrap_ipt ipt-c2-savenoexec 0 "$WORK/c2.list" "$WORK/c2.save")
chmod 644 "$W-save"
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6")
check "14. a non-executable dump tool is never clean" "unverified" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"

# 15/16. Residue that only the dump shows is residue.
sed '/^COMMIT$/d' "$WORK/c2.save" > "$WORK/c2.chain"
printf '%s\n' ':CELLGUARD4_A - [0:0]' '-A CELLGUARD4_A -j RETURN' 'COMMIT' >> "$WORK/c2.chain"
W=$(wrap_ipt ipt-c2-dumpchain 0 "$WORK/c2.list" "$WORK/c2.chain")
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6")
check "15. a CELLGUARD chain only the dump shows is dirty" "dirty" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "   the residue is named" "residue_v4" "$(echo "$OUT" | grep '^DETAIL_V4=' | cut -d= -f2)"
sed '/^COMMIT$/d' "$WORK/c2.save" > "$WORK/c2.dumpjump"
printf '%s\n' ':other_module - [0:0]' '-A OUTPUT -j CELLGUARD4_B' 'COMMIT' >> "$WORK/c2.dumpjump"
W=$(wrap_ipt ipt-c2-dumpjump 0 "$WORK/c2.list" "$WORK/c2.dumpjump")
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6")
check "16. a CELLGUARD jump only the dump shows is dirty" "dirty" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"

# 17. A foreign rule whose comment mentions CELLGUARD is a comment, not residue.
cp "$WORK/c2.list" "$WORK/c2.comment"
printf '%s\n' '-N other_module' \
    '-A other_module -m comment --comment "CELLGUARD was here" -j DROP' >> "$WORK/c2.comment"
sed '/^COMMIT$/d' "$WORK/c2.save" > "$WORK/c2.commentsave"
printf '%s\n' ':other_module - [0:0]' \
    '-A other_module -m comment --comment "CELLGUARD was here" -j DROP' 'COMMIT' >> "$WORK/c2.commentsave"
W=$(wrap_ipt ipt-c2-comment 0 "$WORK/c2.comment" "$WORK/c2.commentsave")
OUT=$(run_proof "$CELLGUARD_MODDIR/bin/cellguardctl" "$W" "$W6")
check "17. a foreign comment mentioning CELLGUARD is not residue" "clean" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"

# 18. netd's, Android's and a VPN's rules are accepted: the proof reads shape,
#     never ownership of the table.
check "18. netd, Android and VPN rules stay clean" "clean" "$(echo "$OUT" | grep '^CLEAN_V6=' | cut -d= -f2)"

# ---------------------------------------------------------------------------
# 1.0.15 audit C6: a daemon is running only when it can be *proven* running. An
# inspection that could not be completed is neither a death nor a success, and a
# lock that could not be released is not a lock that was released.

section "T110 - an unverifiable daemon is never reported as running or stopped"
reset_env
"$CTL" apply force >/dev/null
"$CTL" daemon start >/dev/null
check "a proven daemon is alive" "alive" "$(status_field daemon_state)"
check "and it is reported as running" "1" "$(status_field daemon)"
pid=$(sed -n '1p' "$CELLGUARD_STATE/daemon.pid" 2>/dev/null)
start=$(sed -n '2p' "$CELLGUARD_STATE/daemon.pid" 2>/dev/null)
check "the PID file carries a full identity" "yes" \
    "$([ -n "$pid" ] && [ -n "$start" ] && echo yes || echo no)"

# 1. A PID file that names no process: unknown, not dead and not running.
printf 'not-a-pid\n1\n' > "$CELLGUARD_STATE/daemon.pid"
check "a malformed PID file is unknown" "unknown" "$(status_field daemon_state)"
check "it is not reported as running" "0" "$(status_field daemon)"
check "the uncertainty is a warning" "1" \
    "$(status_field warnings | grep -c 'daemon_unknown')"
OUT=$("$CTL" daemon start 2>&1)
check "start refuses on an unverifiable daemon" "daemon_unverifiable" \
    "$(echo "$OUT" | sed -n 's/^ERROR=//p')"
check "and names the reason" "pid_malformed" "$(echo "$OUT" | sed -n 's/^REASON=//p')"
check "the PID file is kept for the diagnostics" "yes" \
    "$([ -e "$CELLGUARD_STATE/daemon.pid" ] && echo yes || echo no)"
OUT=$("$CTL" daemon stop 2>&1)
check "stop refuses too" "pid_unverifiable" "$(echo "$OUT" | sed -n 's/^ERROR=//p')"
check "with the same reason" "pid_malformed" "$(echo "$OUT" | sed -n 's/^REASON=//p')"
check "and keeps the file it could not read" "yes" \
    "$([ -e "$CELLGUARD_STATE/daemon.pid" ] && echo yes || echo no)"
check "the real daemon was not touched" "yes" "$(kill -0 "$pid" 2>/dev/null && echo yes || echo no)"

# 2. A PID file that names a live daemon but records no start time: the PID may
#    be this instance's, and it may not. Nothing is claimed either way.
printf '%s\n' "$pid" > "$CELLGUARD_STATE/daemon.pid"
check "a PID-only file is unknown" "unknown" "$(status_field daemon_state)"
OUT=$("$CTL" daemon stop 2>&1)
check "stop refuses a PID-only file" "pid_unverifiable" "$(echo "$OUT" | sed -n 's/^ERROR=//p')"
check "the missing start time is named" "starttime_missing" "$(echo "$OUT" | sed -n 's/^REASON=//p')"
check "the daemon is still running" "yes" "$(kill -0 "$pid" 2>/dev/null && echo yes || echo no)"

# 3. A foreign process holding the recorded PID is a dead instance, not a live
#    daemon: the file is stale and the engine says so.
printf '%s\n%s\n' "$$" "$(sed 's/^.*) //' "/proc/$$/stat" | cut -d' ' -f20)" \
    > "$CELLGUARD_STATE/daemon.pid"
check "a foreign PID is a dead instance" "dead" "$(status_field daemon_state)"
check "and not a running daemon" "0" "$(status_field daemon)"

# 4. A broken heartbeat makes the state unknown; the identity still proves the
#    instance, so a stop is still possible and is still a stop.
printf '%s\n%s\n' "$pid" "$start" > "$CELLGUARD_STATE/daemon.pid"
printf 'abc\n' > "$CELLGUARD_STATE/daemon.heartbeat"
check "a malformed heartbeat is unknown" "unknown" "$(status_field daemon_state)"
check "and it is not a running daemon" "0" "$(status_field daemon)"
OUT=$("$CTL" daemon stop 2>&1)
check "stop still stops the proven instance" "ok" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "nothing is left running" "0" "$(count_daemons)"

# 5. A lock that cannot be released is kept, and the failure is recorded. The
#    hook removes the mutex binary while the command holds the lock, which is
#    exactly what a mutex that disappeared under the engine looks like.
reset_env
cp "$(command -v flock)" "$WORK/flock.cg"
chmod 755 "$WORK/flock.cg"
printf '#!/usr/bin/env sh\nrm -f %s\n' "$WORK/flock.cg" > "$WORK/steal-mutex.sh"
chmod 755 "$WORK/steal-mutex.sh"
OUT=$(CELLGUARD_FLOCK="$WORK/flock.cg" FAKE_IPT_HOOK="$WORK/steal-mutex.sh" \
    "$CTL" apply force 2>&1)
check "the command still reports its own result" "ok" \
    "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the lock was kept, not deleted" "yes" \
    "$([ -e "$CELLGUARD_STATE/.lock" ] && echo yes || echo no)"
check "the failed release is recorded" "lock_release_failed:no_mutex" \
    "$(sed -n '1p' "$CELLGUARD_STATE/last_error" 2>/dev/null)"
check "and the status reports it" "lock_release_failed:no_mutex" \
    "$(status_field last_error)"
# The next command finds a lock whose owner is gone and takes it over: a release
# that failed is recoverable, never silently lost.
"$CTL" apply force >/dev/null 2>&1
check "the engine recovers on the next command" "0" "$?"

# ---------------------------------------------------------------------------
section "T111 - the process table is a proof source, or it is not read at all"
reset_env

# A controlled table: CELLGUARD_PROC is the only thing that decides what the
# engine reads, and every case below is a different way for that read to fail.
proc_tree() { # proc_tree <dir> -> an empty, readable table
    rm -rf "$1"
    mkdir -p "$1"
}

# add_proc <tree> <pid> <state> <start> <cmdline>
add_proc() {
    mkdir -p "$1/$2"
    {
        printf '%s (fake) %s ' "$2" "$3"
        i=0
        while [ "$i" -lt 18 ]; do printf '0 '; i=$((i + 1)); done
        printf '%s\n' "$4"
    } > "$1/$2/stat"
    printf '%s\000' "$5" > "$1/$2/cmdline"
    printf 'PATH=/bin\000' > "$1/$2/environ"
}

# status_proc <tree> <key>: one field of a status read against a given table.
status_proc() {
    CELLGUARD_PROC=$1 "$CTL" status 2>/dev/null | grep "^$2=" | head -n 1 | cut -d= -f2-
}

TREE=$WORK/proc.fake
proc_tree "$TREE"

# 1. A readable table that does not list the PID: the process really is gone.
printf '4002\n111\n' > "$CELLGUARD_STATE/daemon.pid"
check "a PID absent from a readable table is dead" "dead" "$(status_proc "$TREE" daemon_state)"
check "and the daemon is not running" "0" "$(status_proc "$TREE" daemon)"

# 2. A table that is not there at all: nothing may be concluded about any PID.
#    The 1.0.16 engine read /proc regardless and answered "dead" here, which is
#    how a start could erase a PID file and run a second daemon.
check "a missing table is unknown, not dead" "unknown" \
    "$(status_proc "$WORK/no-such-proc" daemon_state)"
check "and the reason names the table" "proc_unavailable" \
    "$(status_proc "$WORK/no-such-proc" daemon_reason)"

# 3. A table that is there but cannot be read is the same fact as an absent one.
proc_tree "$WORK/proc.locked"
chmod 000 "$WORK/proc.locked"
check "an unreadable table is unknown, not dead" "unknown" \
    "$(status_proc "$WORK/proc.locked" daemon_state)"
check "and the reason names the table" "proc_unavailable" \
    "$(status_proc "$WORK/proc.locked" daemon_reason)"
chmod 755 "$WORK/proc.locked"

# The 1.0.16 engine, reinjected: the table was /proc whatever the caller said,
# and an unreadable table answered "dead" like an absent one. Both mutations
# make the two checks above red, which is what proves they test anything.
for mut in ctl-ignore-proc-env ctl-no-root-guard; do
    python3 "$HERE/mutate.py" "$mut" "$CELLGUARD_MODDIR/bin/cellguardctl" "$WORK/ctl.$mut"
    chmod 755 "$WORK/ctl.$mut"
    check "the 1.0.16 engine ($mut) calls a missing table dead" "dead" \
        "$(CELLGUARD_PROC="$WORK/no-such-proc" sh "$WORK/ctl.$mut" status 2>/dev/null |
            grep '^daemon_state=' | cut -d= -f2)"
done

# 4. A PID that is present and readable, running something else: a dead instance.
add_proc "$TREE" 4003 S 111 "/system/bin/something-else"
printf '4003\n111\n' > "$CELLGUARD_STATE/daemon.pid"
check "a foreign process is a dead instance" "dead" "$(status_proc "$TREE" daemon_state)"

# 5. Present, but its stat cannot be read.
add_proc "$TREE" 4004 S 111 "cellguardd"
chmod 000 "$TREE/4004/stat"
printf '4004\n111\n' > "$CELLGUARD_STATE/daemon.pid"
check "an unreadable stat is unknown" "unknown" "$(status_proc "$TREE" daemon_state)"
check "and the stat is named" "stat_unreadable" "$(status_proc "$TREE" daemon_reason)"
chmod 644 "$TREE/4004/stat"

# 6. Present and readable, but its command line cannot be read.
add_proc "$TREE" 4005 S 111 "cellguardd"
chmod 000 "$TREE/4005/cmdline"
printf '4005\n111\n' > "$CELLGUARD_STATE/daemon.pid"
check "an unreadable cmdline is unknown" "unknown" "$(status_proc "$TREE" daemon_state)"
check "and the cmdline is named" "cmdline_unreadable" "$(status_proc "$TREE" daemon_reason)"
chmod 644 "$TREE/4005/cmdline"

# 7. The PID was reused: the number is ours, the instance is not.
add_proc "$TREE" 4006 S 999 "cellguardd"
printf '4006\n111\n' > "$CELLGUARD_STATE/daemon.pid"
check "a reused PID is not our daemon" "dead" "$(status_proc "$TREE" daemon_state)"

# 8/9. A PID file that cannot name one instance.
printf 'nonsense\n111\n' > "$CELLGUARD_STATE/daemon.pid"
check "a malformed PID file is unknown" "unknown" "$(status_proc "$TREE" daemon_state)"
check "and says so" "pid_malformed" "$(status_proc "$TREE" daemon_reason)"
add_proc "$TREE" 4007 S 111 "cellguardd"
printf '4007\n' > "$CELLGUARD_STATE/daemon.pid"
check "a PID without a start time is unknown" "unknown" "$(status_proc "$TREE" daemon_state)"
check "and says so" "starttime_missing" "$(status_proc "$TREE" daemon_reason)"

# 10. The same daemon, proven: identity and heartbeat agree.
date +%s > "$CELLGUARD_STATE/daemon.heartbeat"
printf '4007\n111\n' > "$CELLGUARD_STATE/daemon.pid"
check "a proven daemon is alive" "alive" "$(status_proc "$TREE" daemon_state)"
check "and is reported as running" "1" "$(status_proc "$TREE" daemon)"

# 11/12/13. An unprovable state stops everything: no second daemon, no signal,
#          and the file that carries the evidence is kept.
printf '4002\n111\n' > "$CELLGUARD_STATE/daemon.pid"
OUT=$(CELLGUARD_PROC="$WORK/no-such-proc" "$CTL" daemon start 2>&1)
check "start refuses when the table cannot be read" "daemon_unverifiable" \
    "$(echo "$OUT" | sed -n 's/^ERROR=//p')"
check "and names the table" "proc_unavailable" "$(echo "$OUT" | sed -n 's/^REASON=//p')"
check "no second daemon was started" "0" "$(count_daemons)"
check "the PID file is kept" "yes" \
    "$([ -e "$CELLGUARD_STATE/daemon.pid" ] && echo yes || echo no)"
OUT=$(CELLGUARD_PROC="$WORK/no-such-proc" "$CTL" daemon stop 2>&1)
check "stop refuses when the table cannot be read" "pid_unverifiable" \
    "$(echo "$OUT" | sed -n 's/^ERROR=//p')"
check "and names the table" "proc_unavailable" "$(echo "$OUT" | sed -n 's/^REASON=//p')"
check "the PID file is still kept" "yes" \
    "$([ -e "$CELLGUARD_STATE/daemon.pid" ] && echo yes || echo no)"
check "no daemon is running" "0" "$(count_daemons)"

# 14. The real table still answers: the indirection must not change a device.
reset_env
"$CTL" daemon start >/dev/null
check "the real table still proves the daemon" "alive" "$(status_field daemon_state)"
"$CTL" daemon stop >/dev/null
check "and the real table still stops it" "0" "$(count_daemons)"

# ---------------------------------------------------------------------------
section "T112 - the engine and the module agree on their version"
MOD_VERSION=$(sed -n 's/^version=//p' "$CELLGUARD_MODDIR/module.prop" | head -n 1)
check "cellguardctl version is the module version" "$MOD_VERSION" \
    "$("$CTL" version | sed -n 's/^version=//p' | head -n 1)"
check "the status reports the same version" "$MOD_VERSION" "$(status_field version)"
check "and it is 1.0.17" "1.0.17" "$MOD_VERSION"

# ---------------------------------------------------------------------------
section "T113 - a PID file that exists is evidence, even when it names nothing"

reset_env
"$CTL" daemon stop >/dev/null 2>&1

# 1. The only case that proves there is nothing to stop: no file at all.
rm -f "$CELLGUARD_STATE/daemon.pid" "$CELLGUARD_STATE/stop"
OUT=$("$CTL" daemon stop 2>&1); RC=$?
check "no PID file is a normal stop" "0" "$RC"
check "and it reports no daemon" "ok" "$(echo "$OUT" | sed -n 's/^RESULT=//p')"
check "and claims no daemon" "0" "$(echo "$OUT" | sed -n 's/^daemon=//p')"

# 2/3. A file that exists and names nothing is not proof that nothing runs.
#      Zero bytes and a single empty line are the same fact, and both are kept.
for shape in zero empty; do
    case "$shape" in
        zero) : > "$CELLGUARD_STATE/daemon.pid" ;;
        empty) printf '\n' > "$CELLGUARD_STATE/daemon.pid" ;;
    esac
    before=$(cksum < "$CELLGUARD_STATE/daemon.pid")
    check "a $shape PID file is unknown" "unknown" "$(status_field daemon_state)"
    check "and the $shape file is named" "pid_empty" "$(status_field daemon_reason)"
    check "and the $shape file warns" "daemon_unknown" "$(status_field warnings)"
    check "and daemon=1 is not claimed for the $shape file" "0" "$(status_field daemon)"
    OUT=$("$CTL" daemon start 2>&1)
    check "start refuses the $shape file" "daemon_unverifiable" \
        "$(echo "$OUT" | sed -n 's/^ERROR=//p')"
    check "and names the $shape reason" "pid_empty" "$(echo "$OUT" | sed -n 's/^REASON=//p')"
    check "no daemon was started over the $shape file" "0" "$(count_daemons)"
    rm -f "$CELLGUARD_STATE/stop"
    OUT=$("$CTL" daemon stop 2>&1)
    check "stop refuses the $shape file" "pid_unverifiable" \
        "$(echo "$OUT" | sed -n 's/^ERROR=//p')"
    check "and names the $shape reason" "pid_empty" "$(echo "$OUT" | sed -n 's/^REASON=//p')"
    check "the $shape file is kept" "yes" \
        "$([ -e "$CELLGUARD_STATE/daemon.pid" ] && echo yes || echo no)"
    check "the $shape file is unchanged" "$before" "$(cksum < "$CELLGUARD_STATE/daemon.pid")"
    check "no stop request was written for the $shape file" "no" \
        "$([ -e "$CELLGUARD_STATE/stop" ] && echo yes || echo no)"
done

# 4. A malformed PID: the same refusal, with its own reason. The 1.0.16 stop
#    already refused this one; the point here is that it still does.
printf 'nonsense\n111\n' > "$CELLGUARD_STATE/daemon.pid"
before=$(cksum < "$CELLGUARD_STATE/daemon.pid")
check "a malformed PID file is unknown" "unknown" "$(status_field daemon_state)"
check "and says so" "pid_malformed" "$(status_field daemon_reason)"
OUT=$("$CTL" daemon start 2>&1)
check "start refuses the malformed file" "daemon_unverifiable" \
    "$(echo "$OUT" | sed -n 's/^ERROR=//p')"
check "and names the malformed reason" "pid_malformed" "$(echo "$OUT" | sed -n 's/^REASON=//p')"
check "no daemon was started over the malformed file" "0" "$(count_daemons)"
OUT=$("$CTL" daemon stop 2>&1)
check "stop refuses the malformed file" "pid_unverifiable" \
    "$(echo "$OUT" | sed -n 's/^ERROR=//p')"
check "and names the malformed reason" "pid_malformed" "$(echo "$OUT" | sed -n 's/^REASON=//p')"
check "the malformed file is kept" "yes" \
    "$([ -e "$CELLGUARD_STATE/daemon.pid" ] && echo yes || echo no)"
check "the malformed file is unchanged" "$before" "$(cksum < "$CELLGUARD_STATE/daemon.pid")"

# 5. A PID file that exists but cannot be read: same rule, its own reason.
printf '4002\n111\n' > "$CELLGUARD_STATE/daemon.pid"
chmod 000 "$CELLGUARD_STATE/daemon.pid"
check "an unreadable PID file is unknown" "unknown" "$(status_field daemon_state)"
check "and says so" "pidfile_unreadable" "$(status_field daemon_reason)"
OUT=$("$CTL" daemon start 2>&1)
check "start refuses the unreadable file" "daemon_unverifiable" \
    "$(echo "$OUT" | sed -n 's/^ERROR=//p')"
check "and names the unreadable file" "pidfile_unreadable" "$(echo "$OUT" | sed -n 's/^REASON=//p')"
check "no daemon was started over the unreadable file" "0" "$(count_daemons)"
OUT=$("$CTL" daemon stop 2>&1)
check "stop refuses the unreadable file" "pid_unverifiable" \
    "$(echo "$OUT" | sed -n 's/^ERROR=//p')"
check "and names the unreadable file" "pidfile_unreadable" "$(echo "$OUT" | sed -n 's/^REASON=//p')"
check "the unreadable file is kept" "yes" \
    "$([ -e "$CELLGUARD_STATE/daemon.pid" ] && echo yes || echo no)"
chmod 644 "$CELLGUARD_STATE/daemon.pid"

# 6. A file naming a daemon that is really gone is still a stale file: the
#    proven-absent case keeps working, and it is not the empty-file case.
printf '999999\n1\n' > "$CELLGUARD_STATE/daemon.pid"
check "a PID that is gone is dead" "dead" "$(status_field daemon_state)"
OUT=$("$CTL" daemon stop 2>&1)
check "and the stop is a proven no-op" "ok" "$(echo "$OUT" | sed -n 's/^RESULT=//p')"
check "the stale file is erased" "no" \
    "$([ -e "$CELLGUARD_STATE/daemon.pid" ] && echo yes || echo no)"

# The 1.0.16 answers, reinjected: an existing empty file read as "dead", and a
# stop that erased it while announcing success. Each mutant must turn a check
# above red.
for mut in ctl-empty-pid-dead ctl-stop-erases-empty; do
    python3 "$HERE/mutate.py" "$mut" "$CELLGUARD_MODDIR/bin/cellguardctl" "$WORK/ctl.$mut"
    chmod 755 "$WORK/ctl.$mut"
    : > "$CELLGUARD_STATE/daemon.pid"
    if [ "$mut" = "ctl-empty-pid-dead" ]; then
        check "1.0.16 ($mut) calls an empty PID file dead" "dead" \
            "$("$WORK/ctl.$mut" status 2>/dev/null | sed -n 's/^daemon_state=//p')"
    else
        OUT=$("$WORK/ctl.$mut" daemon stop 2>&1)
        check "1.0.16 ($mut) erases the empty file and claims success" "ok" \
            "$(echo "$OUT" | sed -n 's/^RESULT=//p')"
        check "1.0.16 ($mut) leaves no PID file behind" "no" \
            "$([ -e "$CELLGUARD_STATE/daemon.pid" ] && echo yes || echo no)"
    fi
done
rm -f "$CELLGUARD_STATE/daemon.pid" "$CELLGUARD_STATE/stop"

# ---------------------------------------------------------------------------
section "T114 - zero is not a PID"

reset_env
"$CTL" daemon stop >/dev/null 2>&1

# A witness that must survive: nothing may be signalled on the strength of a
# number that names no process.
"$CTL" daemon start >/dev/null 2>&1
"$CTL" daemon stop >/dev/null 2>&1
rm -f "$CELLGUARD_STATE/stop"
sleep 60 &
WITNESS=$!

# 1/2/3. Every spelling of zero: digits, but not a PID. /proc/0 does not exist,
#        so accepting one reads as "dead" — and "dead" erases the file.
for zero in 0 00 0000; do
    printf '%s\n123\n' "$zero" > "$CELLGUARD_STATE/daemon.pid"
    before=$(cksum < "$CELLGUARD_STATE/daemon.pid")
    check "PID $zero is unknown" "unknown" "$(status_field daemon_state)"
    check "PID $zero is malformed" "pid_malformed" "$(status_field daemon_reason)"
    check "PID $zero warns" "daemon_unknown" "$(status_field warnings)"
    check "daemon=1 is not claimed for PID $zero" "0" "$(status_field daemon)"
    OUT=$("$CTL" daemon start 2>&1)
    check "start refuses PID $zero" "daemon_unverifiable" \
        "$(echo "$OUT" | sed -n 's/^ERROR=//p')"
    check "and names PID $zero as malformed" "pid_malformed" \
        "$(echo "$OUT" | sed -n 's/^REASON=//p')"
    check "no daemon was started for PID $zero" "0" "$(count_daemons)"
    rm -f "$CELLGUARD_STATE/stop"
    OUT=$("$CTL" daemon stop 2>&1)
    check "stop refuses PID $zero" "pid_unverifiable" \
        "$(echo "$OUT" | sed -n 's/^ERROR=//p')"
    check "and names PID $zero as malformed" "pid_malformed" \
        "$(echo "$OUT" | sed -n 's/^REASON=//p')"
    check "the PID $zero file is kept" "yes" \
        "$([ -e "$CELLGUARD_STATE/daemon.pid" ] && echo yes || echo no)"
    check "the PID $zero file is unchanged" "$before" \
        "$(cksum < "$CELLGUARD_STATE/daemon.pid")"
    check "no stop request was written for PID $zero" "no" \
        "$([ -e "$CELLGUARD_STATE/stop" ] && echo yes || echo no)"
done
check "the witness process was never signalled" "yes" \
    "$(kill -0 "$WITNESS" 2>/dev/null && echo yes || echo no)"
kill "$WITNESS" 2>/dev/null
wait "$WITNESS" 2>/dev/null

# 4. A positive PID keeps its meaning: absent is dead, not malformed.
printf '999999\n1\n' > "$CELLGUARD_STATE/daemon.pid"
check "a positive PID that is gone is dead" "dead" "$(status_field daemon_state)"
check "and is not called malformed" "" "$(status_field daemon_reason)"
OUT=$("$CTL" daemon stop 2>&1)
check "and the stop is a proven no-op" "ok" "$(echo "$OUT" | sed -n 's/^RESULT=//p')"
check "the stale positive file is erased" "no" \
    "$([ -e "$CELLGUARD_STATE/daemon.pid" ] && echo yes || echo no)"

# 5. A real daemon still starts, is proven, and stops: the rule did not weaken
#    anything it was not about.
"$CTL" daemon start >/dev/null 2>&1
check "a real daemon is still proven" "alive" "$(status_field daemon_state)"
"$CTL" daemon stop >/dev/null 2>&1
check "and is still stopped" "0" "$(count_daemons)"

# The 1.0.16 rule, reinjected: every string of digits was a PID. The mutant must
# answer "dead" for PID 0 and erase the file, which turns the checks above red.
python3 "$HERE/mutate.py" ctl-zero-pid-valid "$CELLGUARD_MODDIR/bin/cellguardctl" "$WORK/ctl.zero"
chmod 755 "$WORK/ctl.zero"
printf '0\n123\n' > "$CELLGUARD_STATE/daemon.pid"
check "1.0.16 (ctl-zero-pid-valid) calls PID 0 dead" "dead" \
    "$("$WORK/ctl.zero" status 2>/dev/null | sed -n 's/^daemon_state=//p')"
OUT=$("$WORK/ctl.zero" daemon stop 2>&1)
check "1.0.16 (ctl-zero-pid-valid) erases the PID 0 file" "ok" \
    "$(echo "$OUT" | sed -n 's/^RESULT=//p')"
check "1.0.16 (ctl-zero-pid-valid) leaves no PID file" "no" \
    "$([ -e "$CELLGUARD_STATE/daemon.pid" ] && echo yes || echo no)"
rm -f "$CELLGUARD_STATE/daemon.pid" "$CELLGUARD_STATE/stop"

# ---------------------------------------------------------------------------
section "T115 - a PID is canonical or it is not a PID"

reset_env
"$CTL" daemon stop >/dev/null 2>&1
rm -f "$CELLGUARD_STATE/stop"

# A table where the canonical process exists: /proc/123 is a live cellguardd.
# The point of the whole section: /proc/000123 does not exist, /proc/123 does.
CANON="$WORK/proc.canon"
proc_tree "$CANON"
add_proc "$CANON" 123 S 111 "cellguardd"

# 1/11. The canonical spelling names that process, and the daemon is proven.
date +%s > "$CELLGUARD_STATE/daemon.heartbeat"
printf '123\n111\n' > "$CELLGUARD_STATE/daemon.pid"
check "the canonical PID is looked up and found" "alive" \
    "$(status_proc "$CANON" daemon_state)"
check "and the daemon is reported running" "1" "$(status_proc "$CANON" daemon)"

# 8. A witness that must survive: a file naming no canonical PID is never a
#    reason to signal anything.
sleep 60 &
WITNESS=$!

# 2/3/4. The same process, spelled with leading zeros. Accepting the spelling
#        would look up /proc/000123, find nothing, and read a live engine as
#        dead — erasing its PID file and letting a second one start.
for spelled in 00123 000123 00000000001; do
    printf '%s\n111\n' "$spelled" > "$CELLGUARD_STATE/daemon.pid"
    before=$(cksum < "$CELLGUARD_STATE/daemon.pid")
    check "$spelled is unknown" "unknown" "$(status_proc "$CANON" daemon_state)"
    check "$spelled is malformed" "pid_malformed" "$(status_proc "$CANON" daemon_reason)"
    check "$spelled warns" "daemon_unknown" "$(status_proc "$CANON" warnings)"
    check "$spelled is never read as a dead daemon" "0" "$(status_proc "$CANON" daemon)"
    OUT=$(CELLGUARD_PROC="$CANON" "$CTL" daemon start 2>&1)
    check "start refuses $spelled" "daemon_unverifiable" \
        "$(echo "$OUT" | sed -n 's/^ERROR=//p')"
    check "and names $spelled as malformed" "pid_malformed" \
        "$(echo "$OUT" | sed -n 's/^REASON=//p')"
    check "no daemon was started for $spelled" "0" "$(count_daemons)"
    rm -f "$CELLGUARD_STATE/stop"
    OUT=$(CELLGUARD_PROC="$CANON" "$CTL" daemon stop 2>&1)
    check "stop refuses $spelled" "pid_unverifiable" \
        "$(echo "$OUT" | sed -n 's/^ERROR=//p')"
    check "and names $spelled as malformed" "pid_malformed" \
        "$(echo "$OUT" | sed -n 's/^REASON=//p')"
    check "the $spelled file is kept" "yes" \
        "$([ -e "$CELLGUARD_STATE/daemon.pid" ] && echo yes || echo no)"
    check "the $spelled file is unchanged" "$before" \
        "$(cksum < "$CELLGUARD_STATE/daemon.pid")"
    check "no stop request was written for $spelled" "no" \
        "$([ -e "$CELLGUARD_STATE/stop" ] && echo yes || echo no)"
done
check "the witness process was never signalled" "yes" \
    "$(kill -0 "$WITNESS" 2>/dev/null && echo yes || echo no)"
kill "$WITNESS" 2>/dev/null
wait "$WITNESS" 2>/dev/null

# 11. A canonical PID still works end to end, on the real table this time: the
#     synthetic tree above is never used to signal a host process.
rm -f "$CELLGUARD_STATE/daemon.pid"
"$CTL" daemon start >/dev/null 2>&1
check "a real canonical daemon is still proven" "alive" "$(status_field daemon_state)"
"$CTL" daemon stop >/dev/null 2>&1
check "and is still stopped" "0" "$(count_daemons)"

# The 1.0.16 rule, reinjected: leading zeros were stripped for the test only.
# Against the same tree, the mutant calls 000123 a dead daemon and erases the
# file — which is exactly what the checks above forbid.
python3 "$HERE/mutate.py" ctl-leading-zero-pid-valid \
    "$CELLGUARD_MODDIR/bin/cellguardctl" "$WORK/ctl.leadzero"
chmod 755 "$WORK/ctl.leadzero"
printf '000123\n111\n' > "$CELLGUARD_STATE/daemon.pid"
check "1.0.16 (ctl-leading-zero-pid-valid) calls 000123 a dead daemon" "dead" \
    "$(CELLGUARD_PROC="$CANON" "$WORK/ctl.leadzero" status 2>/dev/null |
        sed -n 's/^daemon_state=//p')"
OUT=$(CELLGUARD_PROC="$CANON" "$WORK/ctl.leadzero" daemon stop 2>&1)
check "1.0.16 (ctl-leading-zero-pid-valid) erases the file and claims success" "ok" \
    "$(echo "$OUT" | sed -n 's/^RESULT=//p')"
check "1.0.16 (ctl-leading-zero-pid-valid) leaves no PID file" "no" \
    "$([ -e "$CELLGUARD_STATE/daemon.pid" ] && echo yes || echo no)"
rm -f "$CELLGUARD_STATE/daemon.pid" "$CELLGUARD_STATE/stop" "$CELLGUARD_STATE/daemon.heartbeat"

# ---------------------------------------------------------------------------
section "T116 - an unreadable previous chain is never emptied by a rollback"
reset_env
"$CTL" apply force >/dev/null
check "two ipv4 rules before the failure" "2" "$(rules_of 4)"
printf 'CELLGUARD 1\nenabled=1\nmode=reject\nblocked=10123\nblocked=10145\nblocked=10155\n' > "$WORK/cand116.conf"
# The active IPv4 chain cannot be listed, and the IPv6 candidate cannot be built:
# the rollback would have to restore IPv4 from an empty snapshot.
OUT=$(FAKE_FAIL="S:CELLGUARD4_A,A:CELLGUARD6_B" "$CTL" sync "$WORK/cand116.conf")
check "sync reports error" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the error names the unreadable previous state" "snapshot_failed" "$(echo "$OUT" | grep '^ERROR=' | cut -d= -f2)"
check "previous ipv4 rules are still installed" "2" "$(rules_of 4)"
check "previous ipv4 blocking is still effective" "REJECT" "$(sim 10123 rmnet_data0)"
check "previous ipv6 rules are still installed" "2" "$(rules_of 6)"
check "candidate uid is not blocked" "ACCEPT" "$(sim 10155 rmnet_data0)"
check "the configuration was not replaced" "2" "$(grep -c '^blocked=' "$CELLGUARD_STATE/rules.conf")"

# ---------------------------------------------------------------------------
section "T117 - an invalid interface list is refused, never narrowed"
reset_env
"$CTL" apply force >/dev/null
before=$("$IPT" -S CELLGUARD4_A)
OUT=$("$CTL" interfaces "rmnet_data0,bad name" 2>&1)
check "interfaces reports error" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the error names the invalid entry" "bad_interface" "$(echo "$OUT" | grep '^ERROR=' | cut -d= -f2)"
check "the interface list is unchanged" "rmnet_data0" "$(cat "$CELLGUARD_STATE/interfaces.conf")"
check "the rules are unchanged" "$before" "$("$IPT" -S CELLGUARD4_A)"

# ---------------------------------------------------------------------------
section "T118 - a live daemon without a heartbeat keeps its PID file"
reset_env
"$CTL" daemon start >/dev/null 2>&1
i=0
while [ "$(status_field daemon)" != "1" ] && [ "$i" -lt 150 ]; do i=$((i + 1)); sleep 0.1; done
check "the daemon is running" "1" "$(status_field daemon)"
dpid=$(sed -n '1p' "$CELLGUARD_STATE/daemon.pid" 2>/dev/null)
rm -f "$CELLGUARD_STATE/daemon.heartbeat"
OUT=$("$CTL" daemon start 2>&1)
check "start refuses an unverifiable instance" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the reason names the missing heartbeat" "heartbeat_missing" "$(echo "$OUT" | grep '^REASON=' | cut -d= -f2)"
check "the PID file still names the live daemon" "$dpid" "$(sed -n '1p' "$CELLGUARD_STATE/daemon.pid" 2>/dev/null)"
check "only one daemon runs" "1" "$(count_daemons)"
"$CTL" daemon stop >/dev/null 2>&1 || kill "$dpid" 2>/dev/null
wait_daemon_gone 15
rm -f "$CELLGUARD_STATE/stop"

# ---------------------------------------------------------------------------
section "T119 - panic without a configuration still leaves a disabled file"
reset_env
"$CTL" apply force >/dev/null
rm -f "$CELLGUARD_STATE/rules.conf"
OUT=$("$CTL" panic 2>&1)
check "panic reports ok" "ok" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the disabled configuration was created" "1" "$(grep -c '^enabled=0' "$CELLGUARD_STATE/rules.conf" 2>/dev/null || echo 0)"
check "no ipv4 rules remain" "0" "$(rules_of 4)"
check "no ipv6 rules remain" "0" "$(rules_of 6)"
ST=$("$CTL" status)
check "the status is complete" "ok" "$(echo "$ST" | grep '^END=' | cut -d= -f2)"
check "the status reports no configuration error" "" "$(echo "$ST" | grep '^config_error=' | cut -d= -f2)"

# ---------------------------------------------------------------------------
section "T120 - a foreign jump is dirty, not an unreadable reply"
reset_env
"$CTL" apply force >/dev/null
"$CTL" panic >/dev/null
# The engine reports a jump from a chain it does not own into a CELLGUARD chain.
# The record is part of the protocol (F|) and must be read, not rejected as an
# unknown line: a residue that is visible is dirty, not unverified.
PC=$(proof_ctl "sed -e 's/^foreign_jumps_v4=0/foreign_jumps_v4=1/' -e 's/^E|4|0\$/E|4|1/' -e '/^E|4|/i F|4|fw_OUTPUT|CELLGUARD4_A|1|jump|0'")
OUT=$(run_proof "$PC")
check "a foreign jump is dirty" "dirty" "$(echo "$OUT" | grep '^CLEAN_V4=' | cut -d= -f2)"
check "the residue is named" "residue_v4" "$(echo "$OUT" | grep '^DETAIL_V4=' | cut -d= -f2)"
"$CTL" daemon stop >/dev/null 2>&1

# ---------------------------------------------------------------------------
section "T121 - a rollback without a validated configuration proves the cleanup"
reset_env
"$CTL" apply force >/dev/null
# A residue the engine does not own: remove_family leaves it, and the rollback
# must not claim a cleanup it did not prove.
"$IPT" -N CELLGUARD4_C
"$IPT" -A CELLGUARD4_C -m owner --uid-owner 10199 -o rmnet_data0 -j REJECT
rm -f "$CELLGUARD_STATE/rules.conf"
printf 'CELLGUARD 1\nenabled=1\nmode=reject\nblocked=10123\nblocked=10145\nblocked=10155\n' > "$WORK/cand121.conf"
OUT=$(FAKE_FAIL="A:CELLGUARD6_B" "$CTL" sync "$WORK/cand121.conf")
check "sync reports error" "error" "$(echo "$OUT" | grep '^RESULT=' | cut -d= -f2)"
check "the rollback is not claimed" "failed" "$(echo "$OUT" | grep '^ROLLBACK=' | cut -d= -f2)"
check "the residue that could not be removed is still visible" "1" "$("$IPT" -S CELLGUARD4_C | grep -c '^-A')"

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
