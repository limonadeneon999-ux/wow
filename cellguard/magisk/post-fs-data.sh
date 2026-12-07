#!/system/bin/sh
# Runs early at boot: prepare the private state directory.
mkdir -p /data/adb/cellguard
chmod 700 /data/adb/cellguard
