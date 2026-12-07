#!/system/bin/sh
# Magisk uninstall hook: leave the device exactly as it was before install.
MODDIR=${CELLGUARD_MODDIR:-${0%/*}}
STATE=${CELLGUARD_STATE:-/data/adb/cellguard}
IPT4=${CELLGUARD_IPT4:-iptables}
IPT6=${CELLGUARD_IPT6:-ip6tables}

"$MODDIR/bin/cellguardctl" panic >/dev/null 2>&1
"$MODDIR/bin/cellguardctl" daemon stop >/dev/null 2>&1
sleep 1

# Remove any residual CELLGUARD chain without touching anything else.
for pair in "$IPT4:4" "$IPT6:6"; do
    ipt=${pair%%:*}
    fam=${pair##*:}
    for ch in "CELLGUARD${fam}_A" "CELLGUARD${fam}_B"; do
        while $ipt -C OUTPUT -j "$ch" >/dev/null 2>&1; do
            $ipt -D OUTPUT -j "$ch" >/dev/null 2>&1 || break
        done
        $ipt -F "$ch" >/dev/null 2>&1
        $ipt -X "$ch" >/dev/null 2>&1
    done
done

rm -rf "$STATE"
