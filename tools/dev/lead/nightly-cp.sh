#!/bin/bash
# Makes the class path jc.sh compiles against: downloads the current nightly and splits it into loader.jar and runtime.jar (about 20 s).
# Run it in the main checkout after bigger merges. It needs one earlier Gradle build there (build/moddev), see README.md.
. "$(dirname "$0")/env.sh"; D=$LEAD/nightly; mkdir -p "$D/dl" "$D/runner" "$D/cp.new" || exit 1
rm -f "$D"/dl/*.jar; gh release download nightly -R $R -p '*.jar' -D "$D/dl" || exit 1
J=$(ls "$D"/dl/legacyconnector-*.jar | head -1)
"$PY" -I - "$J" "$D/cp.new" <<'P' || exit 1
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1]); p = 'META-INF/legacyconnector/runtime/'; n = [0, 0]
with zipfile.ZipFile(sys.argv[2] + '/runtime.jar', 'w') as r, zipfile.ZipFile(sys.argv[2] + '/loader.jar', 'w') as l:
    for i in z.infolist():
        if i.is_dir(): continue
        rt = i.filename.startswith(p); (r if rt else l).writestr(i.filename[len(p):] if rt else i.filename, z.read(i)); n[rt] += 1
assert min(n) > 1000, n
P
mkdir -p "$D/cp" && mv -f "$D"/cp.new/*.jar "$D/cp/" && rmdir "$D/cp.new" && basename "$J" > "$D/cp/version.txt" && echo "nightly-cp: ok $(cat "$D/cp/version.txt")"
