#!/usr/bin/env bash
# Installs ocfree (and OpenCode if missing). Works on Termux, Linux and macOS.
set -uo pipefail

SRC_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
DRY=0
DEPS=1
UNINSTALL=0
BIN_DIR=""

die()  { printf 'install: %s\n' "$*" >&2; exit 1; }
say()  { printf '%s\n' "$*"; }
step() { printf '\n==> %s\n' "$*"; }
have() { command -v "$1" >/dev/null 2>&1; }

is_termux() {
  [ -n "${TERMUX_VERSION:-}" ] || [ "${PREFIX:-}" = "/data/data/com.termux/files/usr" ] \
    || [ -d /data/data/com.termux/files/usr ]
}

while [ $# -gt 0 ]; do
  case "$1" in
    --prefix)     BIN_DIR=${2:-}; shift 2 ;;
    --dry-run|-n) DRY=1; shift ;;
    --no-deps)    DEPS=0; shift ;;
    --uninstall)  UNINSTALL=1; shift ;;
    -h|--help)
      cat <<'EOF'
usage: ./install.sh [--prefix DIR] [--dry-run] [--no-deps] [--uninstall]

  --prefix DIR   install the ocfree command into DIR (default: Termux $PREFIX/bin,
                 otherwise ~/.local/bin)
  --dry-run      print what would be done, change nothing
  --no-deps      do not install jq / node / opencode
  --uninstall    remove the ocfree command
EOF
      exit 0 ;;
    *) die "unknown option: $1" ;;
  esac
done

if [ -z "$BIN_DIR" ]; then
  if is_termux; then BIN_DIR="${PREFIX:-/data/data/com.termux/files/usr}/bin"
  else BIN_DIR="$HOME/.local/bin"; fi
fi

if [ "$UNINSTALL" -eq 1 ]; then
  [ "$DRY" -eq 1 ] && { say "would remove $BIN_DIR/ocfree"; exit 0; }
  rm -f "$BIN_DIR/ocfree" && say "removed $BIN_DIR/ocfree"
  exit 0
fi

run() {
  if [ "$DRY" -eq 1 ]; then say "would run: $*"; else "$@"; fi
}

step "environment"
say "termux   : $(is_termux && echo yes || echo no)"
say "bin dir  : $BIN_DIR"
say "opencode : $(have opencode && opencode --version 2>/dev/null | head -1 || echo missing)"

if [ "$DEPS" -eq 1 ]; then
  step "dependencies"
  if is_termux && have pkg; then
    have jq      || run pkg install -y jq
    have node    || run pkg install -y nodejs-lts
  else
    have jq   || say "note: jq is missing, ocfree will fall back to python3"
    have node || say "note: node is missing; install Node.js 20+ before using OpenCode"
  fi
  if ! have opencode; then
    step "installing opencode"
    if have npm; then
      run npm install -g opencode-ai
    else
      say "npm not found. Install Node.js, then: npm install -g opencode-ai"
    fi
  fi
fi

step "installing ocfree"
run mkdir -p "$BIN_DIR"
if [ "$DRY" -eq 1 ]; then
  say "would install $SRC_DIR/bin/ocfree -> $BIN_DIR/ocfree"
else
  install -m 0755 "$SRC_DIR/bin/ocfree" "$BIN_DIR/ocfree" || die "copy failed"
fi

step "done"
say "command: $BIN_DIR/ocfree"
case ":$PATH:" in
  *":$BIN_DIR:"*) ;;
  *) say "add this to your shell profile: export PATH=\"$BIN_DIR:\$PATH\"" ;;
esac
say "try: ocfree doctor && ocfree models"
