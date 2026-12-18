#!/usr/bin/env python3
"""Reproduce the code the 1.0.13 audit found, by controlled mutation.

A test that only shows the current code passing proves nothing about the defect
it is named for. Each mutation below is the pre-fix code, copied as it was, so
the test can show the defect is real and that the fix is what closes it.

    mutate.py daemon-stop <src> <dest>      stop_requested() keyed on the PID
    mutate.py ctl-stop-order <src> <dest>   stop file written before the identity
    mutate.py ctl-ignore-proc-env <src> <dest>  the process table is always /proc
    mutate.py ctl-no-root-guard <src> <dest>    an unreadable table answers "dead"
    mutate.py ctl-empty-pid-dead <src> <dest>   an empty PID file is "dead"
    mutate.py ctl-stop-erases-empty <src> <dest>  a stop erases an empty PID file
    mutate.py ctl-zero-pid-valid <src> <dest>   "0" is accepted as a PID
    mutate.py ctl-leading-zero-pid-valid <src> <dest>  "000123" is accepted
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


def ctl_ignore_proc_env(src, dest):
    """1.0.16: the table was /proc, whatever the caller said. A test that points
    the engine at a controlled tree proves nothing about this code."""
    text = open(src).read()
    anchor = 'PROC=${CELLGUARD_PROC:-/proc}\n'
    if text.count(anchor) != 1:
        sys.exit("PROC assignment not found in %s" % src)
    open(dest, "w").write(text.replace(anchor, "PROC=/proc\n", 1))


def ctl_no_root_guard(src, dest):
    """1.0.16: the root of the table was never checked, so an unreadable /proc
    made every PID look absent — and "absent" is what erases a PID file."""
    text = open(src).read()
    guard = """    # A table that cannot be read says nothing about any PID: answering "dead"
    # here would let a start erase a PID file and run a second daemon.
    if ! proc_root_ok; then
        PID_REASON="proc_unavailable"
        PID_STATE=unknown; printf 'unknown\\n'
        return 0
    fi
"""
    if text.count(guard) != 1:
        sys.exit("root guard not found in %s" % src)
    open(dest, "w").write(text.replace(guard, "", 1))


def ctl_empty_pid_dead(src, dest):
    """1.0.16: a PID file that exists and names nothing was read as "dead", so a
    start erased it and a second daemon could run over the first one."""
    text = open(src).read()
    anchor = "        '') DAEMON_REASON=\"pid_empty\"; DAEMON_STATE=unknown; printf 'unknown\\n'; return 0 ;;\n"
    if text.count(anchor) != 1:
        sys.exit("empty PID branch not found in %s" % src)
    open(dest, "w").write(
        text.replace(anchor, "        '') DAEMON_STATE=dead; printf 'dead\\n'; return 0 ;;\n", 1)
    )


def ctl_stop_erases_empty(src, dest):
    """1.0.16: a stop removed an existing PID file whose first line was empty and
    announced success, erasing the only evidence that a daemon might be running."""
    text = open(src).read()
    anchor = """                '')
                    # The file exists and names no instance: the daemon is not
                    # provably absent, so nothing is signalled, nothing is
                    # written, and the file is kept exactly as it is.
                    lock_release
                    echo "RESULT=error"; echo "ERROR=pid_unverifiable"
                    echo "REASON=pid_empty"
                    return 1
                    ;;
"""
    if text.count(anchor) != 1:
        sys.exit("empty-stop branch not found in %s" % src)
    open(dest, "w").write(text.replace(anchor, """                '')
                    # 1.0.16: nothing to stop, so the file is erased.
                    rm -f "$PIDFILE" 2>/dev/null
                    lock_release
                    echo "RESULT=ok"; echo "daemon=0"
                    return 0
                    ;;
""", 1))


def ctl_zero_pid_valid(src, dest):
    """1.0.16: every string of digits was a PID, so "0" was looked up as
    /proc/0, found absent, and read as a stopped daemon — which erases the file
    and lets a second engine start over the first one."""
    text = open(src).read()
    anchor = """    case "${1:-}" in
        [1-9]|[1-9][0-9]|[1-9][0-9][0-9]|[1-9][0-9][0-9][0-9]|\\
        [1-9][0-9][0-9][0-9][0-9]|[1-9][0-9][0-9][0-9][0-9][0-9]|\\
        [1-9][0-9][0-9][0-9][0-9][0-9][0-9]) ;;
        *) return 1 ;;
    esac
    [ "$1" -le 4194304 ]
"""
    if text.count(anchor) != 1:
        sys.exit("canonical PID rule not found in %s" % src)
    # Digits were enough: no positivity, no canonical spelling.
    open(dest, "w").write(
        text.replace(anchor, "    case \"${1:-}\" in ''|*[!0-9]*) return 1 ;; esac\n", 1)
    )


def ctl_leading_zero_pid_valid(src, dest):
    """1.0.16: leading zeros were stripped for the *test* only. "000123" passed
    as a PID, callers then looked up /proc/000123, found nothing, and read the
    daemon as dead — while /proc/123 was there all along."""
    text = open(src).read()
    anchor = """    case "${1:-}" in
        [1-9]|[1-9][0-9]|[1-9][0-9][0-9]|[1-9][0-9][0-9][0-9]|\\
        [1-9][0-9][0-9][0-9][0-9]|[1-9][0-9][0-9][0-9][0-9][0-9]|\\
        [1-9][0-9][0-9][0-9][0-9][0-9][0-9]) ;;
        *) return 1 ;;
    esac
    [ "$1" -le 4194304 ]
"""
    if text.count(anchor) != 1:
        sys.exit("canonical PID rule not found in %s" % src)
    open(dest, "w").write(text.replace(anchor, """    case "${1:-}" in ''|*[!0-9]*) return 1 ;; esac
    rest=${1#"${1%%[!0]*}"}
    [ -n "$rest" ] && [ "${#rest}" -le 10 ]
""", 1))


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
    elif action == "ctl-ignore-proc-env":
        ctl_ignore_proc_env(src, dest)
    elif action == "ctl-no-root-guard":
        ctl_no_root_guard(src, dest)
    elif action == "ctl-empty-pid-dead":
        ctl_empty_pid_dead(src, dest)
    elif action == "ctl-stop-erases-empty":
        ctl_stop_erases_empty(src, dest)
    elif action == "ctl-zero-pid-valid":
        ctl_zero_pid_valid(src, dest)
    elif action == "ctl-leading-zero-pid-valid":
        ctl_leading_zero_pid_valid(src, dest)
    else:
        sys.exit("unknown mutation: %s" % action)


if __name__ == "__main__":
    main()
