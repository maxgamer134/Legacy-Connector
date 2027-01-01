#!/bin/bash
# The merge gate with quiet output: compileJava (incremental), generateShimIndex, check. Prints one line for the run and, on failure, only the
# compiler errors / failed tests (the full log stays in build/devtools/gate.log). Made for agents: the raw Gradle output is hundreds of
# warning lines per run.   usage: tools/dev/gate.sh [compile|index|check ...]   (default: all three)
# The steps run in ONE Gradle invocation with --continue, so one run reports every failing task; the failed stage is read from the task that failed.
# The LAST line is always `gate: ok` or `gate: FAILED (<stage>)` and the exit code is non-zero on failure. A pipe hides the exit code:
# `bash tools/dev/gate.sh | tail -3 && next` runs `next` even when the gate failed. Check the last line, do not chain after a pipe
# (or run `set -o pipefail` first, or `bash tools/dev/gate.sh > out.txt; tail -1 out.txt`).
# JDK: $JAVA_HOME_21, else a $JAVA_HOME that is a JDK 21, else the usual install folders.
cd "$(dirname "$0")/../.." || exit 1
is21() { [ -n "$1" ] && { [ -x "$1/bin/java" ] || [ -x "$1/bin/java.exe" ]; } && "$1/bin/java" -version 2>&1 | grep -q 'version "21'; }
if [ -n "$JAVA_HOME_21" ]; then export JAVA_HOME="$JAVA_HOME_21"
elif ! is21 "$JAVA_HOME"; then
  for j in "C:/Program Files/Java/jdk-21" "$(/usr/libexec/java_home -v 21 2>/dev/null)" "C:/scoop/apps/gradle"/*/jdks/*21* "$HOME"/scoop/apps/gradle/*/jdks/*21*; do
    if is21 "$j"; then export JAVA_HOME="$j"; break; fi
  done
fi
mkdir -p build/devtools; LOG=build/devtools/gate.log; : > "$LOG"
steps=("$@"); [ ${#steps[@]} -eq 0 ] && steps=(compile index check)
tasks=()
for s in "${steps[@]}"; do
  case "$s" in compile) tasks+=(compileJava);; index) tasks+=(generateShimIndex);; check) tasks+=(check);; *) echo "unknown step $s"; echo "gate: FAILED (unknown step $s)"; exit 2;; esac
done
start=$(date +%s)
# The 1.0, 1.1, 1.2.5 and 1.3.2 tests need the generated name tables and skip themselves without them. The tables (inputs are downloaded once) are made first:
# without them the gate still runs and says so. -PtestTables puts them on the test classpath only, so no jar the gate leaves behind holds them.
flags=(); tables=
if [[ " ${steps[*]} " == *" check "* ]]; then
  if ./gradlew :loader:genMappings125 :loader:genMappings11 :loader:genMappings10 -q --no-build-cache >> "$LOG" 2>&1; then
    flags=(-PtestTables); tables="1.0 to 1.3.2 name tables: ready ($(( $(date +%s) - start )) s)"
  else
    tables="WARNING: no 1.0 to 1.3.2 name tables (the loader does not compile, or a file could not be downloaded; see $LOG): the tests of those versions are SKIPPED"
  fi
  echo "gate: $tables"
fi
# "; N tests skipped (Class n, ...)" from the test reports, for the summary line: a test skips itself when its table or its local jars are missing
skipped() {
  [[ " ${steps[*]} " == *" check "* ]] || return 0
  cat build/test-results/*/*.xml loader/build/test-results/*/*.xml 2>/dev/null | grep '<testsuite ' | sed -E 's/.* name="([^"]*)".* skipped="([0-9]+)".*/\1 \2/' |
    awk '$2 > 0 { n += $2; c = $1; sub(/.*\./, "", c); l = l (l ? ", " : "") c " " $2 } END { if (n) printf "; %d test(s) skipped, usually for a missing table or local jar (%s)", n, l; else printf "; no test skipped" }'
}
# --no-build-cache: the loader tests read ../build/classes without declaring it (a cached result could be stale), and the shared cache's lock is
# held by whichever other worktree's Gradle uses it, which failed gates that had nothing wrong
if ./gradlew "${tasks[@]}" "${flags[@]}" --continue -q --no-build-cache >> "$LOG" 2>&1; then
  echo "gate ${steps[*]}: ok ($(( $(date +%s) - start )) s)$(skipped)"
  [ -z "$tables" ] || [ ${#flags[@]} -gt 0 ] || echo "gate: $tables"
  echo "gate: ok"
  exit 0
fi
# --continue runs the remaining independent tasks past a failure, so one run reports every failure; name the earliest stage that failed
failed=check
if grep -qE "task ':(loader:)?compileJava'|Compilation failed" "$LOG"; then failed=compile
elif grep -qE "task ':generateShimIndex'|phantom field" "$LOG"; then failed=index; fi
echo "gate ${steps[*]}: FAILED ($(( $(date +%s) - start )) s)"
grep -E "error:|FAILED|What went wrong|phantom field|mod-specific|AssertionFailedError|expected:" -A4 "$LOG" | grep -v -E "^\s*$|warning:" | head -60
# the failing tests by name with the first lines of their message (Gradle's own output names only the task)
python3 - 2>/dev/null <<'PY' || true
import glob, xml.etree.ElementTree as ET
for path in glob.glob('build/test-results/*/*.xml') + glob.glob('loader/build/test-results/*/*.xml'):
    for case in ET.parse(path).getroot().iter('testcase'):
        for bad in list(case.findall('failure')) + list(case.findall('error')):
            lines = [l for l in (bad.get('message') or bad.text or '').splitlines() if l.strip()][:12]
            print('failed test: %s.%s' % (case.get('classname', '').rsplit('.', 1)[-1], case.get('name')))
            for l in lines: print('    ' + ascii(l)[1:-1][:300])
PY
echo "gate: FAILED ($failed)"
exit 1
