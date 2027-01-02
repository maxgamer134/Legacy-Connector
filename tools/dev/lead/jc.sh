#!/bin/bash
# Offline javac / JUnit for coding workers (no Gradle, 6 to 30 s). Run inside your own worktree:
#   bash tools/dev/lead/jc.sh                                     compile every .java changed against origin/master (committed or not)
#   bash tools/dev/lead/jc.sh <file.java>...                      compile these (relative paths)
#   bash tools/dev/lead/jc.sh --test <fully.qualified.TestClass>...   run compiled JUnit 5 classes (compile the test file first)
# Classes land in build/jc of the worktree and win over the nightly's (nightly-cp.sh fetches those). One Java at a time over all workers; it waits by itself.
H=$(cd "$(dirname "$0")" && pwd); . "$H/env.sh"; X=$LEAD/nightly/cp
[ "$W" = "$M" ] && { echo "not in the main checkout"; exit 2; }
[ -f "$X/runtime.jar" ] || { echo "no class path yet: run tools/dev/lead/nightly-cp.sh in the main checkout"; exit 2; }
cd "$W" || exit 1; mkdir -p build/jc
B="${JAVA_HOME_21:-$JAVA_HOME}/bin"; B=$(here "$B"); [ -x "$B/javac" ] || [ -x "$B/javac.exe" ] || { echo "set JAVA_HOME (or JAVA_HOME_21) to a JDK 21"; exit 2; }
G=$(here "${GRADLE_USER_HOME:-$HOME/.gradle}")/caches/modules-2/files-2.1
T=$(ls $G/org.junit*/*/*/*/*.jar $G/org.opentest4j/*/*/*/*.jar $G/org.apiguardian/*/*/*/*.jar 2>/dev/null | grep -v sources | tr '\n' "$SEP")
L=$(find $G/org.lwjgl $G/org.jetbrains/annotations $G/mezz.jei $G/dev.emi $G/maven.modrinth $G/top.theillusivec4.curios $G/vazkii.patchouli $G/com.blamejared.crafttweaker $G/com.simibubi.create $G/dev.latvian.mods $G/com.github.glitchfiend $G/com.google.code.findbugs $G/org.openjdk.nashorn $G/com.mojang $G/org.ow2.asm $G/io.github.llamalad7 -name '*.jar' ! -name '*sources*' ! -name '*natives*' ! -name '*javadoc*' 2>/dev/null | sort -r | tr '\n' "$SEP")
# only the Forgified Fabric API modules build.gradle names: with all of them (the Fabric loader's classes too) code compiled here that Gradle rejects
FF=$(grep -oE "'fabric-[a-z0-9-]+:[^']+'" build.gradle | tr -d "'" | sort -u | while IFS=: read -r m v; do [ -f "$LEAD/ffapi/$m-$v.jar" ] && printf '%s' "$LEAD/ffapi/$m-$v.jar$SEP"; done)
CP="$W/build/jc$SEP$LEAD/nightly/runner$SEP$W/src/main/resources$SEP$W/loader/src/main/resources$SEP$X/runtime.jar$SEP$X/loader.jar$SEP$(ls $(ls -t $M/build/moddev/artifacts/neoforge-*-merged.jar | head -1) $M/build/compat-libs/*.jar | tr '\n' "$SEP")$(tr -d '\r' < $M/build/moddev/serverSubTestLegacyClasspath.txt | tr '\n' "$SEP")$L$T$SEP$FF$M/build/classes/java/test$SEP$M/loader/build/classes/java/test"
if [ "$1" = --test ]; then shift
  [ -f "$LEAD/nightly/runner/JcTest.class" ] || "$B/javac" -cp "$T" -d "$LEAD/nightly/runner" "$H/JcTest.java" || exit 2
  printf -- '-cp "%s"\n' "${CP//\\//}" > build/jc-test.args
  exec bash "$H/one-java.sh" "$B/java" -Xmx700m @build/jc-test.args JcTest "$@"
fi
if [ $# -gt 0 ]; then F=("$@"); else
  mapfile -t F < <( { git diff --name-only --diff-filter=d $(git merge-base HEAD origin/master); git ls-files -o --exclude-standard; } | grep '\.java$' | sort -u ); fi
[ ${#F[@]} -gt 0 ] || { echo "no java files"; exit 0; }
printf -- '-cp "%s"\n-d build/jc\n-proc:none\n-nowarn\n-Xlint:none\n-XDshould-stop.ifError=GENERATE\n-Xmaxerrs 400\n-encoding UTF-8\n' "${CP//\\//}" > build/jc.args
printf '%s\n' "${F[@]}" >> build/jc.args
compile() { bash "$H/one-java.sh" "$B/javac" -J-Xmx850m @build/jc.args > build/jc.out 2>&1; }
compile; rc=$?
# The nightly's shim classes are widened (all public), so a protected override in a source is "weaker access" and javac then writes no class at all.
# Those lines are made public in a copy under build/jc-wide and everything is compiled again.
if grep -q 'attempting to assign weaker access' build/jc.out; then
  "$PY" -I - build/jc.out build/jc.args <<'P'
import os,re,sys
out=open(sys.argv[1],encoding='utf8',errors='replace').read(); lines={}
for f,n,rest in re.findall(r'(?m)^(\S.*\.java):(\d+): error: (.*(?:\n(?!\S.*\.java:\d+: ).*)*)',out):
    if 'weaker access' in rest: lines.setdefault(f.replace('\\','/'),set()).add(int(n))
args=open(sys.argv[2],encoding='utf8').read().split('\n')
for f,ns in lines.items():
    t=open(f,encoding='utf8',newline='').read().split('\n')
    for n in ns:
        l=t[n-1]
        if re.match(r'\s*(?:@\S+\s+)*public\b',l): continue  # already public: the clash is with an inherited method, not this line
        t[n-1]=l.replace('protected ','public ',1) if 'protected ' in l else re.sub(r'^(\s*(?:@\S+\s+)*)',r'\1public ',l,count=1)
    w='build/jc-wide/'+f; os.makedirs(os.path.dirname(w),exist_ok=True); open(w,'w',encoding='utf8',newline='').write('\n'.join(t))
    args=[w if a.strip().replace('\\','/')==f else a for a in args]
open(sys.argv[2],'w',encoding='utf8',newline='\n').write('\n'.join(args))
P
  compile; rc=$?
fi
"$PY" -I - build/jc.out ${#F[@]} $rc <<'P'
import sys,re
t=open(sys.argv[1],encoding='utf8',errors='replace').read()
rc=int(sys.argv[3])
if not (rc==0 or ': error' in t): print('jc: javac did not run (exit %d)'%rc); sys.exit(2)
b=re.split(r'(?m)^(?=\S.*\.java:\d+: (?:error|warning))',t)
e=[x for x in b if ': error' in x.split('\n',1)[0]]
o=[x for x in b if ': error' not in x.split('\n',1)[0] and re.search(r'(?m)^error:|OutOfMemory',x)]
print(''.join(e)[:7000]+''.join(o)[:800]); print('jc: ok (%s files)'%sys.argv[2] if rc==0 and not e and not o else 'jc: %d errors, no classes written'%len(e))
sys.exit(bool(rc or e or o))
P
