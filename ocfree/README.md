# ocfree

Run OpenCode on its free models, with automatic failover when one of them runs
out of quota. One command, no API key, no subscription.

```bash
ocfree run -- "refactor this function"
```

```
→ opencode/subq-savant-1.4-free
429 rate limit: you have used today's free messages
ocfree: opencode/subq-savant-1.4-free is out of free quota, trying the next one
→ opencode/nemotron-3.5-lightning-free
done with opencode/nemotron-3.5-lightning-free
```

## What this is not

It is not a way to get OpenCode Go for free. Go is a paid subscription ($10/mo,
$40 for Go Plus) whose allowance is metered on their servers, against your API
key: 20% per rolling 5 hours, 50% per week, 100% per billing month. Nothing
running on your machine can change that number. Any project claiming otherwise
is either rotating free-tier identities (a terms-of-service violation that gets
accounts banned), reselling stolen keys, or lying.

`ocfree` stays inside the free tier: it picks the models that cost 0 on both
input and output, and switches to the next one when the current one reports a
quota error. That is the same thing OpenCode's own docs suggest when you hit a
limit: "you can continue using the free models".

## Install

Termux:

```bash
pkg install -y git
git clone https://github.com/<you>/ocfree.git
cd ocfree
./install.sh
```

Linux / macOS:

```bash
./install.sh
```

The installer adds `jq` and Node when needed, installs `opencode-ai` with npm if
`opencode` is missing, and copies the command to `$PREFIX/bin` on Termux or
`~/.local/bin` elsewhere. Use `--dry-run` to see what it would do, `--no-deps`
to skip package installs, `--prefix DIR` to choose the target.

On a 32-bit or older Android device where the native OpenCode binary refuses to
start, run OpenCode inside `proot-distro` (Ubuntu) and install `ocfree` there:
the script is plain bash and has no compiled parts.

## Usage

| Command | What it does |
|---|---|
| `ocfree models` | list the free models available right now |
| `ocfree run -- <prompt>` | run a prompt, rotating models on quota errors |
| `ocfree run` | open the TUI, rotating models on quota errors |
| `ocfree run -m opencode/x` | force one model |
| `ocfree run -n 3 -- <prompt>` | try at most 3 models |
| `ocfree check [-j N] [-t S]` | probe every free model, remember which answer |
| `ocfree status` | current model, free model count, Go allowance if the key has one |
| `ocfree doctor` | environment checks |
| `ocfree version` | print the version |

Environment:

- `OCFREE_REFRESH=1` — ignore the cached catalog (it is cached for 24h).
- `OCFREE_MODELS_JSON=/path/models.json` — use a local catalog, no network.
- `OPENROUTER_API_KEY` — also include OpenRouter's `:free` models.

## How it works

1. `ocfree` downloads the public catalog from `models.dev` and keeps every model
   of the `opencode` provider whose input and output prices are both 0.
2. It sorts them: models that support tool calling first, then by context size.
3. It runs `opencode run -m <model> <prompt>` and tees the output.
4. If the command fails and the output looks like a quota error (`429`, rate
   limit, free messages, allowance, quota...) or a transient upstream failure
   (`Model is unavailable`, `Unexpected server error`, `50x`), it moves to the
   next model. OpenCode often prints only `Unexpected error` and puts the real
   cause in `~/.local/share/opencode/log/`, so the log is checked too.
5. Any other failure is reported as-is, with its exit code: a crash is not a
   quota problem and must not silently burn through your model list.
6. The last model that worked is remembered in
   `~/.local/state/ocfree/last` and tried first next time.

Free models change weekly: some are stealth models that disappear, some get
their own daily request cap, some are region-locked (Muse Ember 1.1 Free), and
some simply return `Model is unavailable` for a while. The catalog is a list of
candidates, not a promise: `ocfree models` shows what is declared free right
now, `ocfree run` is what finds out what actually answers. Measured on
2026-12-13, a 6-model sample went from 1/1 answering to 0/6 within minutes of
repeated use, which is the whole reason the rotation exists.

## Availability is not a guarantee

A full sweep on 2026-12-13 at 21:5x UTC, all 59 free models, 25 s timeout each:

```
8 answering, 51 not answering, out of 59
```

Answering: `subq-savant-1.4-free`, `nemotron-3.5-super-vl-free`,
`muse-ember-1.1-free`, `hy4-flash-free`, `flint-v1.1-free`,
`nemotron-3.5-lightning-free`, `big-pickle`, `deepseek-v4.1-flash-free`.

The other 51 returned `Unexpected server error` from the OpenCode gateway, not a
client-side failure. `ocfree check` writes the result to
`~/.local/state/ocfree/health.tsv`, and `run` skips models marked dead for
`OCFREE_HEALTH_TTL` seconds (default 1800) instead of burning a request on them.
Set `OCFREE_HEALTH_TTL=0` to ignore the cache.

No client can turn 8 live models into 59, and none can make a per-IP daily quota
unlimited: that counter lives on their side.

## Tests

```bash
bash test/test.sh
```

The suite is offline: it uses a fixture catalog and a fake `opencode` binary to
cover rotation, exhaustion, non-quota failures, stickiness, `-m`/`-n`, Termux
detection and the installer. It also runs against the real catalog when you call
`ocfree models` yourself.
