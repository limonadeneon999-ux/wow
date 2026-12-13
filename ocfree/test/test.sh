#!/usr/bin/env bash
# Test suite for ocfree. Runs offline: no API calls, no OpenCode install needed.
# shellcheck disable=SC2016
set -uo pipefail

ROOT=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
OCFREE="$ROOT/bin/ocfree"
TMP=$(mktemp -d "${TMPDIR:-/tmp}/ocfree-test.XXXXXX")
trap 'rm -rf "$TMP"' EXIT

pass=0 fail=0
ok()   { pass=$((pass + 1)); printf '  ok   %s\n' "$1"; }
bad()  { fail=$((fail + 1)); printf '  FAIL %s\n' "$1"; [ -n "${2:-}" ] && printf '       %s\n' "$2"; }
check() { local name=$1; shift; if "$@" >/dev/null 2>&1; then ok "$name"; else bad "$name"; fi; }

cat > "$TMP/models.json" <<'JSON'
{
  "opencode": {
    "models": {
      "free-big-1m":      {"name": "Free Big",      "cost": {"input": 0, "output": 0}, "limit": {"context": 1000000}, "tool_call": true},
      "free-tools-200k":  {"name": "Free Tools",    "cost": {"input": 0, "output": 0}, "limit": {"context": 200000},  "tool_call": true},
      "free-no-tools":    {"name": "Free Chat",     "cost": {"input": 0, "output": 0}, "limit": {"context": 300000},  "tool_call": false},
      "paid-model":       {"name": "Paid",          "cost": {"input": 1, "output": 3}, "limit": {"context": 400000},  "tool_call": true},
      "half-free":        {"name": "Half",          "cost": {"input": 0, "output": 2}, "limit": {"context": 400000},  "tool_call": true}
    }
  }
}
JSON

export OCFREE_MODELS_JSON="$TMP/models.json"
export PATH="$TMP/bin:$PATH"
mkdir -p "$TMP/bin"

cat > "$TMP/bin/opencode" <<'SH'
#!/usr/bin/env bash
model=""; prompt=""
while [ $# -gt 0 ]; do
  case "$1" in
    -m) model=$2; shift 2 ;;
    run) shift ;;
    *) prompt=$1; shift ;;
  esac
done
printf '%s\n' "$model" >> "$CALLS"
if [ -n "${FAKE_LOG_MSG:-}" ]; then
  d="${XDG_DATA_HOME:-$HOME/.local/share}/opencode/log"
  mkdir -p "$d" && printf '%s\n' "$FAKE_LOG_MSG" >> "$d/opencode.log"
fi
for bad in ${FAKE_FAIL_MODELS:-}; do
  if [ "$bad" = "$model" ]; then
    printf '%s\n' "${FAKE_MSG:-"429 rate limit: you have used today's free messages"}"
    exit "${FAKE_CODE:-1}"
  fi
done
printf 'OK from %s\n' "$model"
exit 0
SH
chmod +x "$TMP/bin/opencode"

fresh_home() {
  export HOME="$TMP/home.$$.$RANDOM"
  export XDG_STATE_HOME="$HOME/.local/state"
  export XDG_CACHE_HOME="$HOME/.cache"
  export CALLS="$HOME/calls.log"
  mkdir -p "$HOME"
  : > "$CALLS"
}

echo "== syntax"
for f in "$OCFREE" "$ROOT/install.sh"; do
  if bash -n "$f" 2>/dev/null; then ok "bash -n $(basename "$f")"; else bad "bash -n $f"; fi
done

echo "== models"
fresh_home
out=$("$OCFREE" models 2>&1)
check "lists free models only" bash -c '! grep -q "paid-model\|half-free" <<<"$1"' _ "$out"
check "excludes half-free model" bash -c '! grep -q "half-free" <<<"$1"' _ "$out"
first=$(printf '%s\n' "$out" | sed -n '2p' | awk '{print $1}')
check "sorts tools+largest context first" test "$first" = "opencode/free-big-1m"

echo "== failover"
fresh_home
out=$(FAKE_FAIL_MODELS="opencode/free-big-1m" "$OCFREE" run -- "hello" 2>&1); rc=$?
check "exit 0 after rotation" test "$rc" -eq 0
check "used the second model" grep -q "opencode/free-tools-200k" "$CALLS"
check "reported success" bash -c 'grep -q "done with" <<<"$1"' _ "$out"
check "state remembers winner" bash -c '[ "$(cat "$XDG_STATE_HOME/ocfree/last")" = "opencode/free-tools-200k" ]'

echo "== sticky model"
: > "$CALLS"
"$OCFREE" run -q -- "again" >/dev/null 2>&1
check "starts with last good model" bash -c '[ "$(head -1 "$CALLS")" = "opencode/free-tools-200k" ]'

echo "== all exhausted"
fresh_home
FAKE_FAIL_MODELS="opencode/free-big-1m opencode/free-tools-200k opencode/free-no-tools" \
  "$OCFREE" run -- "hello" >"$TMP/out" 2>&1; rc=$?
check "exit 3 when everything is limited" test "$rc" -eq 3
check "mentions reset" grep -qi "reset" "$TMP/out"
check "tried every free model" bash -c '[ "$(wc -l < "$CALLS")" -eq 3 ]'

echo "== upstream unavailable"
fresh_home
out=$(FAKE_FAIL_MODELS="opencode/free-big-1m" FAKE_MSG="Error: Model is unavailable." \
  "$OCFREE" run -n 2 -- "hello" 2>&1); rc=$?
check "rotates on an unavailable model" test "$rc" -eq 0
check "second model answered" grep -q "opencode/free-tools-200k" "$CALLS"

echo "== error only in the log"
fresh_home
out=$(FAKE_FAIL_MODELS="opencode/free-big-1m" FAKE_MSG="Error: Unexpected error" \
  FAKE_LOG_MSG='error.error="AI_APICallError: Upstream request failed: Model is unavailable."' \
  "$OCFREE" run -n 2 -- "hello" 2>&1); rc=$?
check "reads the real cause from opencode.log" test "$rc" -eq 0
check "rotated after a generic stdout error" grep -q "opencode/free-tools-200k" "$CALLS"

echo "== non-quota error"
fresh_home
FAKE_FAIL_MODELS="opencode/free-big-1m" FAKE_MSG="segmentation fault" FAKE_CODE=7 \
  "$OCFREE" run -- "hello" >"$TMP/out" 2>&1; rc=$?
check "keeps the real exit code" test "$rc" -eq 7
check "does not rotate on a crash" bash -c '[ "$(wc -l < "$CALLS")" -eq 1 ]'

echo "== forced model and max"
fresh_home
"$OCFREE" run -m opencode/free-no-tools -q -- "x" >/dev/null 2>&1
check "honours -m" grep -qx "opencode/free-no-tools" "$CALLS"
fresh_home
FAKE_FAIL_MODELS="opencode/free-big-1m opencode/free-tools-200k opencode/free-no-tools" \
  "$OCFREE" run -n 1 -- "x" >/dev/null 2>&1
check "-n 1 tries a single model" bash -c '[ "$(wc -l < "$CALLS")" -eq 1 ]'

echo "== check"
fresh_home
FAKE_FAIL_MODELS="opencode/free-big-1m opencode/free-no-tools" "$OCFREE" check -j 2 -t 5 >"$TMP/check.out" 2>&1; rc=$?
check "check exits 0 when one model answers" test "$rc" -eq 0
check "check reports the live count" grep -q "1 answering, 2 not answering" "$TMP/check.out"
check "health cache written" test -s "$XDG_STATE_HOME/ocfree/health.tsv"
check "dead model recorded as dead" grep -q "opencode/free-big-1m.*dead" "$XDG_STATE_HOME/ocfree/health.tsv"

echo "== run skips known-dead models"
: > "$CALLS"
"$OCFREE" run -q -- "hello" >/dev/null 2>&1
check "first attempt is a live model" bash -c '[ "$(head -1 "$CALLS")" = "opencode/free-tools-200k" ]'
check "never touches the dead model" bash -c '! grep -q "free-big-1m" "$CALLS"'

echo "== health ttl 0 disables the filter"
: > "$CALLS"
rm -f "$XDG_STATE_HOME/ocfree/last"
OCFREE_HEALTH_TTL=0 "$OCFREE" run -q -n 1 -- "hello" >/dev/null 2>&1
check "ttl 0 ignores the cache" grep -q "opencode/free-big-1m" "$CALLS"

echo "== termux"
fresh_home
out=$(TERMUX_VERSION=0.118 PREFIX=/data/data/com.termux/files/usr "$OCFREE" status 2>&1)
check "detects Termux" bash -c 'grep -q "Termux" <<<"$1"' _ "$out"
out=$("$OCFREE" status 2>&1)
check "does not claim Termux elsewhere" bash -c '! grep -q "platform      : Termux" <<<"$1"' _ "$out"

echo "== termux install"
fresh_home
mkdir -p "$TMP/termux"
TERMUX_VERSION=0.118 PREFIX="$TMP/termux" "$ROOT/install.sh" --no-deps >/dev/null 2>&1
check "installs into \$PREFIX/bin on Termux" test -x "$TMP/termux/bin/ocfree"
check "termux build runs doctor" bash -c 'TERMUX_VERSION=0.118 PREFIX="$1" "$1/bin/ocfree" doctor 2>&1 | grep -q "Termux detected"' _ "$TMP/termux"

echo "== doctor"
fresh_home
"$OCFREE" doctor >"$TMP/doc" 2>&1
check "doctor passes with a fake opencode" bash -c '! grep -q FAIL <<<"$1"' _ "$(cat "$TMP/doc")"

echo "== installer"
fresh_home
"$ROOT/install.sh" --dry-run --no-deps --prefix "$TMP/bin2" >/dev/null 2>&1
check "dry-run writes nothing" test ! -e "$TMP/bin2/ocfree"
"$ROOT/install.sh" --no-deps --prefix "$TMP/bin2" >/dev/null 2>&1
check "installs the command" test -x "$TMP/bin2/ocfree"
check "installed command runs" "$TMP/bin2/ocfree" version

echo
printf '%s passed, %s failed\n' "$pass" "$fail"
[ "$fail" -eq 0 ]
