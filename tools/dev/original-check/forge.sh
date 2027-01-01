#!/bin/bash
# Forge's own classes of 1.12.2 and 1.7.10, in the game as Forge patched it, against the shim (docs/wiki/Development.md, "Original against ours"). The official
# jars (Mojang, Forge's Maven; SHA-1 pinned) live in a temporary folder that is deleted at the end; never cached, uploaded or printed.
# usage: tools/dev/original-check/forge.sh <version> [text in the class names, or @file with the names]    exit: 0 as the original, 1 differences, 3 NOT RUN (never ok)
# ORIGINAL_CHECK_FENCE: a command the Java program that calls the game is started with (a sandbox on a computer that is somebody's own).
cd "$(dirname "$0")/../../.." || exit 3
v=$1; only=${2:-}; here=$PWD
case "$v" in
  1.12.2) game=0f275bc1547d01fa5f56ba34bdc87d981ee12daf; forge=1.12.2-14.23.5.2860; sha=029250575d3aa2cf80b56dffb66238a1eeaea2ac;;
  1.7.10) game=e80d9b3bf5085002218d4be59e668bac718abbc6; forge=1.7.10-10.13.4.1614-1.7.10; sha=25fd97f72beca728112256938e03e8105b1b78cc;;
  *) echo "original check $v-forge: NOT RUN (no such version)"; exit 3;;
esac
out="$here/build/devtools/original-check"; mkdir -p "$out"
dir="${ORIGINAL_CHECK_DIR:-$(mktemp -d "${RUNNER_TEMP:-${TMPDIR:-/tmp}}/original.XXXXXX")}"; mkdir -p "$dir/run" || exit 3
[ -n "$ORIGINAL_CHECK_DIR" ] || trap 'rm -rf "$dir"' EXIT
not() { echo "original check $v-forge: NOT RUN ($1)"; [ -z "$GITHUB_ACTIONS" ] || echo "::error::original check $v-forge: NOT RUN ($1)"; exit 3; }
sha1() { if command -v sha1sum > /dev/null; then sha1sum "$1"; else shasum "$1"; fi | cut -d' ' -f1; }
fetch() { # <address> <sha1> <file>
  local pause
  for pause in 0 20 60; do
    [ -f "$3" ] && [ "$(sha1 "$3")" = "$2" ] && return 0
    sleep $pause; curl -fsSL --connect-timeout 20 --max-time 180 -o "$3" "$1"
  done
  [ -f "$3" ] && [ "$(sha1 "$3")" = "$2" ] || { rm -f "$3"; not "$(basename "$3") could not be fetched, or is another file"; }
}
fetch "https://piston-data.mojang.com/v1/objects/$game/client.jar" $game "$dir/game.jar"
fetch "https://maven.minecraftforge.net/net/minecraftforge/forge/$forge/forge-$forge-universal.jar" $sha "$dir/forge.jar"
fetch "https://libraries.minecraft.net/net/minecraft/launchwrapper/1.12/launchwrapper-1.12.jar" 111e7bea9c968cdb3d06ef4632bf7ff0824d0f36 "$dir/launchwrapper.jar"
./gradlew --console=plain -q originalModernFiles > "$dir/build.txt" 2>&1 || { grep -aE "error:|went wrong" -A4 "$dir/build.txt" | head -40; not "it does not compile"; }
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"; sep=':'; case "$(uname)" in MINGW*|MSYS*) sep=';';; esac
at="$here/tools/dev/original-check"
# the game's own logging takes the console over and closes it, and the result would be lost
echo '<Configuration status="OFF"><Loggers><Root level="OFF"/></Loggers></Configuration>' > "$dir/quiet.xml"
# Java names the place that ends the program
printf 'handlers=java.util.logging.ConsoleHandler\njava.util.logging.ConsoleHandler.level=FINE\njava.lang.Runtime.level=FINE\n' > "$dir/exits.txt"
(cd "$dir/run" && timeout "${ORIGINAL_CHECK_LIMIT:-1500}" $ORIGINAL_CHECK_FENCE "$JAVA" -Xmx5g -XX:-UsePerfData -Djava.awt.headless=true -Djava.io.tmpdir="$dir/run" -Duser.home="$dir/run" -Dorg.apache.logging.log4j.level=OFF -Djava.util.logging.config.file="$dir/exits.txt" -Dlog4j2.level=OFF -Dlog4j.configurationFile="$dir/quiet.xml" \
  -Doriginal.forge="$dir/forge.jar$sep$dir/launchwrapper.jar" -cp "$(tr '\n' "$sep" < "$here/build/original-modern/ours.txt")" org.kylebeep.legacyconnector.originalcheck.OriginalCheck \
  "$v" "$dir/game.jar" "$at/classes-$v-forge.txt" "$at/known.tsv" "$dir/run/report.tsv" ${only:+"$only"} < /dev/null) > "$out/result-$v-forge.txt" 2>&1
code=$?
cp "$dir/run/report.tsv" "$out/$v-forge.tsv" 2>/dev/null
[ ! -s "$dir/run/report.tsv.failed" ] || head -60 "$dir/run/report.tsv.failed" | cut -c1-300
grep -vE "^\[[0-9:]+\] |StatusConsoleListener|mismatching tag types|^\s+at " "$out/result-$v-forge.txt" | head -80 | cut -c1-400
last=$(cat "$dir/run/report.tsv.verdict" 2>/dev/null); echo "$last"
[ -z "$GITHUB_STEP_SUMMARY" ] || echo "$last" >> "$GITHUB_STEP_SUMMARY"
case "$last" in *": ok"*) exit 0;; *": FAILED"*) exit 1;; *) not "it did not come to a result, the program ended with $code";; esac
