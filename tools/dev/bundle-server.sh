#!/usr/bin/env bash
# Production-like headless server: a stock NeoForge dedicated server with the SHIPPED bundle jar (not the development source sets) in mods/.
# Catches "works in the dev classpath, fails in the shipped jar" defects (a resource that only the loader jar carries, a class the embedded
# runtime jar lacks, ...). Usage:
#   tools/dev/bundle-server.sh <bundle.jar> <jar-dir-or-jar>... [-- <extra grep pattern>]
# Env: NF_VERSION (default 21.1.268), NF_SERVER_DIR (installed server, default build/devtools/nf-server-$NF_VERSION; installed on first use from
#      maven.neoforged.net), RUN_DIR (default build/devtools/bundle-run), PORT (default 25590), WAIT_SECONDS (default 420), MODS_SUBDIR (default "";
#      e.g. 1.16.5 puts the legacy jars in mods/1.16.5), NATIVE_JARS (space separated 1.21.1 jars for mods/ itself; TerraBlender is
#      optional), JAVA_HOME (JDK 21).
# Take a server lock slot first (see wiki Development): this script does not.
# Prints the lines that matter (Done, "failed to load", exceptions) and exits 0 when the server reached "Done" and the log holds no line of the
# default failure list.
set -u
bundle=${1:?bundle jar}; shift
jars=()
while [ $# -gt 0 ] && [ "$1" != "--" ]; do jars+=("$1"); shift; done
[ "${1:-}" = "--" ] && shift
extra=${1:-}
root=$(cd "$(dirname "$0")/../.." && pwd)
NF_VERSION=${NF_VERSION:-21.1.268}
NF_SERVER_DIR=${NF_SERVER_DIR:-$root/build/devtools/nf-server-$NF_VERSION}
RUN_DIR=${RUN_DIR:-$root/build/devtools/bundle-run}
PORT=${PORT:-25590}
WAIT_SECONDS=${WAIT_SECONDS:-420}
JAVA=${JAVA_HOME:+$JAVA_HOME/bin/}java

if [ ! -d "$NF_SERVER_DIR/libraries" ]; then
  mkdir -p "$NF_SERVER_DIR"
  curl -sSL -o "$NF_SERVER_DIR/installer.jar" "https://maven.neoforged.net/releases/net/neoforged/neoforge/$NF_VERSION/neoforge-$NF_VERSION-installer.jar" || exit 2
  (cd "$NF_SERVER_DIR" && "$JAVA" -jar installer.jar --installServer >/dev/null) || exit 2
fi

rm -rf "$RUN_DIR"; mkdir -p "$RUN_DIR/mods/${MODS_SUBDIR:-}"
cp "$bundle" "$RUN_DIR/mods/"
for j in ${NATIVE_JARS:-}; do cp "$j" "$RUN_DIR/mods/"; done
for j in "${jars[@]}"; do
  if [ -d "$j" ]; then cp "$j"/*.jar "$RUN_DIR/mods/${MODS_SUBDIR:-}/"; else cp "$j" "$RUN_DIR/mods/${MODS_SUBDIR:-}/"; fi
done
echo "eula=true" > "$RUN_DIR/eula.txt"
printf 'server-port=%s\nonline-mode=false\nlevel-type=minecraft\\:flat\nview-distance=4\n' "$PORT" > "$RUN_DIR/server.properties"

# the installed server's launch arguments (libraries are referenced relative to the install, the game directory is the run dir)
# (the installer writes both files whatever the system is: they differ in the path separator)
case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) argfile=win_args.txt;; *) argfile=unix_args.txt;; esac
args=$(grep -h -v '^#' "$NF_SERVER_DIR/libraries/net/neoforged/neoforge/$NF_VERSION/$argfile")
nfdir=$(cygpath -m "$NF_SERVER_DIR" 2>/dev/null || echo "$NF_SERVER_DIR")
args=$(printf '%s' "$args" | tr '\n' ' ' | sed -E "s#(^|[ =;:])libraries#\1$nfdir/libraries#g")
cd "$RUN_DIR"
# shellcheck disable=SC2086
"$JAVA" -Xmx3G $args nogui > "$RUN_DIR/stdout.txt" 2>&1 &
pid=$!
echo "server pid $pid, log $RUN_DIR/logs/latest.log"
end=$((SECONDS + WAIT_SECONDS)); done_line=
while [ $SECONDS -lt $end ] && kill -0 $pid 2>/dev/null; do
  if grep -q 'Done (' logs/latest.log 2>/dev/null; then done_line=1; break; fi
  sleep 5
done
sleep 2
kill $pid 2>/dev/null; sleep 3; kill -9 $pid 2>/dev/null
log=logs/latest.log
echo "--- reached Done: ${done_line:-no}"
grep -m3 'Done (' $log
echo "--- failures"
fail=0
pat='failed to load|NoSuchFieldException|NoClassDefFoundError|ExceptionInInitializerError|VerifyError|UnableToFindField|Could not load resource|Failed to load'
[ -n "$extra" ] && pat="$pat|$extra"
if grep -n -E "$pat" $log | cut -c1-260 | head -30 | grep .; then fail=1; fi
[ -z "$done_line" ] && fail=1
exit $fail
