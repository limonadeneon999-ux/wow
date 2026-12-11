#!/system/bin/sh
# Magisk installer for the CELLGUARD engine.
# Read by the Magisk installer, not by this script.
# shellcheck disable=SC2034
SKIPUNZIP=0

ui_print " "
ui_print "  CELLGUARD - cellular firewall engine"
ui_print "  version $(grep '^version=' "$MODPATH/module.prop" | cut -d= -f2)"
ui_print " "

set_perm_recursive "$MODPATH" 0 0 0755 0644
set_perm_recursive "$MODPATH/bin" 0 0 0755 0755
set_perm "$MODPATH/service.sh" 0 0 0755
set_perm "$MODPATH/post-fs-data.sh" 0 0 0755
set_perm "$MODPATH/uninstall.sh" 0 0 0755
set_perm "$MODPATH/action.sh" 0 0 0755

mkdir -p /data/adb/cellguard
chmod 700 /data/adb/cellguard

if [ ! -f /data/adb/cellguard/rules.conf ]; then
    printf 'CELLGUARD 1\nenabled=0\nmode=reject\n' > /data/adb/cellguard/rules.conf
    chmod 600 /data/adb/cellguard/rules.conf
fi

ui_print "- Engine files installed"
ui_print "- Open the CELLGUARD app to configure rules"
ui_print "- Rules are applied at boot and repaired automatically"
ui_print " "
