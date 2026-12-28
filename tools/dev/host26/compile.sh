#!/usr/bin/env bash
# Compiles loader and runtime against the new host and keeps every error (tools/dev/host26/count_errors.py groups them).
mkdir -p build/devtools
./gradlew :loader:compileJava -PallErrors --console=plain > build/devtools/loader-errors.log 2>&1; r=$?; echo "LOADER=$r"; [ $r = 0 ] || { tail -25 build/devtools/loader-errors.log; exit 1; }
./gradlew compileJava -PallErrors -x :loader:compileJava --continue --console=plain > build/devtools/runtime-errors.log 2>&1; echo "RUNTIME=$?"
for l in loader runtime; do echo "== $l: $(grep -c ': error: ' build/devtools/$l-errors.log) errors"; grep -E "What went wrong|Could not|^[0-9]+ error" build/devtools/$l-errors.log | head -6; done
