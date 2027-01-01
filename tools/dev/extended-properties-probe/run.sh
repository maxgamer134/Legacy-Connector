#!/bin/bash
# Do extended entity properties (IExtendedEntityProperties) survive chunk unload, dimension change, the End, death, relog and a server restart?
#   tools/dev/extended-properties-probe/run.sh 18 <folder with the jars>    1.8.9: paintthis, rftools, mcjtylib, LucraftCore, SpeedsterHeroes
#   tools/dev/extended-properties-probe/run.sh 17 <folder with the jars>    1.7.10 (control): rftools-4.23, mcjtylib-1.8.1
# Takes the build lock of the caller for granted. Replaces run-subtest/world and the jars in run-subtest/mods/<version>. Two server starts on one world.
cd "$(dirname "$0")/../../.." || exit 1
here=tools/dev/extended-properties-probe; lane=$1; jars=$2; out=build/devtools/extended-properties; mkdir -p "$out"
case "$lane" in 18) folder=1.8.9; mod=paintthis; names="paintthis- rftools-1.8.9 mcjtylib-1.8.9 LucraftCore- SpeedsterHeroes-";; 17) folder=1.7.10; mod=rftools; names="rftools-4.23 mcjtylib-1.8.1";; *) echo "lane 18 or 17"; exit 1;; esac
rm -rf run-subtest/world run-subtest/mods/1.8.9 run-subtest/mods/1.7.10; mkdir -p "run-subtest/mods/$folder"
for n in $names; do cp "$jars/$n"*.jar "run-subtest/mods/$folder/" || exit 1; done
start() {
  rm -rf run-subtest/probe run-subtest/logs
  ./gradlew runServerSubTest -PautostopTicks=0 -PserverScript=probe -PserverScriptMod=$mod > "$out/gradle-$lane-$1.log" 2>&1 & gradle=$!
  for _ in $(seq 1 90); do grep -q 'Done (' run-subtest/logs/latest.log 2>/dev/null && break; kill -0 $gradle 2>/dev/null || break; sleep 5; done
  sleep 25
}
js() { echo "=== $1"; { cat $here/common.js; echo; cat "$here/$1.js"; } | sed "s/LANE == \"18\"/\"$lane\" == \"18\"/" > "$out/$1.js"; PROBE_WAIT=600 bash tools/dev/server-script.sh -f "$out/$1.js"; }
stop() {
  bash tools/dev/server-script.sh 'server.halt(false); "stopping"'
  for _ in $(seq 1 24); do kill -0 $gradle 2>/dev/null || break; sleep 5; done
  kill -0 $gradle 2>/dev/null && echo "server still up: gradle pid $gradle"
  cp run-subtest/logs/latest.log "$out/server-$lane-$1.log"
  grep -n 'xtended propert\|EntityConstructing handler\|handler failed\|failed during\|Legacy data of' run-subtest/logs/latest.log | cut -c1-260 | head -20
}
start first; js 1-attach; sleep 5; js 2-move; sleep 25; js 3-chunk-back; sleep 10; js 4-before-stop; stop first
start second; js 5-players-restarted; sleep 10; [ "$lane" = 18 ] && js 6-horses-restarted; stop second
