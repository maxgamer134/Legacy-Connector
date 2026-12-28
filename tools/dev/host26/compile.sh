#!/usr/bin/env bash
# Compiles loader and runtime against the new host with javac itself and keeps every error (count_errors.py groups them). The classpath is
# asked from Gradle once and kept in ~/lc-h26; FRESH=1 asks again (after a change of dependencies or access transformers).
set -u
keep="$HOME/lc-h26"; out=build/devtools; mkdir -p "$out" "$keep"
if [ "${FRESH:-}" = 1 ] || [ ! -s "$keep/cp.txt" ]; then
  ./gradlew -I tools/dev/host26/classpath.gradle hostClasspath --console=plain > "$out/setup.log" 2>&1 || { echo "SETUP failed"; tail -25 "$out/setup.log"; exit 1; }
  rm -rf "$keep/jars" "$keep/cp.txt"; mkdir -p "$keep/jars"; n=0
  while read -r f; do case "$f" in "$PWD"/loader/*) continue;; esac; n=$((n + 1)); cp -r "$f" "$keep/jars/$n-$(basename "$f")"; echo "$keep/jars/$n-$(basename "$f")" >> "$keep/cp.txt"; done < "$out/classpath.txt"
  cp "$out"/{sourcedirs,javacargs,testpath}.txt "$keep/"
fi
jdk=$(dirname "$(dirname "$(ls "$HOME"/.gradle/jdks/*25*/bin/javac "$HOME"/.gradle/jdks/*25*/*/bin/javac 2>/dev/null | head -1)")")
[ -x "$jdk/bin/javac" ] || { echo "no Java 25 found"; exit 1; }; echo "JDK $jdk"
cp=$(tr '\n' ':' < "$keep/cp.txt")
find loader/src/main/java -name '*.java' > "$out/loader.txt"
rm -rf "$out/cl" "$out/cm"; mkdir -p "$out/cl" "$out/cm"
"$jdk/bin/javac" -J-Xmx2g -proc:none -nowarn -Xmaxerrs 100000 -cp "$cp" -d "$out/cl" @"$out/loader.txt" > "$out/loader-errors.log" 2>&1; echo "LOADER=$? $(grep -c ': error: ' "$out/loader-errors.log") errors"
grep '^[^#]' tools/dev/host26/left-out.txt | grep -v '^test:' | tr -d '\r' | sed 's#^#src/main/java/#; s#\*\*.*##' > "$out/leave.txt"
find src/main/java -name '*.java' | grep -vFf "$out/leave.txt" > "$out/main.txt"
s=$(date +%s)
"$jdk/bin/javac" -J-Xmx8g -J-XX:+UseParallelGC -proc:none -nowarn -Xmaxerrs 100000 -XDshould-stop.ifError=${STAGE:-FLOW} -Xlint:none -cp "$out/cl:$cp" -d "$out/cm" @"$out/main.txt" > "$out/runtime-errors.log" 2>&1
echo "RUNTIME=$? $(grep -c ': error: ' "$out/runtime-errors.log") errors in $(($(date +%s) - s)) s"; tail -2 "$out/runtime-errors.log"; rm -rf "$out/cl" "$out/cm"
