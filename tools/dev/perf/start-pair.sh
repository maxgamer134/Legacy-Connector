#!/usr/bin/env bash
# Two starts of one client scenario in the same game directory: the first translates the jars, the second finds them in the cache (a player's
# first and second start). Flight recordings and logs go to build/devtools/start/<first|second>.*; START lines of the scenario are printed.
#   SEARCH_EXTRA=<test jars> [NOPERF=1] [VERIFY_CLIENT_HEAP=8G] bash tools/dev/perf/start-pair.sh [scenario]
set -u
cd "$(dirname "$0")/../../.." || exit 1
scenario="${1:-start-large-pack}"; out="$PWD/build/devtools/start"; mkdir -p "$out"; rc=0
game="${VERIFY_CLIENT_DIR:-$PWD/run-verify-client}/$scenario"
for turn in first second; do
  [ "$turn" = second ] && export VERIFY_KEEP_CACHE=1
  VERIFY_NO_GROUP=1 VERIFY_EXTRA="${VERIFY_EXTRA:-} -Pjfr=$out/$turn.jfr" bash tools/dev/verify-client.sh "$scenario" || rc=1
  cp "$game/logs/latest.log" "$out/$turn.log"
  echo "$turn: $(grep -oE 'START wall .*' "$out/$turn.log" | head -1)"
done
exit $rc
