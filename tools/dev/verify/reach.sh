#!/usr/bin/env bash
# What the worlds of the regression suites can never show: biomes, structures, features, natural spawns, items and more that nothing places, spawns, crafts or lists.
# Runs reach/reach.js once in each suite's server, without the self tests. usage: tools/dev/verify/reach.sh <suite ...>   (see verify.sh for the jar folders and VERIFY_JOBS)
# Result: build/devtools/reach/<suite>.txt; a suite without a file there did not get that far.
set -u
cd "$(dirname "$0")/../../.."
out=build/devtools/reach; mkdir -p "$out"
export AUTOSTOP="${AUTOSTOP:-60}" VERIFY_COPY="tools/dev/verify/reach" GRADLE_EXTRA="-PserverDevScript=reach -PselfTests=false ${GRADLE_EXTRA:-}"
for s in "$@"; do rm -f "$out/$s.txt"; done
while [ $# -gt 0 ]; do # eight suites per Gradle run, so the run folders do not pile up
  part=("${@:1:8}"); shift ${#part[@]}
  bash tools/dev/verify.sh "${part[@]}" > "$out/part.log" 2>&1
  for s in "${part[@]}"; do
    if [ -s "run-verify/$s/reach/reach.txt" ]; then
      cp "run-verify/$s/reach/reach.txt" "$out/$s.txt"
      echo "$s $(tail -2 "$out/$s.txt" | head -1 | cut -c1-200)"
    else echo "$s NO RESULT: $(grep -aE "^ *$s +(SKIP|SETUP|TIMEOUT|FAIL)" "$out/part.log" | tail -1 | cut -c1-200)"; fi
    [ -f "run-verify/$s/logs/latest.log" ] && gzip -c "run-verify/$s/logs/latest.log" > "$out/$s.log.gz"
    rm -rf "run-verify/$s"
  done
done
