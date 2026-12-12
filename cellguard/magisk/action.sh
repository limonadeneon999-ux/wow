#!/system/bin/sh
# Magisk action button: instant emergency recovery.
#
# The message shown here is a claim about the kernel, so it is only printed once
# the engine has proven that both families are clean. A partial cleanup is
# reported as partial, with the reason, instead of "everything is fine".
MODDIR=${CELLGUARD_MODDIR:-${0%/*}}
CTL="$MODDIR/bin/cellguardctl"

# Magisk provides ui_print; when the script is run from a terminal, echo is the
# honest equivalent.
if ! command -v ui_print >/dev/null 2>&1; then
    ui_print() { printf '%s\n' "$*"; }
fi

key_of() { printf '%s\n' "$2" | grep "^$1=" | head -n 1 | cut -d= -f2-; }

if [ ! -x "$CTL" ]; then
    echo "RESULT=error"
    echo "ERROR=no_engine"
    ui_print "CELLGUARD: engine not found — no rule was touched."
    exit 1
fi

OUT=$("$CTL" panic 2>/dev/null)
RES=$(key_of RESULT "$OUT")
ERR=$(key_of ERROR "$OUT")

# Independent confirmation: the kernel is read again after the cleanup. The
# panic reply alone is not enough to print a success message.
ST=$("$CTL" status 2>/dev/null)
V4=0
V6=0
if [ "$(key_of END "$ST")" = "ok" ] &&
   [ "$(key_of rules_v4 "$ST")" = "0" ] && [ "$(key_of jump_v4 "$ST")" = "0" ]; then
    V4=1
fi
if [ "$(key_of END "$ST")" = "ok" ] &&
   [ "$(key_of rules_v6 "$ST")" = "0" ] && [ "$(key_of jump_v6 "$ST")" = "0" ]; then
    V6=1
fi

echo "RESULT=$RES"
echo "CLEAN_V4=$V4"
echo "CLEAN_V6=$V6"
[ -n "$ERR" ] && echo "ERROR=$ERR"

if [ "$RES" = "ok" ] && [ "$V4" = "1" ] && [ "$V6" = "1" ]; then
    ui_print "CELLGUARD: protection disabled — both families verified clean."
    ui_print "Network access restored. Re-enable from the app."
    exit 0
fi

ui_print "CELLGUARD: cleanup NOT fully verified (ipv4=${V4:-?} ipv6=${V6:-?}${ERR:+ reason=$ERR})."
ui_print "Some CELLGUARD rules may still be installed. Open the app, then"
ui_print "Diagnostics, to see what is left. Nothing else was touched."
exit 1
