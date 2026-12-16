#!/usr/bin/env python3
"""Reproduce the code the 1.0.13 audit found, by controlled mutation.

A test that only shows the current code passing proves nothing about the defect
it is named for. Each mutation below is the pre-fix code, copied as it was, so
the test can show the defect is real and that the fix is what closes it.

    mutate.py daemon-stop <src> <dest>      stop_requested() keyed on the PID
    mutate.py ctl-stop-order <src> <dest>   stop file written before the identity
"""
import re
import sys

# 1.0.13 cellguardd: a stop request matched on the PID alone, and any file whose
# first line was not a number was read as "stop, whoever you are".
DAEMON_STOP_1013 = """stop_requested() {
    [ -f "$STOPFILE" ] || return 1
    t=$(sed -n '1p' "$STOPFILE" 2>/dev/null)
    case "$t" in
        ''|*[!0-9]*) return 0 ;;
    esac
    [ "$t" = "$$" ]
}
"""

# 1.0.13 cellguardctl: the request was written before the identity of the process
# was checked, so a refusal could leave a file naming a process it must not stop.
CTL_ORDER_1013 = """            case "$pid" in
                ''|*[!0-9]*) : ;;
                *) printf '%s\\n%s\\n' "$pid" "$want" > "$STATE/stop" 2>/dev/null ;;
            esac
"""


def daemon_stop(src, dest):
    text = open(src).read()
    pattern = re.compile(r"stop_requested\(\) \{.*?\n\}\n", re.S)
    mutated, count = pattern.subn(DAEMON_STOP_1013, text, count=1)
    if count != 1:
        sys.exit("stop_requested not found in %s" % src)
    open(dest, "w").write(mutated)


def ctl_stop_order(src, dest):
    text = open(src).read()
    anchor = '            pid_state "$pid" >/dev/null; pstate=$PID_STATE\n'
    if text.count(anchor) != 1:
        sys.exit("stop validation not found in %s" % src)
    open(dest, "w").write(text.replace(anchor, CTL_ORDER_1013 + anchor, 1))


def proof_no_grammar(src, dest):
    """The listing grammar removed: the dump comparison is the only defence left."""
    text = open(src).read()
    anchor = '    [ "$why" = "ok" ] || { DETAIL="listing_'
    if text.count(anchor) != 1:
        sys.exit("listing grammar not found in %s" % src)
    open(dest, "w").write(text.replace(anchor, '    true || { DETAIL="listing_', 1))


def proof_no_reader(src, dest):
    """The two reads no longer compared: with the grammar also gone, this is the
    1.0.15 reader that accepted a torn listing."""
    text = open(src).read()
    anchor = '    if [ "$(canon_listing "$listing")" != "$(canon_dump "$dump")" ]; then\n'
    if text.count(anchor) != 1:
        sys.exit("read comparison not found in %s" % src)
    open(dest, "w").write(text.replace(anchor, "    if false; then\n", 1))


def main():
    if len(sys.argv) != 4:
        sys.exit(__doc__)
    action, src, dest = sys.argv[1], sys.argv[2], sys.argv[3]
    if action == "daemon-stop":
        daemon_stop(src, dest)
    elif action == "ctl-stop-order":
        ctl_stop_order(src, dest)
    elif action == "proof-no-grammar":
        proof_no_grammar(src, dest)
    elif action == "proof-no-reader":
        proof_no_reader(src, dest)
    else:
        sys.exit("unknown mutation: %s" % action)


if __name__ == "__main__":
    main()
