#!/bin/bash
# The original's classes of 1.16.5 and 1.20.1 against the game's after our translation (docs/wiki/Development.md, "Original against ours"): Forge's own
# installer, its SHA-1 pinned, leaves the official server files in a temporary folder; they are deleted at the end and never cached, uploaded or printed.
# usage: tools/dev/original-check/modern.sh <version> [pattern on class names, or @file with the names]    exit: 0 as the original, 1 differences, 3 NOT RUN (never ok),
# 4 none of the classes of @file can be asked (client classes, or all of it needs a world)
# ORIGINAL_CHECK_FENCE: a command every Java program that calls the game is started with (a sandbox on a computer that is somebody's own).
cd "$(dirname "$0")/../../.." || exit 3
v=$1; only=${2:-}; here=$PWD
case "$v" in
  1.20.1) forge=1.20.1-47.4.0; sha=b73203963ea70aee0c38dc58de1f6d16a766605b; gap=gap1201; names=srg-mojang;;
  1.16.5) forge=1.16.5-36.2.39; sha=7cc2776cf1ed2e1fdeda1a6543bdcd2ef76631bd; gap=gap1165; names=srg-mojang-1165;;
  *) echo "original check $v: NOT RUN (no such version)"; exit 3;;
esac
out="$here/build/devtools/original-check"; mkdir -p "$out"
dir="${ORIGINAL_CHECK_DIR:-$(mktemp -d "${RUNNER_TEMP:-${TMPDIR:-/tmp}}/original.XXXXXX")}"; mkdir -p "$dir/server" "$dir/run" "$dir/translated" "$dir/none" || exit 3
[ -n "$ORIGINAL_CHECK_DIR" ] || trap 'rm -rf "$dir"' EXIT
not() { echo "original check $v: NOT RUN ($1)"; [ -z "$GITHUB_ACTIONS" ] || echo "::error::original check $v: NOT RUN ($1)"; exit 3; }
sha1() { if command -v sha1sum > /dev/null; then sha1sum "$1"; else shasum "$1"; fi | cut -d' ' -f1; }
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"
if [ ! -f "$dir/server/installed" ]; then
  for pause in 0 20 60; do
    sleep $pause
    curl -fsSL --connect-timeout 20 --max-time 180 -o "$dir/installer.jar" "https://maven.minecraftforge.net/net/minecraftforge/forge/$forge/forge-$forge-installer.jar" && [ "$(sha1 "$dir/installer.jar")" = "$sha" ] && break
    rm -f "$dir/installer.jar"
  done
  [ -f "$dir/installer.jar" ] || not "Forge's installer could not be fetched, or is another file"
  (cd "$dir/server" && timeout 900 "$JAVA" -jar "$dir/installer.jar" --installServer > ../install.txt 2>&1 && touch installed) || not "the installer failed: $(tail -2 "$dir/install.txt" | tr '\n' ' ')"
fi
./gradlew --console=plain -q originalModernFiles ":loader:genSrgMojang${v//./}" > "$dir/build.txt" 2>&1 || { grep -aE "error:|went wrong" -A4 "$dir/build.txt" | head -40; not "it does not compile"; }
# the patched classes stand in front of the game's
python3 -I tools/dev/original-check/modern_files.py "$dir/server" "$v" > "$dir/game.txt" && [ -s "$dir/game.txt" ] || not "the installer left other files than expected"
cut -f1,2 "loader/build/generated/$names/legacyconnector/mappings/$v/srg-mojang.tsv" | grep -v '^#' > "$dir/names.tsv"; [ -s "$dir/names.tsv" ] || not "no names"
files="build/original-modern"
{ cat "$files/program.txt" "$dir/game.txt"; } > "$dir/original.txt"
open="--add-opens=java.base/java.lang=ALL-UNNAMED --add-opens=java.base/java.lang.invoke=ALL-UNNAMED --add-opens=java.base/java.util=ALL-UNNAMED --add-opens=java.base/java.util.jar=ALL-UNNAMED"
flags="-Xmx3g -XX:-UsePerfData -Djava.awt.headless=true -Djava.io.tmpdir=$dir/run -Duser.home=$dir/run -Dmax.bg.threads=2 -Dlog4j2.level=OFF -Dlog4j.configurationFile=$dir/quiet.xml $open"
echo '<Configuration status="OFF"><Loggers><Root level="OFF"/></Loggers></Configuration>' > "$dir/quiet.xml"
P=org.kylebeep.legacyconnector.originalcheck.modern
original() { (cd "$dir/run" && timeout "${ORIGINAL_CHECK_LIMIT:-1500}" $ORIGINAL_CHECK_FENCE "$JAVA" $flags -cp "$(tr '\n' "$sep" < "$here/$files/program.txt")" $P.Launch "$@" < /dev/null); }
sep=':'; case "$(uname)" in MINGW*|MSYS*) sep=';';; esac
original "$dir/original.txt" $P.Plan "$v" "$dir/names.tsv" "$here/tools/dev/original-check/left-out-modern.tsv" "$dir/game.txt" "$dir/calls.jar" "$dir/index.tsv" "$dir/members.tsv" ${only:+"$only"} > "$out/plan-$v.txt" 2>&1 \
  || { none=$(grep -ho "no member can be called.*" "$out/plan-$v.txt" | head -1); tail -30 "$out/plan-$v.txt" | cut -c1-300
       case "$only$none" in @*"no member can be called"*) none="original check $v: NOTHING COMPARED ($none)"; echo "$none"; [ -z "$GITHUB_ACTIONS" ] || echo "::warning::$none"; exit 4;; esac
       not "no calls could be planned"; }
tail -1 "$out/plan-$v.txt"
mkdir -p "$dir/mods" && cp "$dir/calls.jar" "$dir/mods/calls.jar"
./gradlew --console=plain -q $gap -PtargetJars=@"$here/$files/targets.txt" -PgapJars="$dir/mods" -PgapReport="$dir/gap.txt" -Pgap.translate=true -Pgap.translated.dir="$dir/translated" > "$dir/translate.txt" 2>&1 \
  || { tail -20 "$dir/translate.txt" | cut -c1-300; not "the calls could not be translated"; }
ours=$(find "$dir/translated" -name '*.jar' | head -1); [ -n "$ours" ] || not "no translated calls"
# with the layer's mixins in the game's classes, as a game has them
{ echo "$ours"; cat "$files/ours.txt"; } > "$dir/ours.txt"
(cd "$dir/run" && timeout "${ORIGINAL_CHECK_LIMIT:-1500}" $ORIGINAL_CHECK_FENCE "$JAVA" $flags -Dlegacyconnector.forge1201.sources="originalcalls=$v" -cp "$(tr '\n' "$sep" < "$here/$files/program.txt")" $P.Mixed "$dir/ours.txt" legacyconnector.mixins.json,legacyconnector.mixinextras.mixins.json $P.Answers ours "$v" "$dir/index.tsv" "$dir/ours.tsv" - "$dir/lacking.txt" < /dev/null) > "$out/ours-$v.txt" 2>&1 \
  || { tail -30 "$out/ours-$v.txt" | cut -c1-300; not "our side gave no answers"; }
echo "$dir/calls.jar" >> "$dir/original.txt"
for way in forward backwards; do
  original "$dir/original.txt" $P.Answers original "$v" "$dir/index.tsv" "$dir/original-$way.tsv" "$dir/lacking.txt" - $way > "$out/original-$v-$way.txt" 2>&1 || { tail -30 "$out/original-$v-$way.txt" | cut -c1-300; not "the original gave no answers"; }
done
"$JAVA" -cp "$(tr '\n' "$sep" < "$files/program.txt")" $P.Launch "$dir/ours.txt" $P.Compare "$v" "$dir/index.tsv" "$dir/members.tsv" "$dir/original-forward.tsv" "$dir/original-backwards.tsv" "$dir/ours.tsv" \
  tools/dev/original-check/known-modern.tsv "$out/status-$v.tsv" ${only:+part} > "$out/result-$v.txt"; r=$?
cp "$dir/lacking.txt" "$out/getters-lacking-$v.txt"
head -60 "$out/result-$v.txt" | cut -c1-400; last=$(tail -1 "$out/result-$v.txt"); echo "$last"; [ -z "$GITHUB_STEP_SUMMARY" ] || echo "$last" >> "$GITHUB_STEP_SUMMARY"
exit $r
