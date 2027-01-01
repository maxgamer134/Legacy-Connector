#!/bin/bash
# Several clients side by side, one mod each, through everything their mods add (tools/dev/every_content.py; its options are passed on).
#   CLIENTS=3 tools/dev/every_content.sh --jars <pack jars> --native <recipe viewer...> --out <results>
cd "$(dirname "$0")/../.." || exit 1
mkdir -p build
# one build for all of them: the clients then start java directly
./gradlew writeScreenshotTestLaunch -PembeddedLibs --max-workers=2 -q > build/every-content-gradle.log 2>&1 || { tail -40 build/every-content-gradle.log; exit 1; }
for ((i = 0; i < ${CLIENTS:-2}; i++)); do
  (sleep $((i * 40)); python3 tools/dev/every_content.py "$@") &  # apart: the start of a client takes the most memory and processor time
done
wait
python3 tools/dev/every_content.py "$@" --report
