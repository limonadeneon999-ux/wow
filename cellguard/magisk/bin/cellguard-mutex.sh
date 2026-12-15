# shellcheck shell=sh
# A mutex for the engine's lifecycle operations, shared by cellguardctl and
# cellguardd.
#
# The engine's lock is a *file* naming its owner (PID + process start time), and
# a dead owner's lock has to be broken by a newcomer. Breaking it is a sequence
# of steps (read the identity, decide it is dead, rename it aside, claim), and a
# sequence is not atomic: two instances can read the same stale identity, and the
# slower one can then move aside a lock the faster one has just claimed.
#
# Every one of those sequences therefore runs under this mutex, which must be a
# real mutual exclusion — not a file whose staleness is guessed:
#
#   flock  the kernel releases it when the holder dies, so a mutex can never be
#          left behind by a crash. Its availability is *proven* before use: a
#          second lock on the same file must fail while the first is held.
#
# Without flock there is no mechanism whose staleness can be decided safely, so
# no lock is ever taken over: the caller is told the engine is busy and the
# recovery stays manual. A blocked but honest recovery beats a lock deleted
# under a live instance.

CG_MUTEX_DEPTH=${CG_MUTEX_DEPTH:-0}
CG_MUTEX_PATH=""
CG_MUTEX_ERROR=""
CG_MUTEX_WAIT=20

# The answer is a *command*, not a path: on Android flock usually exists only as
# a busybox applet, and `$MAGISKBIN` is not always on the PATH `su` hands over.
cg_mutex_bin() {
    if [ -n "${CELLGUARD_FLOCK:-}" ]; then
        printf '%s\n' "$CELLGUARD_FLOCK"
        return 0
    fi
    if command -v flock >/dev/null 2>&1; then
        command -v flock
        return 0
    fi
    for bb in "${MAGISKBIN:-/data/adb/magisk}/busybox" /data/adb/magisk/busybox \
              /system/bin/busybox /system/xbin/busybox; do
        [ -x "$bb" ] || continue
        # The applet must exist, not just the binary. The fd form runs no command,
        # so the probe does not depend on the PATH that is being questioned.
        probe="${STATE:-${TMPDIR:-/tmp}}/.cg-flock.$$"
        ( exec 6>>"$probe" 2>/dev/null; "$bb" flock -x -n 6 >/dev/null 2>&1 )
        rc=$?
        rm -f "$probe" 2>/dev/null
        [ "$rc" = 0 ] || continue
        printf '%s flock\n' "$bb"
        return 0
    done
    return 1
}

# A binary on PATH is not a working mutex. This proves, in this environment, that
# a second lock on the same file fails while the first is held.
cg_mutex_usable() { # cg_mutex_usable <dir>
    f=$(cg_mutex_bin) || return 1
    [ -n "$f" ] || return 1
    p="$1/.mutex.probe.$$"
    rm -f "$p" 2>/dev/null
    (
        exec 8>>"$p" 2>/dev/null || exit 1
        # shellcheck disable=SC2086 # $f may be "busybox flock"
        $f -x -n 8 2>/dev/null || exit 2
        # A different open description of the same file must not get the lock.
        ( exec 7>>"$p" 2>/dev/null; $f -x -n 7 2>/dev/null ) && exit 3
        exit 0
    ) 2>/dev/null
    rc=$?
    rm -f "$p" 2>/dev/null
    [ "$rc" = 0 ]
}

cg_mutex_acquire() { # cg_mutex_acquire <dir> [wait-seconds]
    CG_MUTEX_DEPTH=$((CG_MUTEX_DEPTH + 1))
    if [ "$CG_MUTEX_DEPTH" -gt 1 ]; then
        return 0
    fi
    dir=$1
    wait=${2:-$CG_MUTEX_WAIT}
    CG_MUTEX_PATH="$dir/.mutex"
    if ! cg_mutex_usable "$dir"; then
        # No proven mechanism: mutual exclusion cannot be claimed at all.
        CG_MUTEX_DEPTH=0
        CG_MUTEX_ERROR=no_mutex
        return 1
    fi
    f=$(cg_mutex_bin)
    # Writability is proven first: a failed `exec` redirection terminates the
    # shell, and redirecting stderr there would silence the rest of the command.
    if ! : >>"$CG_MUTEX_PATH" 2>/dev/null; then
        CG_MUTEX_DEPTH=0
        CG_MUTEX_ERROR=mutex_unopenable
        return 1
    fi
    exec 9>>"$CG_MUTEX_PATH"
    # shellcheck disable=SC2086 # $f may be "busybox flock"
    if ! $f -x -w "$wait" 9 2>/dev/null; then
        exec 9>&- 2>/dev/null
        CG_MUTEX_DEPTH=0
        CG_MUTEX_ERROR=mutex_busy
        return 1
    fi
    # Read by the caller (and by cellguardctl's lock_error), not in this file.
    # shellcheck disable=SC2034
    CG_MUTEX_ERROR=""
    return 0
}

cg_mutex_release() {
    [ "$CG_MUTEX_DEPTH" -gt 0 ] || return 0
    CG_MUTEX_DEPTH=$((CG_MUTEX_DEPTH - 1))
    if [ "$CG_MUTEX_DEPTH" -eq 0 ]; then
        exec 9>&- 2>/dev/null
    fi
    return 0
}
