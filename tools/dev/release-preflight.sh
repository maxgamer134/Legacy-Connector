#!/usr/bin/env bash
# Release pre-flight (a stable release needs it to pass): the gate, the check against older NeoForge builds, then the startup smoke suites, then the regression suites, one PASS/FAIL table.
# usage: tools/dev/release-preflight.sh [--quick] [--no-gate] [--suites "a b c"]
#   default: gate + older NeoForge builds (tools/dev/check_older_host.py) + smoke-* suites + every suite of tools/dev/verify/suites whose jars are on this machine (suites with a missing jar are listed as MISSING, not run)
#   --quick: gate + older builds + the smoke-* suites only (about 15 minutes)
#   --no-gate also leaves out the older builds
# Exit code is non-zero when the gate, the older builds or any run suite fails; a MISSING suite is reported, it does not fail the pre-flight (but is printed so nobody
# mistakes "not run" for "passed"). Env as verify.sh (JAR_ROOT, VERIFY_PORT_BASE, SUITE_TIMEOUT, ...).
cd "$(dirname "$0")/../.." || exit 1
PY="${PYTHON:-python}"
quick=""; gate=1; only=""
while [ $# -gt 0 ]; do case "$1" in --quick) quick=1;; --no-gate) gate=0;; --suites) shift; only="$1";; *) echo "unknown argument $1" >&2; exit 2;; esac; shift; done
start=$SECONDS
mkdir -p build/devtools
OUT=build/devtools/release-preflight.txt; : > "$OUT"
say() { echo "$@" | tee -a "$OUT"; }
gate_state="skipped"
if [ "$gate" = 1 ]; then
  if bash tools/dev/gate.sh > build/devtools/preflight-gate.txt 2>&1; then gate_state="PASS"; else gate_state="FAIL"; fi
  tail -3 build/devtools/preflight-gate.txt | while read -r l; do say "  $l"; done
fi
# players have older NeoForge builds than the one the layer is compiled against
older_state="skipped"
if [ "$gate" = 1 ]; then
  if "$PY" tools/dev/check_older_host.py > build/devtools/preflight-older-host.txt 2>&1; then older_state="PASS"; else older_state="FAIL"; fi
  tail -4 build/devtools/preflight-older-host.txt | while read -r l; do say "  $l"; done
fi
if [ -n "$only" ]; then names=($only)
else
  names=(); for f in tools/dev/verify/suites/smoke-*.txt; do names+=("$(basename "$f" .txt)"); done
  if [ -z "$quick" ]; then
    # suites with at least one resolvable jar and none missing
    for f in tools/dev/verify/suites/*.txt; do n="$(basename "$f" .txt)"; case "$n" in smoke-*) continue;; esac; names+=("$n"); done
  fi
fi
# A suite file's `# parts: a b c` line says those suites are pieces of it (every jar of a part is in it): the full run tests the whole and leaves
# the parts out; they run only when the whole fails, to show which piece has the defect.
parts=()
if [ -z "$only" ]; then
  declare -A part_of=()
  for n in "${names[@]}"; do
    f="tools/dev/verify/suites/$n.txt"; [ -f "$f" ] || continue
    for p in $(tr -d '\r' < "$f" | sed -n 's/^# parts:[[:space:]]*//p'); do part_of[$p]=$n; done
  done
  kept=()
  for n in "${names[@]}"; do if [ -n "${part_of[$n]:-}" ]; then parts+=("$n"); else kept+=("$n"); fi; done
  names=("${kept[@]}")
fi
runnable=(); missing=()
for n in "${names[@]}"; do
  if bash tools/dev/verify.sh --list "$n" 2>/dev/null | awk '{print $2}' | grep -q -E '^(missing|setup)$'; then missing+=("$n"); else runnable+=("$n"); fi
done
rc=0
if [ ${#runnable[@]} -gt 0 ]; then
  bash tools/dev/verify.sh "${runnable[@]}" > build/devtools/preflight-verify.txt 2>build/devtools/preflight-verify.err; rc=$?
fi
if [ "$rc" != 0 ] && [ ${#parts[@]} -gt 0 ]; then
  # a whole failed: its parts locate the defect (their own results are part of the table, so a failing part fails the pre-flight too)
  bash tools/dev/verify.sh "${parts[@]}" >> build/devtools/preflight-verify.txt 2>>build/devtools/preflight-verify.err
elif [ ${#parts[@]} -gt 0 ]; then
  say "not run, covered by the suite they are parts of: ${parts[*]}"
fi
say ""; say "=== RELEASE PRE-FLIGHT ($(git rev-parse --short HEAD), $(( (SECONDS-start)/60 )) min) ==="
say "gate                 $gate_state"
say "older NeoForge       $older_state"
[ -f build/devtools/preflight-verify.txt ] && cat build/devtools/preflight-verify.txt | tee -a "$OUT"
for n in "${missing[@]}"; do say "$n MISSING-JARS (not run: bash tools/dev/verify.sh --list $n)"; done
say "run ${#runnable[@]} suites, ${#missing[@]} not run for missing jars"
if [ "$gate_state" = FAIL ] || [ "$older_state" = FAIL ] || [ "$rc" != 0 ]; then say "PRE-FLIGHT: FAIL"; exit 1; fi
say "PRE-FLIGHT: PASS"
