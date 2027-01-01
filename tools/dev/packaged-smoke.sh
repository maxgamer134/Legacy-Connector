#!/usr/bin/env bash
# Starts the packaged jar (bundleJar, what players download) in a NeoForge server set up by the official installer. The development runs
# take the loader and the runtime from the build folders, so nothing else covers the jar's own unpacking (EmbeddedJar).
# Three starts: empty .legacyconnector folder; the same folder again; the jar in a game folder with a space, a # and a non-ASCII letter.
#   MINECRAFT_EULA=true bash tools/dev/packaged-smoke.sh        SMOKE_JAR=<legacyconnector jar>: test that jar instead of building one
#   SMOKE_START_TIMEOUT=<seconds per start, default 180>
set -euo pipefail
cd "$(dirname "$0")/../.."

if [[ ${MINECRAFT_EULA:-} != true ]]; then
  echo 'Read https://aka.ms/MinecraftEULA and set MINECRAFT_EULA=true if you accept it.' >&2
  exit 2
fi
# file names with non-ASCII letters need a UTF-8 locale in the JVM
if [[ $(uname) == Darwin ]]; then export LC_ALL=en_US.UTF-8; else export LC_ALL=C.UTF-8; fi

prop() { sed -n "s/^$1=//p" gradle.properties | tr -d '[:space:]'; }
neo=$(prop neo_version)
java=${JAVA_HOME:+$JAVA_HOME/bin/}java
start_timeout=${SMOKE_START_TIMEOUT:-180}

mkdir -p build/devtools/packaged-smoke
run_dir=$(mktemp -d "$PWD/build/devtools/packaged-smoke/run.XXXXXXXX")
reports=$run_dir/reports
server=$run_dir/server
mkdir -p "$reports" "$server"
echo "Packaged jar smoke test: $run_dir"

server_pid=
cleanup() {
  if [[ -n $server_pid ]] && kill -0 "$server_pid" 2>/dev/null; then kill -9 "$server_pid" 2>/dev/null || true; fi
}
trap cleanup EXIT

fail() {
  echo "Packaged jar smoke test FAILED: $*" >&2
  echo "Logs: $reports" >&2
  exit 1
}

# --- the jar, built as nightly.yml builds it, and the repository's own 1.7.10 fixture mod
version="$(prop mod_version)-smoke"
tasks=(:testmods:legacy1710Jar syncOptionalMods)
if [[ -z ${SMOKE_JAR:-} ]]; then tasks=(bundleJar "${tasks[@]}"); fi
bash ./gradlew "${tasks[@]}" "-Pmod_version=$version" --console=plain > "$reports/gradle.log" 2>&1 || {
  tail -n 60 "$reports/gradle.log" >&2
  # a file that could not be downloaded, by name, right above the last line
  grep -A 80 'could not be downloaded:$' "$reports/gradle.log" | sed '/^Run the build again/q' | awk '!seen[$0]++' >&2 || true
  fail 'the build failed'
}
jar=${SMOKE_JAR:-build/dist/legacyconnector-$version.jar}
fixture=testmods/build/libs/LegacyTest-1.0-1.7.10.jar
[[ -f $jar ]] || fail "$jar was not built"
# every name table: a build that lost one reads the jars of that version with the wrong names
python3 tools/release/check_tables.py "$jar" "$reports/gradle.log" || fail "$jar lacks name tables (listed above)"
[[ -f $fixture ]] || fail "$fixture was not built"
terrablender=$(find build/optional-mods -name 'TerraBlender-*.jar' -print -quit)
[[ -n $terrablender ]] || fail 'the build provided no TerraBlender jar'

# the name EmbeddedJar gives the unpacked runtime: the first 16 digits of the hash in the jar's index
IFS= read -r hash < <(unzip -p "$jar" META-INF/legacyconnector/runtime.index 2>/dev/null) || fail "$jar carries no embedded runtime"
hash=${hash%$'\r'}
[[ $hash =~ ^[0-9a-f]{64}$ ]] || fail "unexpected first line in runtime.index: $hash"
runtime=legacyconnector-runtime-${hash:0:16}.jar
echo "Jar: $jar ($(wc -c < "$jar" | tr -d ' ') bytes), runtime $runtime, NeoForge $neo"

# --- the server
installer=$run_dir/neoforge-$neo-installer.jar
url=https://maven.neoforged.net/releases/net/neoforged/neoforge/$neo/neoforge-$neo-installer.jar
curl -fsSL --retry 3 --max-time 180 -o "$installer" "$url" || fail "could not download $url"
expected=$(curl -fsSL --retry 3 --max-time 60 "$url.sha256" | tr -d '[:space:]') || fail "could not download $url.sha256"
if command -v sha256sum >/dev/null; then actual=$(sha256sum "$installer"); else actual=$(shasum -a 256 "$installer"); fi
[[ ${actual%% *} == "$expected" ]] || fail "the installer does not match its published checksum"
began=$SECONDS
(cd "$run_dir" && "$java" -jar "$installer" --installServer "$server") > "$reports/installer.log" 2>&1 || {
  tail -n 40 "$reports/installer.log" >&2
  fail 'the NeoForge installer failed'
}
args=libraries/net/neoforged/neoforge/$neo/unix_args.txt
[[ -f $server/$args ]] || fail "the installer wrote no $args"
echo "NeoForge server installed in $((SECONDS - began)) s"

printf 'eula=true\n' > "$server/eula.txt"
cat > "$server/server.properties" <<'EOF'
server-ip=127.0.0.1
server-port=0
online-mode=false
level-type=minecraft:flat
generate-structures=false
view-distance=3
simulation-distance=3
EOF

# A game folder as players have it: the packaged jar, TerraBlender (recommended; the jar Gradle resolves for the build) and the fixture.
prepare() {
  mkdir -p "$1/mods"
  cp "$jar" "$1/mods/"
  cp "$terrablender" "$1/mods/"
  cp "$fixture" "$1/mods/"
}

now_ms() { python3 -c 'import time; print(int(time.time() * 1000))'; }

# start <number> <game folder> [server arguments]: starts, waits for "Done (", stops, checks the log
start() {
  local n=$1 game=$2 log=$server/logs/latest.log out=$reports/start-$1.console.log kept=$reports/start-$1.log begun done_at code=0 i
  shift 2
  rm -f "$log"
  rm -rf "$run_dir/stdin"
  mkfifo "$run_dir/stdin"
  begun=$(now_ms)
  (cd "$server" && exec "$java" -Xmx2G "@$args" "$@" nogui) < "$run_dir/stdin" > "$out" 2>&1 &
  server_pid=$!
  exec 3> "$run_dir/stdin"

  done_at=
  for ((i = 0; i < start_timeout * 2; i++)); do
    if [[ -f $log ]] && grep -Eq 'Done \([0-9.]+s\)! For help, type "help"' "$log"; then done_at=$(now_ms); break; fi
    kill -0 "$server_pid" 2>/dev/null || break
    sleep 0.5
  done
  if [[ -n $done_at ]]; then
    trap '' PIPE # the server may have ended by itself
    printf 'stop\n' >&3 || true
    trap - PIPE
    for ((i = 0; i < 120; i++)); do
      kill -0 "$server_pid" 2>/dev/null || break
      sleep 0.5
    done
  fi
  exec 3>&-
  local hung=
  if kill -0 "$server_pid" 2>/dev/null; then
    hung=1
    # where it stands, for the report
    kill -QUIT "$server_pid" 2>/dev/null || true
    sleep 2
    kill -9 "$server_pid" 2>/dev/null || true
  fi
  wait "$server_pid" || code=$?
  server_pid=

  # the reports are kept outside the oddly named folder: artifact uploads refuse some characters
  if [[ -f $log ]]; then cp "$log" "$kept"; else : > "$kept"; fi
  if [[ -f $game/logs/legacyconnector-report.txt ]]; then cp "$game/logs/legacyconnector-report.txt" "$reports/start-$n.report.txt"; fi
  local crash
  crash=$(find "$server" "$game" -path '*/crash-reports/*.txt' -print -quit)
  if [[ -n $crash ]]; then cp "$crash" "$reports/start-$n.crash.txt"; fi

  problem() { tail -n 40 "$out" >&2; fail "start $n: $*"; }
  [[ -z $crash ]] || problem 'the server wrote a crash report'
  if [[ -z $done_at ]]; then
    if [[ -n $hung ]]; then problem "no \"Done (\" within $start_timeout s"; else problem "the server ended before \"Done (\" (exit code $code)"; fi
  fi
  [[ -z $hung ]] || problem 'the server did not stop within 60 s'
  [[ $code == 0 ]] || problem "the server ended with exit code $code"
  grep -Fq 'All dimensions are saved' "$kept" || problem 'the worlds were not saved'
  if grep -F 'missing embedded file' "$kept" "$out" >&2; then problem 'the jar lacks an embedded file'; fi
  if grep -E '/(ERROR|FATAL)\] \[(Legacy Connector|LegacyConnector)/\]' "$kept" >&2; then problem 'the loader reported an error'; fi
  [[ -f $game/.legacyconnector/cache/$runtime ]] || problem "$runtime was not unpacked"
  grep -Fq "Found mod file \"$runtime\"" "$kept" || problem "$runtime was not loaded as a mod"
  grep -Fq "Found mod file \"${terrablender##*/}\"" "$kept" || problem 'TerraBlender was not loaded'
  grep -Fq 'Discovered legacy 1.7.10 mod LegacyTest ' "$kept" || problem 'the fixture mod was not translated and loaded'
  grep -Fq 'LegacyTest postInit' "$kept" || problem 'the fixture mod did not run'

  unpacked=$(sed -n 's/.*runtime unpacked in \([0-9]* ms ([^)]*)\).*/\1/p' "$kept" | head -n 1)
  summary=$(sed -n 's/.*LegacyTest SUMMARY: //p' "$kept" | head -n 1)
  result="start $n: $(((done_at - begun) / 1000)).$(printf %03d $(((done_at - begun) % 1000))) s until \"Done\"; runtime ${unpacked:+unpacked in }${unpacked:-kept}; fixture self test: ${summary:-no summary}"
  echo "$result"
  if grep -o 'LegacyTest FAIL .*' "$kept" | sed 's/^/  /' >&2 || [[ ! $summary =~ ^[1-9][0-9]*\ passed,\ 0\ failed ]]; then
    fail "start $n: the fixture's self test did not pass (${summary:-no summary})"
  fi
  # the fixture writes a block into land nobody has loaded in both start events, and looks for those of the earlier starts
  [[ $(grep -c "LegacyTest PASS far land in the [a-z]* event ($((n - 1)) written by earlier starts)" "$kept") == 2 ]] \
    || fail "start $n: the fixture did not find what it wrote into far land at the $((n - 1)) earlier starts"
}

prepare "$server"
start 1 "$server"
[[ -n $unpacked ]] || fail 'start 1 did not log the unpacking of the runtime'
[[ $unpacked == *'(read from the jar)' ]] || fail "start 1 did not read the runtime straight from the jar: $unpacked"
first=$result
start 2 "$server"
[[ -z $unpacked ]] || fail 'start 2 unpacked the runtime again'
second=$result

# NeoForge itself stays where it is (--gameDir moves mods, config and .legacyconnector); the unpacked runtime and the translated mod are loaded
# from the odd folder too. Either way of reading the jar is fine here, the start has to work.
odd=$run_dir/$'smoke #1 \303\251'
prepare "$odd"
start 3 "$odd" --gameDir "$odd"
[[ -n $unpacked ]] || fail 'start 3 did not log the unpacking of the runtime'
third="$result (folder with a space, a # and an accented letter)"

echo
echo 'Packaged jar smoke test passed.'
printf '%s\n' "$first" "$second" "$third"
if [[ -n ${GITHUB_STEP_SUMMARY:-} ]]; then
  { echo '### Packaged jar smoke test'; echo; printf -- '- %s\n' "$first" "$second" "$third"; } >> "$GITHUB_STEP_SUMMARY"
fi
