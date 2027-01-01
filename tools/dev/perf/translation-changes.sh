#!/usr/bin/env bash
# Whether the translations a start keeps after the mod set changed are the ones it would make anew: translates a folder of jars, then changes the set
# step by step. After each step it starts once with the cache as it was left and once with an empty one, and compares every file of the two caches byte
# for byte (translation_compare.py; what two fresh translations of the first set differ in is counted apart). Prints how many jars each start translated and how long that part took.
#   usage: translation-changes.sh <folder of jars> <mc version> <heap> <step ...>
#   steps: without:<jar name part>  the jar is not there      with:<jar name part>  it is there again
#          cut:<jar name part>:<entry>  the jar loses a file   text:<jar name part>  the jar gets a text file more
#          same:<jar name part>  nothing changes, a second start
#          swap:<jar name part>:<jar>  another version of the mod in its place (a real update)
#          add:<folder under mods, . for mods itself>:<jar>  one more jar: a modern mod, a mod of another version, a second version of the same mod
#          broken:<jar name part>:<text of the log>  a start without the jar is killed when the log shows the text; then the jar is there again
#   JARS=<folder>: where the jars of swap and add are looked for
#   ONCE=1: one fresh translation of the first set instead of two (for times; every difference counts then)
set -u
cd "$(dirname "$0")/../../.." || exit 1
jars="$1"; mc="$2"; heap="$3"; shift 3; root="$PWD"; d="$root/run-changes-$mc"; out="$root/build/devtools/changes"; mkdir -p "$out"; bad=0
rm -rf "$d"; mkdir -p "$d/mods/$mc" "$d/config" "$d/out"; cp "$jars"/*.jar "$d/mods/$mc/" || exit 1
echo "eula=true" > "$d/eula.txt"
if [ ! -f build/moddev/serverSubTestLaunch.txt ] || [ -z "${KEEP_BUILD:-}" ]; then
  bash ./gradlew --console=plain writeServerSubTestLaunch "-PserverHeap=$heap" > "$out/build.log" 2>&1 || { grep -aE "error:|FAILED|wrong" "$out/build.log" | head -20; echo "CHANGES FAILED build"; exit 1; }
fi
mapfile -t cmd < build/moddev/serverSubTestLaunch.txt; mapfile -t envs < <(grep = build/moddev/serverSubTestLaunchEnv.txt)
end="time spent on the legacy jars"; cache="$d/.legacyconnector/cache"
clock() { sed -E 's/^\[[^ ]+ ([0-9:.]+)\].*/\1/'; }
start() { # name [text of the log at which it is killed]
  local log="$out/$mc-$1.log" pid began=$SECONDS live="$d/logs/latest.log"
  rm -f "$live"
  (cd "$d" && exec env "${envs[@]+"${envs[@]}"}" "${cmd[@]}" > "$out/$mc-$1.out" 2>&1) & pid=$!
  if [ -n "${2:-}" ]; then
    while kill -0 $pid 2>/dev/null && [ $((SECONDS - began)) -lt 1200 ]; do grep -aqE "$2" "$live" 2>/dev/null && break; sleep 0.1; done
    kill -9 $pid 2>/dev/null; wait $pid 2>/dev/null; cp "$live" "$log"
    grep -aqE "$2" "$log" && ! grep -aq "$end" "$log" || { echo "CHANGES FAILED $mc $1: not broken off at $2"; exit 1; }
    echo "CHANGES $mc $1: broken off with $(ls "$cache" | grep -c '\.jar$') jar(s) and $(ls "$cache" | grep -c 'deps\.txt$') dependency file(s) in the cache"
    return
  fi
  while kill -0 $pid 2>/dev/null && [ $((SECONDS - began)) -lt 1200 ]; do grep -aq "$end" "$live" 2>/dev/null && break; sleep 1; done
  kill $pid 2>/dev/null; for _ in $(seq 1 60); do kill -0 $pid 2>/dev/null || break; sleep 1; done; kill -9 $pid 2>/dev/null; wait $pid 2>/dev/null
  cp "$live" "$log" 2>/dev/null
  grep -aq "$end" "$log" 2>/dev/null || { echo "CHANGES FAILED $mc $1: that part did not end"; tail -5 "$out/$mc-$1.out" | cut -c1-300; exit 1; }
  echo "CHANGES $mc $1: $(grep -ac 'Legacy Connector: translated ' "$log") translated, first line $(head -1 "$log" | clock), end $(grep -a "$end" "$log" | clock), load $(cut -d' ' -f1 /proc/loadavg)"
  grep -aE "the mod set changed|had no usable" "$log" | sed 's/.*Legacy Connector: /  /' | cut -c1-300
  grep -aoE "what it used of the mod set changed \([a-z-]+" "$log" | sort | uniq -c | sed 's/what it used.*(/translated again for: /'
}
step=0
start base
if [ -n "${ONCE:-}" ]; then : > "$out/$mc-varies.txt"; else
mv "$cache" "$d/first"
start base-again
python3 tools/dev/perf/translation_compare.py "$d/first" "$cache" "$out/$mc-varies.txt" | sed 's/^CHANGES compared/CHANGES two fresh translations/'
rm -rf "$d/first"
fi
for s in "$@"; do
  step=$((step + 1)); IFS=: read -r what name entry <<< "$s"
  case "$what" in
    add) f=$(basename "$entry");;
    with) f=$(ls "$d/out" | grep -F "$name" | head -1);; *) f=$(ls "$d/mods/$mc" | grep -F "$name" | head -1);;
  esac
  [ -n "$f" ] || { echo "CHANGES FAILED no jar named like $name"; exit 1; }
  case "$what" in
    without) mv "$d/mods/$mc/$f" "$d/out/";;
    with) mv "$d/out/$f" "$d/mods/$mc/";;
    same) ;;
    swap) cp "${JARS:-.}/$entry" "$d/new.jar" && rm "$d/mods/$mc/$f" && mv "$d/new.jar" "$d/mods/$mc/$(basename "$entry")" || exit 1;;
    add) mkdir -p "$d/mods/$name" && cp "${JARS:-.}/$entry" "$d/mods/$name/" || exit 1;;
    broken) mv "$d/mods/$mc/$f" "$d/out/"; start "$step-broken" "$entry"; mv "$d/out/$f" "$d/mods/$mc/";;
    cut|text) python3 - "$d/mods/$mc/$f" "$what" "$entry" <<'PY' || exit 1
import os, sys, zipfile
jar, what, entry = sys.argv[1:]
with zipfile.ZipFile(jar) as z, zipfile.ZipFile(jar + ".new", "w", zipfile.ZIP_DEFLATED) as o:
    names = set()
    for i in z.infolist():
        if i.filename in names or what == "cut" and i.filename == entry: continue
        names.add(i.filename); o.writestr(i, z.read(i))
    if what == "cut" and entry not in z.namelist(): sys.exit("CHANGES FAILED no entry " + entry)
    if what == "text": o.writestr("changed.txt", "changed")
os.replace(jar + ".new", jar)
PY
    ;;
    *) echo "CHANGES FAILED unknown step $s"; exit 1;;
  esac
  echo "== step $step: $s ($f)"
  start "$step-kept"; mv "$cache" "$d/kept"
  start "$step-anew"
  python3 tools/dev/perf/translation_compare.py "$d/kept" "$cache" "$out/$mc-$step.txt" "$out/$mc-varies.txt" || bad=1
  if [ -n "${KEEP_CACHES:-}" ]; then mkdir -p "$out/caches"; tar czf "$out/caches/$mc-$step.tgz" -C "$d" kept .legacyconnector/cache; fi
  rm -rf "$cache"; mv "$d/kept" "$cache"
done
rm -rf "$d"
[ $bad = 0 ] && echo "CHANGES PASS $mc" || { echo "CHANGES FAIL $mc"; exit 1; }
