#!/system/bin/sh
# Magisk action button: instant emergency recovery.
#
# The message printed here is a claim about the kernel, so it is only printed
# once the engine has answered completely AND the kernel has been read again by
# an independent proof: both families listed, no CELLGUARD chain, no direct or
# indirect jump to one, no unparsed rule, counters at zero. A family that cannot
# be read (no backend, unreadable table, partial reply) is never "clean": the
# cleanup is reported as unverified instead of "everything is fine".
MODDIR=${CELLGUARD_MODDIR:-${0%/*}}
CTL="$MODDIR/bin/cellguardctl"
PROOF="$MODDIR/bin/cellguard-proof.sh"
IPT4=${CELLGUARD_IPT4:-iptables}
IPT6=${CELLGUARD_IPT6:-ip6tables}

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
PANIC_RC=$?
RES=$(key_of RESULT "$OUT")
ERR=$(key_of ERROR "$OUT")

# The panic reply is a claim too: it must be complete and carry no error.
PANIC_OK=0
if [ "$PANIC_RC" -eq 0 ] && [ "$RES" = "ok" ] && [ -z "$ERR" ] &&
    [ "$(key_of END "$OUT")" = "ok" ]; then
    PANIC_OK=1
fi

# Independent confirmation. The panic reply alone is never enough.
if [ -x "$PROOF" ]; then
    PROOF_OUT=$(sh "$PROOF" "$CTL" "$IPT4" "$IPT6" 2>/dev/null)
    PROOF_RC=$?
else
    PROOF_OUT=""
    PROOF_RC=1
fi
V4=$(key_of CLEAN_V4 "$PROOF_OUT")
V6=$(key_of CLEAN_V6 "$PROOF_OUT")

echo "PANIC_RESULT=$RES"
echo "PANIC_OK=$PANIC_OK"
echo "CLEAN_V4=$V4"
echo "CLEAN_V6=$V6"
[ -n "$ERR" ] && echo "ERROR=$ERR"

if [ "$PANIC_OK" = "1" ] && [ "$PROOF_RC" -eq 0 ] &&
    [ "$V4" = "clean" ] && [ "$V6" = "clean" ]; then
    echo "RESULT=ok"
    ui_print "CELLGUARD: protection disabled — both families verified clean."
    ui_print "Network access restored. Re-enable from the app."
    exit 0
fi

echo "RESULT=error"
ui_print "CELLGUARD: cleanup NOT fully verified (ipv4=${V4:-?} ipv6=${V6:-?}${ERR:+ reason=$ERR})."
ui_print "Some CELLGUARD rules may still be installed. Open the app, then"
ui_print "Diagnostics, to see what is left. Nothing else was touched."
exit 1
