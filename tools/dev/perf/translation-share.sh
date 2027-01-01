#!/usr/bin/env bash
# How long a start spends on the legacy jars (one line with wall time and busy cores per phase): with an empty cache, with every translation there,
# and with one missing. The server is ended as soon as that part is over; no world is made. PROFILE=1 records the empty start with Java Flight
# Recorder and prints the hottest methods while the classes are read and while the jars are translated. ONLY_EMPTY=1 stops after the first start.
#   usage: translation-share.sh <folder of jars> <mc version> <name part of the jar to translate again> [heap]
set -u
cd "$(dirname "$0")/../../.." || exit 1
jars="$1"; mc="$2"; one="$3"; heap="${4:-4G}"; root="$PWD"; d="$root/run-share-$mc"; out="$root/build/devtools/share"; mkdir -p "$out"
rm -rf "$d"; mkdir -p "$d/mods/$mc" "$d/config"; cp "$jars"/*.jar "$d/mods/$mc/" || exit 1
echo "eula=true" > "$d/eula.txt"
if [ ! -f build/moddev/serverSubTestLaunch.txt ] || [ -z "${KEEP_BUILD:-}" ]; then
  bash ./gradlew --console=plain writeServerSubTestLaunch "-PserverHeap=$heap" > "$out/build.log" 2>&1 || { grep -aE "error:|FAILED|wrong" "$out/build.log" | head -20; echo "SHARE FAILED build"; exit 1; }
fi
mapfile -t cmd < build/moddev/serverSubTestLaunch.txt; mapfile -t envs < <(grep = build/moddev/serverSubTestLaunchEnv.txt)
java="${cmd[0]}"; end="time spent on the legacy jars"
clock() { sed -E 's/^\[[^ ]+ ([0-9:.]+)\].*/\1/'; }
start() { # name [java argument]
  local log="$out/$mc-$1.log" pid began=$SECONDS live="$d/logs/latest.log" extra=("${@:2}")
  rm -f "$live"
  (cd "$d" && exec env "${envs[@]+"${envs[@]}"}" "$java" "${extra[@]+"${extra[@]}"}" "${cmd[@]:1}" > "$out/$mc-$1.out" 2>&1) & pid=$!
  while kill -0 $pid 2>/dev/null && [ $((SECONDS - began)) -lt 1200 ]; do grep -aq "$end" "$live" 2>/dev/null && break; sleep 1; done
  kill $pid 2>/dev/null; for _ in $(seq 1 60); do kill -0 $pid 2>/dev/null || break; sleep 1; done; kill -9 $pid 2>/dev/null; wait $pid 2>/dev/null
  cp "$live" "$log" 2>/dev/null
  grep -aq "$end" "$log" 2>/dev/null || { echo "SHARE FAILED $mc $1: that part did not end"; tail -5 "$out/$mc-$1.out" | cut -c1-300; return 1; }
  echo "SHARE $mc $1: $(grep -ac 'Legacy Connector: translated ' "$log") translated, first line $(head -1 "$log" | clock), end $(grep -a "$end" "$log" | clock), load $(cut -d' ' -f1 /proc/loadavg)"
  grep -a "coremods read: " "$log" | sed 's/.*coremods read: /  coremods read: /' | cut -c1-600
  grep -aE "$end|read the classes of|had no usable translation|legacy coremod transformers \(" "$log" | sed 's/.*Legacy Connector: /  /' | cut -c1-1500
}
if [ -n "${PROFILE:-}" ]; then
  start empty "-XX:StartFlightRecording=filename=$out/$mc.jfr,settings=profile,dumponexit=true" || exit 1; log="$out/$mc-empty.log"
  # the version with the longest scan
  scan=$(grep -a "read the classes of" "$log" | sed -E 's/.* in ([0-9]+) ms.*/\1 &/' | sort -n | tail -1 | cut -d' ' -f2-)
  a=$(head -1 "$log" | clock); b=$(clock <<< "$scan"); c=$(grep -a "had no usable translation" "$log" | clock)
  ms=$(grep -oE "in [0-9]+ ms" <<< "$scan" | grep -oE "[0-9]+")
  s=$(date -d "2000-01-01 $b $(awk -v ms="$ms" 'BEGIN{print -ms/1000}') sec" +%T.%3N)
  for w in "reading $s $b" "translating $b $c" "all $a $c"; do set -- $w; echo "SHARE $mc hottest while $1 ($2 to $3)"; "$java" tools/dev/perf/JfrWindow.java "$out/$mc.jfr" "$2" "$3" all 45 2>&1 | cut -c1-200; done
  rm -f "$out/$mc.jfr"
else start empty || exit 1; fi
# every entry of every translated jar with a digest of its bytes (not its time): two builds that translate alike write the same list
python3 - "$d/.legacyconnector/cache" "$out/$mc-content.txt" <<'PY'
import glob, hashlib, os, re, sys, zipfile
# the manifest names the build that translated
stamp = re.compile(rb"LegacyConnector-(Translator-Version|Notice): [^\r\n]*(\r?\n [^\r\n]*)*")
lines = set()
for f in glob.glob(sys.argv[1] + "/**/*.jar", recursive=True):
    jar = re.sub(r"-[0-9a-f]{16}(?=[.-])", "", os.path.relpath(f, sys.argv[1]))
    with zipfile.ZipFile(f) as z:
        for n in set(z.namelist()): lines.add(jar + "\t" + n + "\t" + hashlib.sha256(stamp.sub(b"", z.read(n)) if n == "META-INF/MANIFEST.MF" else z.read(n)).hexdigest()[:24])
lines = sorted(lines)
open(sys.argv[2], "w").write("\n".join(lines) + "\n")
print("SHARE content of", len(lines), "file(s):", hashlib.sha256("\n".join(lines).encode()).hexdigest()[:24])
PY
[ -n "${ONLY_EMPTY:-}" ] && { rm -rf "$d"; exit 0; }
start second; start third
f=$(ls "$d"/.legacyconnector/cache/ | grep -F "$one" | grep '\.jar$' | head -1); [ -n "$f" ] || { echo "SHARE FAILED no translation named like $one"; exit 1; }
rm -f "$d/.legacyconnector/cache/$f"; echo "removed $f"; start one-missing
rm -rf "$d"
