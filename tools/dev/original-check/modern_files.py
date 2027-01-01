"""The class path of Forge's installed server, one jar per line: the classes Forge patched first, then the game's, Forge's own and the libraries.
usage: modern_files.py <server folder> <version>"""
import os
import re
import sys

server, version = os.path.abspath(sys.argv[1]), sys.argv[2]
jars = sorted(os.path.join(d, n) for d, _, names in os.walk(server) for n in names if n.endswith(".jar"))


def pick(pattern):
    found = [j for j in jars if re.search(pattern, j.replace(os.sep, "/"))]
    if len(found) != 1:
        sys.exit("%d files for %s" % (len(found), pattern))
    return found[0]


first = [pick(r"/net/minecraftforge/forge/[^/]+/forge-[^/]+-server\.jar$"), pick(r"/net/minecraft/server/[^/]+/server-[^/]+-srg\.jar$"),
         pick(r"/net/minecraft/server/[^/]+/server-[^/]+-extra\.jar$"), pick(r"/net/minecraftforge/forge/[^/]+/forge-[^/]+-universal\.jar$")]
if version == "1.16.5":  # the jar the server is started with holds Forge's loader and its launch plugins
    first += [j for j in jars if os.path.dirname(j) == server and re.fullmatch(r"forge-1\.16\.5-[0-9.]+\.jar", os.path.basename(j))]
# not the game a second time, and not the tools the installer worked with
skip = re.compile(r"/net/minecraft/|/net/minecraftforge/(forge|installertools|binarypatcher|ForgeAutoRenamingTool|srgutils|jarsplitter)/|/de/oceanlabs/|installer\.jar$|minecraft_server|/server-[^/]*\.jar$|/versions/")
seen = set()
for j in first + [j for j in jars if j not in first and not skip.search(j.replace(os.sep, "/")) and os.path.dirname(j) != server]:
    if os.path.basename(j) not in seen:
        seen.add(os.path.basename(j))
        print(j)
