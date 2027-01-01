#!/usr/bin/env bash
# What a dedicated server with many old mods costs while nobody plays: the test server without its self tests (they fill the world with every block and mob), with the jars of tools/dev/perf/suites/<suite>.txt, kept running at
# normal speed. The log has a "MSPT over N ticks" line per half minute; the flight recording goes to build/devtools/idle/<suite>.jfr (JfrTree.java, jfr_report.py).
#   SEARCH_EXTRA=<test jars> [TICKS=5000] [HEAP=6G] bash tools/dev/perf/idle-server.sh [suite]
set -u
cd "$(dirname "$0")/../../.." || exit 1
suite="${1:-large-pack}"; out="$PWD/build/devtools/idle"; mkdir -p "$out"
VERIFY_SUITES_DIR=tools/dev/perf/suites VERIFY_SPRINT=0 AUTOSTOP="${TICKS:-5000}" SUITE_TIMEOUT=1500 \
  GRADLE_EXTRA="${GRADLE_EXTRA:-} -PselfTests=false -PserverHeap=${HEAP:-6G} -Pjfr=$out/$suite.jfr -PmsptLog=600 -PmemoryLog" bash tools/dev/verify.sh "$suite"
rc=$?
log=$(ls -t build/devtools/verify-"$suite"*.log 2>/dev/null | head -1)
[ -n "$log" ] && cp "$log" "$out/$suite.log" && grep -h "MSPT over" "$log"
exit $rc
