#!/bin/bash
set -e; cd "$(dirname "$0")"; M=https://repo1.maven.org/maven2; mkdir -p lib
for a in lwjgl lwjgl-glfw lwjgl-opengl; do for c in "" -natives-linux; do curl -fsS --retry 3 -o lib/$a$c.jar $M/org/lwjgl/$a/3.3.3/$a-3.3.3$c.jar; done; done
curl -fsS --retry 3 -o lib/gson.jar $M/com/google/code/gson/gson/2.10.1/gson-2.10.1.jar; curl -fsS --retry 3 -o lib/slf4j.jar $M/org/slf4j/slf4j-api/2.0.17/slf4j-api-2.0.17.jar
python3 fetch.py; python3 collect.py; cp programs.tsv files.tsv; python3 strings.py | head -1; python3 classprog.py > /dev/null; cat files.tsv classes.tsv > programs.tsv
mkdir -p out cb ca; cp java/org/kylebeep/legacyconnector/core/glsl/GlslTranslator.java after.java
javac -nowarn -encoding UTF-8 -d ca -cp "lib/*" $(find java -name '*.java')
cp before/GlslTranslator.java java/org/kylebeep/legacyconnector/core/glsl/; javac -nowarn -encoding UTF-8 -d cb -cp "lib/*" $(find java -name '*.java')
for x in before after; do c=ca; [ $x = after ] || c=cb; xvfb-run -a -s "-screen 0 640x480x24 +extension GLX -nolisten tcp" java -cp "$c:lib/*" Shaders out/$x.tsv 2>&1 | grep -v SLF4J; rm -f out/$x.tsv.at; done
