#!/usr/bin/env bash
# Runs one scenario of tools/dev/server-scripts/scenarios on a headless server in a folder of its own (run-scenario/<label>, always a fresh world), with
# the given jars. Prints the scenario's lines and the mods' load and world generation failures, for `command:` checks of tools/dev/owed_checks.py.
# usage: tools/dev/scenario-check.sh <label> <scenario|none> [ticks=600] <mc version>=<jar> [<mc version>=<jar> ...]      env: PORT (25647)
# Exit code: 2 for a missing jar or scenario, 3 when the server never finished starting, else 0.
set -u
cd "$(dirname "$0")/../.." || exit 1
ROOT="$(pwd -W 2>/dev/null || pwd)"
[ $# -ge 3 ] || { sed -n 2,5p "$0"; exit 2; }
label="$1"; scen="$2"; shift 2
ticks=600; case "$1" in *=*) ;; *) ticks="$1"; shift;; esac
D="run-scenario/$label"
script=()
if [ "$scen" != none ]; then
  js="tools/dev/server-scripts/scenarios/$scen.js"
  [ -f "$js" ] || { echo "no scenario $js"; exit 2; }
  script=("-PserverTickScript=$ROOT/$js" -PserverTickScriptFrom=100)
fi
rm -rf "$D/world" "$D/mods" "$D/logs" "$D/crash-reports"
mkdir -p "$D/logs" build/devtools
for a in "$@"; do
  jar="${a#*=}"; [ -f "$jar" ] || { echo "no jar $jar"; exit 2; }
  mkdir -p "$D/mods/${a%%=*}"; cp "$jar" "$D/mods/${a%%=*}/"
done
echo "eula=true" > "$D/eula.txt"
printf 'server-port=%s\nonline-mode=false\nmax-tick-time=-1\nlevel-seed=1710\n' "${PORT:-25647}" > "$D/server.properties"
./gradlew runServerSubTest "-PsubTestDir=$D" "-PautostopTicks=$ticks" ${script[@]+"${script[@]}"} > "build/devtools/scenario-$label.log" 2>&1
log="$D/logs/latest.log"
grep -aE 'Loading [0-9]+ legacy mod|failed during|No constructor of|failed to load|SELF TEST|1.12.2 content registered| failed in|Done \(' "$log" | cut -c1-300 | head -60
# a scenario's result may continue on lines without a time stamp
awk '/^\[[0-9]+[A-Za-z]+[0-9]+ /{show=($0 ~ /SERVERSCRIPT/)} show' "$log" | cut -c1-4000
grep -qa 'Done (' "$log" || { echo "the server never finished starting: build/devtools/scenario-$label.log"; exit 3; }
