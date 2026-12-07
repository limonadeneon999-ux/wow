#!/system/bin/sh
# Magisk late_start service: restore the engine after every boot.
MODDIR=${0%/*}

# Wait for Android to finish booting so the cellular interfaces exist.
i=0
while [ "$(getprop sys.boot_completed 2>/dev/null)" != "1" ] && [ "$i" -lt 150 ]; do
    sleep 2
    i=$((i + 1))
done

mkdir -p /data/adb/cellguard
chmod 700 /data/adb/cellguard

# Give the radio a moment to bring up the data interface.
sleep 8

"$MODDIR/bin/cellguardctl" daemon start >> /data/adb/cellguard/boot.log 2>&1
"$MODDIR/bin/cellguardctl" apply force >> /data/adb/cellguard/boot.log 2>&1
