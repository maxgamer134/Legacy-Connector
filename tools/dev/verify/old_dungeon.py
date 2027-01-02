#!/usr/bin/env python3
"""A dungeon taken over from a mod's saved world by one build, dug into, then opened twice by another build. What stands in each saved chunk is compared
block by block. MINECRAFT_EULA=true python3 tools/dev/verify/old_dungeon.py --old <jar> --new <jar> --work <folder> [--expect fills|returns]"""
import argparse
import io
import os
import re
import shutil
import sys
import time
import zipfile
import zlib

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import json  # noqa: E402
import old_saves as o  # noqa: E402
import suite_jars  # noqa: E402

IN = "execute in magiccrusade:dungeon run "
CHUNKS = [(x, z) for x in range(-6, 6) for z in range(-4, 3)]
CLEARED, LATER = (-6, -3), (0, -1)  # dug out completely under the old build; only a tunnel then, the rest under the new one
AIR = ("minecraft:air", "minecraft:cave_air", "minecraft:void_air")


def clear(c):
    return [IN + "fill %d %d %d %d %d %d minecraft:air" % (c[0] * 16, y, c[1] * 16, c[0] * 16 + 15, y + 127, c[1] * 16 + 15) for y in (0, 128)]


def chunk_nbt(folder, x, z):
    path = os.path.join(folder, "r.%d.%d.mca" % (x >> 5, z >> 5))
    with open(path, "rb") as f:
        data = f.read()
    at = ((x & 31) + (z & 31) * 32) * 4
    start = int.from_bytes(data[at:at + 3], "big") * 4096
    if not start:
        return None
    size = int.from_bytes(data[start:start + 4], "big")
    if data[start + 4] != 2:
        raise RuntimeError("chunk %d %d is stored in form %d" % (x, z, data[start + 4]))
    return o.nbt(zlib.decompress(data[start + 5:start + 4 + size]))


def saved(world):
    """{chunk: ({place: block}, has the mark)}"""
    folder, out = os.path.join(world, "dimensions", "magiccrusade", "dungeon", "region"), {}
    for c in CHUNKS:
        n, blocks = chunk_nbt(folder, *c), {}
        if n is None:
            raise RuntimeError("chunk %s is not saved" % (c,))
        for s in n.get("sections", []):
            states = s.get("block_states") or {}
            names = [p["Name"] + str(sorted(p.get("Properties", {}).items())) for p in states.get("palette", [])]
            air = [p["Name"] in AIR for p in states.get("palette", [])]
            if not names or all(air):
                continue
            bits = max(4, (len(names) - 1).bit_length())
            each, data = 64 // bits, [v & (1 << 64) - 1 for v in states.get("data", [])]
            for i in range(4096):
                k = data[i // each] >> i % each * bits & (1 << bits) - 1 if data else 0
                if not air[k]:
                    blocks[(i & 15, s["Y"] * 16 + (i >> 8), i >> 4 & 15)] = names[k]
        out[c] = (blocks, "legacyconnector:shipped_taken" in n.get("neoforge:attachments", {}))
    return out


def compare(say, what, before, after):
    """The chunks that are not as they were: {chunk: blocks that came back}."""
    out = {}
    for c in CHUNKS:
        a, b = before[c][0], after[c][0]
        if a != b:
            back, gone, other = len(b.keys() - a.keys()), len(a.keys() - b.keys()), sum(a[p] != b[p] for p in a.keys() & b.keys())
            out[c] = back
            say("  %s: chunk %s had %d blocks, has %d: %d came back, %d gone, %d others" % (what, c, len(a), len(b), back, gone, other))
    say("%s: %d of %d chunks as they were, %d blocks came back in %s; %d chunks with the mark" % (
        what, len(CHUNKS) - len(out), len(CHUNKS), sum(out.values()), sorted(out) or "none", sum(m for _, m in after.values())))
    return out


def main():
    p = argparse.ArgumentParser()
    for n in ("old", "new", "work"):
        p.add_argument("--" + n, required=True)
    a = p.parse_args()
    if os.environ.get("MINECRAFT_EULA") != "true":
        sys.exit("Read https://aka.ms/MinecraftEULA and set MINECRAFT_EULA=true if you accept it.")
    work = os.path.abspath(a.work)
    shutil.rmtree(work, ignore_errors=True)
    os.makedirs(os.path.join(work, "report"))
    java = os.path.join(os.environ["JAVA_HOME"], "bin", "java") if "JAVA_HOME" in os.environ else "java"
    with open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "..", "gradle.properties")) as f:
        neo = re.search(r"^neo_version=(\S+)", f.read(), re.M).group(1)
    server, args = o.install(work, java, neo)
    world = os.path.join(server, "world")
    with open(os.path.join(suite_jars.JARS, "client", "prepared-dungeon-1710.json"), encoding="utf-8") as f:
        doc = json.load(f)
    for version, path in suite_jars.download(doc, os.path.join(work, "jars")):
        to = os.path.join(server, "mods", "" if version == "." else version)
        os.makedirs(to, exist_ok=True)
        shutil.copy(path, to)
        mod = path
    report, good, s = [], False, None
    say = lambda line: (print(line, flush=True), report.append(line))  # noqa: E731

    def start(jar, n):
        o.use_jar(server, jar)
        return o.Server(server, java, args, os.path.join(work, "report", n + ".log"))

    def land(s):
        s.run(["tick freeze", IN + "forceload add -96 -64 95 47"], what="land")
        asked = [(i, "in magiccrusade:dungeon if loaded %d 80 %d" % (c[0] * 16 + 8, c[1] * 16 + 8)) for i, c in enumerate(CHUNKS)]
        for _ in range(180):
            if len(s.passed(asked, "land")) == len(CHUNKS):
                break
            time.sleep(1)
        else:
            raise RuntimeError("the dungeon was not loaded")
        time.sleep(5)

    def dig(s, commands, what):
        n = sum(int(x) for x in re.findall(r"Successfully filled (\d+) block", s.run(commands, what=what)))
        say("%s: %d blocks dug" % (what, n))
        if not n:
            raise RuntimeError("nothing was dug")
    try:
        s = start(a.old, "1-taken-over")
        s.run(["tick freeze", "gamerule doMobSpawning false", "gamerule randomTickSpeed 0", "gamerule doTileDrops false"], what="rules")
        with zipfile.ZipFile(mod) as z, zipfile.ZipFile(io.BytesIO(z.read("fr/toss/common/world/dungeon/orc_dungeon.zip"))) as y:
            y.extractall(os.path.join(world, "DIM42"))  # as the mod does when a player joins
        land(s)
        s.run(["save-all flush"], what="save")
        whole = saved(world)
        say("%s takes the dungeon over: %d blocks, %d chunks with the mark" % (os.path.basename(a.old), sum(len(b) for b, _ in whole.values()), sum(m for _, m in whole.values())))
        dig(s, [IN + "fill -96 60 -10 95 90 -8 minecraft:air"], "a tunnel through the dungeon")
        dig(s, clear(CLEARED), "chunk %s to the last block" % (CLEARED,))
        s.stop()
        o.freeze_at_start(world)
        dug = saved(world)
        tunnel = [c for c in CHUNKS if c != CLEARED and len(dug[c][0]) < len(whole[c][0])]
        say("chunks with a tunnel in them: %s; %s has %d blocks" % (tunnel, CLEARED, len(dug[CLEARED][0])))
        if LATER not in tunnel or dug[CLEARED][0]:
            raise RuntimeError("the digging is not what this check needs")
        s = start(a.new, "2-opened")
        land(s)
        s.run(["save-all flush"], what="save")
        first = compare(say, "opened by " + os.path.basename(a.new), dug, saved(world))
        dig(s, clear(LATER) + clear(CLEARED), "chunks %s and %s to the last block" % (LATER, CLEARED))
        s.stop()
        then = saved(world)
        s = start(a.new, "3-opened-again")
        land(s)
        s.stop()
        second = compare(say, "opened again", then, saved(world))
        good = set(first) <= {CLEARED} and not second
        say("TUNNELS %s, DUG OUT CHUNKS %s" % ("FILL UP" if set(first) - {CLEARED} else "stay", "COME BACK EACH TIME" if second else "stay from the second start on"))
    except Exception as e:  # the report and the logs are what the run is for
        say("FAILED: %s: %s" % (type(e).__name__, e))
    finally:
        if s is not None:
            s.kill()
        with open(os.path.join(work, "report", "report.txt"), "w", encoding="utf-8") as f:
            f.write("\n".join(report) + "\n")
    return 0 if good else 1


if __name__ == "__main__":
    sys.exit(main())
