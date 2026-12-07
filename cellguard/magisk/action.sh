#!/system/bin/sh
# Magisk action button: instant emergency recovery.
MODDIR=${0%/*}
"$MODDIR/bin/cellguardctl" panic >/dev/null 2>&1
ui_print "CELLGUARD: protection disabled, all CELLGUARD rules removed"
ui_print "Network access restored. Re-enable from the app."
