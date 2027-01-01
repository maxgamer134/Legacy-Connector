#!/usr/bin/env python3
"""Makes a world with the ORIGINAL game: installs the real Forge server of an old Minecraft, gives it the scenario's mod jars, types commands into its
console and saves (docs/wiki/Original-Worlds.md, "Checked against the original game"). For the client scenarios with an `original:` header; nothing it
makes or downloads is committed.

usage: original_world.py <spec> <world folder> <mod jar>...     <spec>: a name under tools/dev/verify/original/ (<spec>.json)

Java 8 comes from JAVA8_HOME, or JAVA_HOME_8_X64 (GitHub's runners have it). The server only starts with MINECRAFT_EULA=true in the environment.
"""
import collections
import gzip
import hashlib
import http.client
import io
import json
import os
import queue
import re
import shutil
import struct
import subprocess
import sys
import threading
import time
import urllib.request
import zipfile
import zlib

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import original_player  # noqa: E402

HERE = os.path.dirname(os.path.abspath(__file__))
SPECS = os.path.join(HERE, "original")
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(HERE)))
CACHE = os.path.join(ROOT, "test-mods-ci", "original-server")  # gitignored
FORGE = "https://maven.minecraftforge.net/net/minecraftforge/forge/%s/forge-%s-installer.jar"
VERSIONS = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
# Forge 1.7.2 does not start on Java 8 without Forge's own fix for it
JAVA_FIXER = "https://maven.minecraftforge.net/net/minecraftforge/lex/legacyjavafixer/1.0/legacyjavafixer-1.0.jar"
PORT = int(os.environ.get("VERIFY_ORIGINAL_PORT", "25791"))
TRIES, PAUSE = 3, 30  # the download mirrors of the original game and of Forge fail for minutes at a time
CACHE_PREFIX = "original-server-"


class Unavailable(Exception):
    """The original server's files could not be downloaded: nothing was tested."""


def retry(what, action, tries=TRIES, pause=PAUSE):
    for attempt in range(1, tries + 1):
        try:
            return action()
        except (OSError, ValueError, http.client.HTTPException, subprocess.SubprocessError, SystemExit) as e:
            print("original_world: %s failed (try %d of %d): %s" % (what, attempt, tries, e), file=sys.stderr, flush=True)
            error = e
            if attempt < tries:
                time.sleep(pause)
    raise Unavailable("original server could not be downloaded: %s, %d tries, the last: %s" % (what, tries, error))


def fetch(url):
    request = urllib.request.Request(url, headers={"User-Agent": "legacy-connector-tests"})
    with urllib.request.urlopen(request, timeout=120) as response:
        return response.read()


def download(url, path, sha1):
    if not (os.path.isfile(path) and hashlib.sha1(open(path, "rb").read()).hexdigest() == sha1):
        data = fetch(url)
        if hashlib.sha1(data).hexdigest() != sha1:
            raise SystemExit("original_world: %s is not the file its index names (SHA-1 differs)" % url)
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "wb") as f:
            f.write(data)
    return path


# ------------------------------------------------------------------ NBT, only reading

def read_nbt(data):
    stream = io.BytesIO(data)

    def number(fmt):
        return struct.unpack(">" + fmt, stream.read(struct.calcsize(fmt)))[0]

    def text():
        return stream.read(number("H")).decode("utf-8", "replace")

    def payload(kind):
        if 1 <= kind <= 6:
            return number("bhiqfd"[kind - 1])
        if kind == 7:
            return list(stream.read(number("i")))
        if kind == 8:
            return text()
        if kind == 9:
            of = number("b")
            return [payload(of) for _ in range(number("i"))]
        if kind == 10:
            out = {}
            while True:
                of = number("b")
                if of == 0:
                    return out
                name = text()
                out[name] = payload(of)
        if kind in (11, 12):
            count = number("i")
            return [number("i" if kind == 11 else "q") for _ in range(count)]
        raise ValueError("NBT tag %d" % kind)

    kind = number("b")
    text()
    return payload(kind)


def level_dat(world):
    with gzip.open(os.path.join(world, "level.dat"), "rb") as f:
        return read_nbt(f.read())


def item_ids(world):
    """1.7.x: the numbers Forge gave the mods' blocks and items in this world, by "modid:name"."""
    table = level_dat(world).get("FML", {}).get("ItemData", [])
    return {e["K"][1:]: e["V"] for e in table if e["K"][:1] in ("\x01", "\x02")}


def chunk_bytes(world, cx, cz, folder="region"):
    path = os.path.join(world, folder, "r.%d.%d.mca" % (cx >> 5, cz >> 5))
    with open(path, "rb") as f:
        region = f.read()
    at = 4 * ((cx & 31) + (cz & 31) * 32)
    start = int.from_bytes(region[at:at + 3], "big") * 4096
    if not start:
        raise SystemExit("original_world: chunk %d, %d was not saved" % (cx, cz))
    length = int.from_bytes(region[start:start + 4], "big")
    kind, data = region[start + 4], region[start + 5:start + 4 + length]
    return zlib.decompress(data) if kind == 2 else gzip.decompress(data)


def chunk(world, cx, cz):
    return read_nbt(chunk_bytes(world, cx, cz))["Level"]


def saved_at(world, positions):
    """What the original server wrote of the tile entities at these positions, keyed "x,y,z"."""
    out = {}
    for x, y, z in positions:
        for tile in chunk(world, x >> 4, z >> 4).get("TileEntities", []):
            if (tile["x"], tile["y"], tile["z"]) == (x, y, z):
                out["%d,%d,%d" % (x, y, z)] = tile
    return out


# ------------------------------------------------------------------ the server

class Server:
    def __init__(self, java, jar, folder):
        self.lines = queue.Queue()
        self.log = []
        launch = [jar] if jar.startswith("@") else ["-jar", jar]
        self.process = subprocess.Popen([java, "-Xmx2G", "-Dlog4j2.formatMsgNoLookups=true", "-Dfml.queryResult=confirm"] + launch + ["nogui"],
                                        cwd=folder, stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
        threading.Thread(target=self.read, daemon=True).start()

    def read(self):
        for raw in self.process.stdout:
            self.lines.put(raw.decode("utf-8", "replace").rstrip())
        self.lines.put(None)

    def wait(self, pattern, seconds):
        end = time.time() + seconds
        while time.time() < end:
            try:
                line = self.lines.get(timeout=max(1, end - time.time()))
            except queue.Empty:
                break
            if line is None:
                break
            self.log.append(line)
            if re.search(pattern, line):
                return line
        raise SystemExit("original_world: the server did not say %r (its output is above)" % pattern)

    def drain(self):
        while not self.lines.empty():
            line = self.lines.get()
            if line is not None:
                self.log.append(line)

    def show(self):
        """What the server said: its first exception, which names the cause, and its last lines."""
        self.drain()
        first = next((i for i, line in enumerate(self.log) if re.search(r"Exception|Error:|Caused by", line)), None)
        if first is not None and first < len(self.log) - 150:
            print("original_world: the server's first exception:\n%s\n[...]" % "\n".join(self.log[max(0, first - 5):first + 40]))
        print("original_world: the server's last lines:\n%s" % "\n".join(self.log[-150:]), flush=True)

    def send(self, command):
        self.process.stdin.write((command + "\n").encode("utf-8"))
        self.process.stdin.flush()

    def save(self):
        self.send("save-all")
        self.wait(r"Saved the world|Saved the game", 120)
        time.sleep(5)  # 1.7.10 writes the chunks on its own thread


def java8():
    for name in ("JAVA8_HOME", "JAVA_HOME_8_X64"):
        home = os.environ.get(name)
        if home:
            return os.path.join(home, "bin", "java")
    raise SystemExit("original_world: set JAVA8_HOME to a Java 8 (the original servers need it)")


def modern(mc):
    """1.13 on: names in the chunks instead of numbers, and from 1.17 a newer Java."""
    return int(mc.split(".")[1]) >= 13


def java_for(mc):
    if int(mc.split(".")[1]) < 17:
        return java8()
    home = os.environ.get("JAVA17_HOME") or os.environ.get("JAVA_HOME_17_X64")
    if not home:
        raise SystemExit("original_world: set JAVA17_HOME to a Java 17 (Forge %s needs it)" % mc)
    return os.path.join(home, "bin", "java")


def install(mc, forge):
    folder = os.path.join(CACHE, forge)
    jar_name = re.compile(r"forge-%s.*(universal)?\.jar$" % re.escape(mc))
    # from 1.17 the installer leaves an argument file for Java instead of a jar
    arguments = "libraries/net/minecraftforge/forge/%s/unix_args.txt" % forge
    new = int(mc.split(".")[1]) >= 17
    done = os.path.join(folder, "installed")  # written when the installer finished: a broken one leaves jars too

    def launch():
        if new:
            return "@" + arguments if os.path.isfile(os.path.join(folder, arguments)) else None
        found = [n for n in os.listdir(folder) if jar_name.match(n) and "installer" not in n] if os.path.isdir(folder) else []
        return os.path.join(folder, sorted(found)[0]) if found else None

    if os.path.isfile(done) and launch():
        return folder, launch()
    java = java_for(mc)

    def once():
        os.makedirs(folder, exist_ok=True)
        url = FORGE % (forge, forge)
        installer = download(url, os.path.join(CACHE, "forge-%s-installer.jar" % forge), fetch(url + ".sha1").decode().strip())
        if not new:
            # the old installers fetch the game from an address that is gone; they keep a jar that is there already
            versions = json.loads(fetch(VERSIONS))["versions"]
            entry = next(v for v in versions if v["id"] == mc)
            server = json.loads(fetch(entry["url"]))["downloads"]["server"]
            download(server["url"], os.path.join(folder, "minecraft_server.%s.jar" % mc), server["sha1"])
        subprocess.run([java, "-jar", os.path.abspath(installer), "--installServer"], cwd=folder, check=True, timeout=900)
        if not launch():
            raise OSError("the installer left no server: %s" % os.listdir(folder))

    retry("Forge %s" % forge, once)
    open(done, "w").close()
    return folder, launch()


def plan_of(spec):
    with open(os.path.join(SPECS, spec + ".json"), encoding="utf-8") as f:
        return json.load(f)


def cache_key(specs):
    """(key, prefix) of the Actions cache that holds these specs' installed servers: the Forge versions and their installers' hashes. When the
    hashes cannot be asked for, the key matches nothing and the prefix restores what was saved before."""
    forges = sorted({plan_of(spec)["forge"] for spec in specs})
    prefix = CACHE_PREFIX + "_".join(forges) + "-"
    try:
        hashes = retry("the installers' hashes", lambda: [fetch(FORGE % (f, f) + ".sha1").decode().strip() for f in forges])
    except Unavailable:
        return prefix + "unknown", prefix
    return prefix + hashlib.sha1(" ".join(hashes).encode()).hexdigest()[:12], prefix


# 1.7.10 to 1.12.2 biome numbers, as the present game names them
BIOMES = dict(enumerate((
    "ocean plains desert windswept_hills forest taiga swamp river nether_wastes the_end frozen_ocean frozen_river snowy_plains snowy_plains "
    "mushroom_fields mushroom_fields beach desert forest taiga windswept_hills jungle jungle sparse_jungle deep_ocean stony_shore snowy_beach "
    "birch_forest birch_forest dark_forest snowy_taiga snowy_taiga old_growth_pine_taiga old_growth_pine_taiga windswept_forest savanna "
    "savanna_plateau badlands wooded_badlands badlands").split()))
BIOMES.update({129: "sunflower_plains", 130: "desert", 131: "windswept_gravelly_hills", 132: "flower_forest", 133: "taiga", 134: "swamp",
               140: "ice_spikes", 149: "jungle", 151: "sparse_jungle", 155: "old_growth_birch_forest", 156: "old_growth_birch_forest",
               157: "dark_forest", 158: "snowy_taiga", 160: "old_growth_spruce_taiga", 161: "old_growth_spruce_taiga",
               162: "windswept_gravelly_hills", 163: "windswept_savanna", 164: "windswept_savanna", 165: "eroded_badlands",
               166: "wooded_badlands", 167: "badlands"})


def nibble(array, i):
    return array[i >> 1] >> (4 * (i & 1)) & 15


def columns(level):
    """[x, z, top y, block number, metadata, biome name] of the columns x, z = 2, 6, 10, 14 of a chunk (the points its biomes are taken at)."""
    sections = {s["Y"]: s for s in level.get("Sections", [])}
    biomes, out = level.get("Biomes"), []
    for z in (2, 6, 10, 14):
        for x in (2, 6, 10, 14):
            for y in range(255, -1, -1):
                section = sections.get(y >> 4)
                if section is None:
                    continue
                i = (y & 15) << 8 | z << 4 | x
                number = section["Blocks"][i] | (nibble(section["Add"], i) << 8 if "Add" in section else 0)
                if number:
                    biome = biomes[z << 4 | x] if biomes else -1
                    out.append([level["xPos"] * 16 + x, level["zPos"] * 16 + z, y, number, nibble(section["Data"], i), BIOMES.get(biome, "")])
                    break
    return out


def saved_chunks(world):
    """The chunk positions the region files hold."""
    for name in sorted(os.listdir(os.path.join(world, "region"))):
        match = re.match(r"r\.(-?\d+)\.(-?\d+)\.mca$", name)
        if not match:
            continue
        with open(os.path.join(world, "region", name), "rb") as f:
            table = f.read(4096)
        for i in range(len(table) // 4):
            if any(table[4 * i:4 * i + 4]):
                yield int(match.group(1)) * 32 + i % 32, int(match.group(2)) * 32 + i // 32


def survey(world, base, radius):
    """What the original game saved of the chunks around the spawn, and how far the saved world goes in +x at the spawn."""
    cx, cz = base[0] >> 4, base[1] >> 4
    present = set(saved_chunks(world))
    out = []
    for z in range(cz - radius, cz + radius + 1):
        for x in range(cx - radius, cx + radius + 1):
            if (x, z) in present:
                out += columns(chunk(world, x, z))
    return {"columns": out, "border": max(x for x, z in present if z == cz), "base": base}


def names(world):
    """The mods' names by the numbers this world gave its blocks: 1.7.x marks them in one list, later versions keep a list a registry."""
    fml = level_dat(world).get("FML", {})
    out = {e["V"]: e["K"][1:] for e in fml.get("ItemData", []) if e["K"][:1] == "\x01"}
    for e in fml.get("Registries", {}).get("minecraft:blocks", {}).get("ids", []):
        out[e["V"]] = e["K"]
    return {number: name for number, name in out.items() if not name.startswith("minecraft:")}


def stacks(tag):
    """The stacks anywhere below a saved tag, as "slot=id:damage xcount"."""
    if isinstance(tag, list):
        return [s for e in tag for s in stacks(e)]
    if not isinstance(tag, dict):
        return []
    own = ["%s=%s:%s x%s" % (tag.get("Slot", "-"), tag["id"], tag.get("Damage", 0), tag["Count"])] if "id" in tag and "Count" in tag else []
    return own + [s for e in tag.values() for s in stacks(e)]


def mod_biomes(world, level):
    """The cells of a populated chunk (z * 4 + x of 4x4 columns) whose biome, sampled where the game's upgrade samples it, is a mod's, with its number."""
    fml = level_dat(world).get("FML", {})
    named = {e["V"]: e["K"] for e in fml.get("Registries", {}).get("minecraft:biomes", {}).get("ids", [])}
    biomes = list(level.get("Biomes", []))
    out = []
    for cell in range(16 if len(biomes) == 256 else 0):
        number = biomes[((cell >> 2) * 4 + 2) * 16 + (cell & 3) * 4 + 2] & 255
        # 1.7.10 saved no names: above the game's own numbers, and not one of its mutated ones
        if not named.get(number, "").startswith("minecraft:") if number in named else number >= 40 and not 128 <= number <= 167:
            out.append([cell, number])
    return out


def census(world, base, radius, folder=None):
    """Everything countable the original game saved in the populated chunks around the spawn: where each mod block is, every tile entity with the
    stacks in it, and the mods' entities."""
    cx, cz = base[0] >> 4, base[1] >> 4
    mods, regions = names(world), os.path.join(world, folder) if folder else world  # a mod's dimension has its own region folder
    present = set(saved_chunks(regions))
    order = sorted(set(mods.values()))
    chunks, tiles, entities, with_entities, biomes, loose, loose_chunks = [], {}, collections.Counter(), [], [], [], []
    for z in range(cz - radius, cz + radius + 1):
        for x in range(cx - radius, cx + radius + 1):
            if (x, z) not in present:
                continue
            level = chunk(regions, x, z)
            if not level.get("TerrainPopulated"):
                continue  # the game would still decorate it, as it would have done there
            # a mod block: its place in the chunk (y, z, x) times 1024, plus its name's index
            placed, metas = [], []
            for section in level.get("Sections", []):
                for i, low in enumerate(section["Blocks"]):
                    number = low | (nibble(section["Add"], i) << 8 if "Add" in section else 0)
                    if number in mods:
                        placed.append((section["Y"] << 12 | i) * 1024 + order.index(mods[number]))
                        metas.append(nibble(section["Data"], i))
            chunks.append([x, z, placed, metas])
            biomes.extend([x, z, cell, number] for cell, number in mod_biomes(world, level))
            for tile in level.get("TileEntities", []):
                tiles["%d,%d,%d" % (tile["x"], tile["y"], tile["z"])] = [tile.get("id", ""), stacks(tile)]
            for entity in level.get("Entities", []):
                name = entity.get("id", "")
                if "Item" in entity and name in ("Item", "ItemFrame", "minecraft:item", "minecraft:item_frame"):
                    loose.append([name, entity["Pos"], stacks(entity["Item"])[0]])
                    if [x, z] not in loose_chunks:
                        loose_chunks.append([x, z])
                if "." in name or ":" in name and not name.startswith("minecraft:"):
                    entities[name] += 1
                    if [x, z] not in with_entities:
                        with_entities.append([x, z])
    return {"chunks": chunks, "names": order, "tiles": tiles, "entities": entities, "with_entities": with_entities, "biomes": biomes, "loose": loose, "loose_chunks": loose_chunks}


def fill(command, ids, base):
    """<modid:name> becomes the number this world gave the name, <x+n> and <z+n> a place counted from the spawn chunk's corner."""
    def number(match):
        if match.group(1) not in ids:
            raise SystemExit("original_world: the world has no %s; it has %s" % (match.group(1), sorted(ids)[:80]))
        return str(ids[match.group(1)])

    command = re.sub(r"<([xz])\+(\d+)>", lambda m: str(base[m.group(1) == "z"] + int(m.group(2))), command)
    return re.sub(r"<([\w|]+:[\w.]+)>", number, command)


def start(folder, jar, before, java=None):
    """A started server; `before` is the one whose output it goes on with."""
    server = Server(java or java8(), jar if jar.startswith("@") else os.path.basename(jar), folder)
    if before is not None:
        server.log = before.log
    try:
        server.wait(r"Done \(", 600)
    except BaseException:
        server.show()
        if server.process.poll() is None:
            server.process.kill()
        raise
    return server


def stop(server):
    server.send("stop")
    server.process.wait(180)
    server.drain()


def join(server, mc, plan, ids, base):
    """A player joins the original server, is given things by the plan's commands, and leaves: the server writes its player file."""
    player = original_player.Player(mc, PORT, plan["name"])
    try:
        if not player.joined.wait(120) or player.failed:
            raise SystemExit("original_world: the player did not get into the original server: %s" % player.failed)
        time.sleep(5)
        for command in plan["commands"]:
            if command == "use":
                player.use()
            elif command.startswith("place "):
                player.place(*(int(v) for v in command.split()[1:]))
            else:
                server.send(fill(command, ids, base))
            time.sleep(2)
        time.sleep(5)
        server.save()
        if player.failed:
            raise SystemExit("original_world: the player was put out of the original server: %s" % player.failed)
    finally:
        player.leave()
    time.sleep(5)


MOB = {"y": r"Pos:\[(?:0:)?[^,]+,(?:1:)?(-?[\d.E-]+)d?", "vy": r"Motion:\[(?:0:)?[^,]+,(?:1:)?(-?[\d.E-]+)d?", "air": r"\bAir:(-?\d+)", "health": r"\bHealth:([\d.]+)",
       "fire": r"\bFire:(-?\d+)", "ground": r"\bOnGround:(\d)"}


def seen_by_command(server, tag):
    """1.9 and later: what /entitydata says of the tagged mob, with the world's time (typed together, both are answered in one tick)."""
    server.send("time query gametime\nentitydata @e[tag=%s] {}" % tag)
    time_line = server.wait(r"Time is \d+", 20)
    line = server.wait(r"data tag did not change|cannot be found|not found|found nothing|Entity .* does not", 20)
    if "did not change" not in line:
        return None
    # riders and the mod's own data come after or inside; the mob's own values are the ones outside of nested tags
    flat, depth = [], 0
    for c in line[line.index("{") + 1:]:
        depth += c == "{"
        if not depth:
            flat.append(c)
        depth -= c == "}"
    text = "".join(flat)
    found = {key: re.search(pattern, text) for key, pattern in MOB.items()}
    return dict({key: float(m.group(1)) for key, m in found.items() if m}, t=int(re.search(r"Time is (\d+)", time_line).group(1)))


def entities_near(world, base):
    """The saved entities of the chunk at the base and the ones around it: a mob walks out of its chunk while it is watched."""
    out = []
    for cx in range((base[0] >> 4) - 1, (base[0] >> 4) + 2):
        for cz in range((base[1] >> 4) - 1, (base[1] >> 4) + 2):
            try:
                out += chunk(world, cx, cz).get("Entities", [])
            except (SystemExit, FileNotFoundError):  # not saved: nothing is in it
                pass
    return out


def seen_by_saving(server, world, base, tag):
    """Older versions have no such command: what a save writes of the mob whose custom name is the tag."""
    server.save()
    now = level_dat(world)["Data"]["Time"]
    for entity in entities_near(world, base):
        while entity is not None:  # a rider is saved with its mount inside
            if entity.get("CustomName") == tag:
                return {"y": entity["Pos"][1], "vy": entity["Motion"][1], "air": entity.get("Air"), "health": entity.get("HealF", entity.get("Health")),
                        "fire": entity.get("Fire"), "ground": entity.get("OnGround"), "t": now}
            entity = entity.get("Riding")
    return None


def watch(server, world, plan, ids, base):
    """Mobs of the mods in the original game: for each watch its commands, then what its mob is like, again and again for some seconds."""
    out = {}
    player = original_player.Player(plan["mc"], PORT, "Watcher")  # a world without a player stops its entities after 300 ticks
    try:
        if not player.joined.wait(120) or player.failed:
            raise SystemExit("original_world: the player did not get into the original server: %s" % player.failed)
        time.sleep(3)
        for w in plan["watch"]:
            for command in w.get("commands", []):
                server.send(fill(command, ids, base))
                time.sleep(0.02)
            end = time.time() + w["seconds"]
            samples = []
            while time.time() < end:
                seen = seen_by_saving(server, world, base, w["mob"]) if plan["mc"].startswith("1.7") else seen_by_command(server, w["mob"])
                if seen:
                    samples.append(seen)
                time.sleep(w.get("every", 0.05))
            out[w["name"]] = samples
            print("original_world: watched %s: %d samples, first %s last %s" % (w["name"], len(samples), samples[:3], samples[-3:]))
            if not samples:
                near = ""
                if plan["mc"].startswith("1.7"):
                    near = "; saved there: " + ", ".join("%s %s at %s%s" % (e.get("id"), e.get("CustomName"), [round(p, 1) for p in e["Pos"]], " riding" if "Riding" in e else "")
                                                         for e in entities_near(world, base))
                raise SystemExit("original_world: nothing was seen of the mob %s (%s)%s" % (w["mob"], w["name"], near))
        if player.failed:
            raise SystemExit("original_world: the player was put out of the original server: %s" % player.failed)
    finally:
        player.leave()
    return out


def fresh(folder, jars, level_type, seed):
    """An installed server without a world, with these mods."""
    for name in ("mods", "config", "world", "logs"):
        shutil.rmtree(os.path.join(folder, name), ignore_errors=True)
    os.makedirs(os.path.join(folder, "mods"))
    for mod in jars:
        shutil.copy2(mod, os.path.join(folder, "mods"))
    if os.path.basename(folder).startswith("1.7.2-"):
        fixer = retry("the Java fix for Forge 1.7.2", lambda: download(JAVA_FIXER, os.path.join(CACHE, "legacyjavafixer-1.0.jar"),
                                                                     fetch(JAVA_FIXER + ".sha1").decode().strip()))
        shutil.copy2(fixer, os.path.join(folder, "mods"))
    with open(os.path.join(folder, "eula.txt"), "w") as f:
        f.write("eula=true\n")
    with open(os.path.join(folder, "server.properties"), "w") as f:
        f.write("level-type=%s\nlevel-seed=%s\nserver-port=%d\nserver-ip=127.0.0.1\nonline-mode=false\ngamemode=1\nspawn-protection=0\n"
                "view-distance=4\nenable-command-block=true\nnetwork-compression-threshold=-1\n" % (level_type, seed, PORT))


def write_config(spec, folder):
    """The spec's settings of the mods (`config`: file name to its lines), in the original server's game folder and in the client's."""
    with open(os.path.join(SPECS, spec + ".json"), encoding="utf-8") as f:
        files = json.load(f).get("config", {})
    for name, lines in files.items():
        path = os.path.join(folder, "config", name)
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", encoding="utf-8", newline="\n") as f:
            f.write("\n".join(lines) + "\n")


def melt_agent(folder, java):
    """original/MeltDump.java as a Java agent, compiled by the original server's own Java."""
    jar = os.path.abspath(os.path.join(folder, "melt-dump.jar"))
    if not os.path.exists(jar):
        made = os.path.join(folder, "melt-dump")
        os.makedirs(made, exist_ok=True)
        subprocess.run([os.path.join(os.path.dirname(java), "javac"), "-d", made, os.path.join(SPECS, "MeltDump.java")], check=True)
        with zipfile.ZipFile(jar, "w") as z:
            z.writestr("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\r\nPremain-Class: MeltDump\r\n\r\n")
            for n in os.listdir(made):
                z.write(os.path.join(made, n), n)
    return jar


def starts(folder, jar, java, plan):
    """Starts the original server several times and counts the lines of its debug.log that match: does the original itself come to the same result each time?"""
    seen = []
    for n in range(plan["count"]):
        out = os.path.abspath(os.path.join(folder, "melts-%d.txt" % (n + 1)))
        agent = melt_agent(folder, java)
        os.environ["JAVA_TOOL_OPTIONS"] = "-javaagent:%s=%s" % (agent, out)
        try:
            server = start(folder, jar, None, java)
        finally:
            del os.environ["JAVA_TOOL_OPTIONS"]
        open(out + ".go", "w").close()
        for _ in range(60):
            if os.path.exists(out):
                break
            time.sleep(2)
        with open(out, encoding="utf-8") as f:
            recipes = f.read().split("\n")[:-1]
        print("original_world: start %d recipes %d: %s" % (n + 1, len(recipes), " || ".join(recipes)), flush=True)
        live = subprocess.run([os.path.join(os.path.dirname(java), "jcmd"), str(server.process.pid), "GC.class_histogram"], capture_output=True, text=True).stdout
        print("original_world: start %d: %s" % (n + 1, ["%s %s" % (r.split()[3].rsplit(".", 1)[-1], r.split()[1]) for r in live.splitlines()
                                                         if re.search(plan["live"], r)] or live[:300]), flush=True)
        stop(server)
        with open(os.path.join(folder, "logs", "debug.log"), encoding="utf-8", errors="replace") as f:
            found = [m for m in (re.search(plan["line"], line) for line in f) if m]
        seen.append({(m.group(1), m.group(2)) for m in found})
        kinds = collections.Counter(m.group(2) for m in found)
        print("original_world: start %d: %d lines, %s" % (n + 1, len(found), sorted(kinds.items())), flush=True)
    for n, other in enumerate(seen[1:], 2):
        print("original_world: start %d against 1: %d only in 1 %s, %d only in %d %s" % (n, len(seen[0] - other), sorted(seen[0] - other)[:40], len(other - seen[0]), n,
                                                                                        sorted(other - seen[0])[:40]), flush=True)
    raise SystemExit("original_world: measured, nothing more to do")


def build(spec, destination, jars):
    if os.environ.get("MINECRAFT_EULA") != "true":
        raise SystemExit("original_world: the original server needs MINECRAFT_EULA=true (https://aka.ms/MinecraftEULA)")
    with open(os.path.join(SPECS, spec + ".json"), encoding="utf-8") as f:
        plan = json.load(f)
    if "maps" in plan:
        import original_biomes  # it uses this module
        return original_biomes.build(plan, destination)
    folder, jar = install(plan["mc"], plan["forge"])
    fresh(folder, jars, plan["level-type"], plan["seed"])
    write_config(spec, folder)
    world = os.path.join(folder, "world")
    java = java_for(plan["mc"])
    if "starts" in plan:
        return starts(folder, jar, java, plan["starts"])
    server = start(folder, jar, None, java)
    try:
        if "spawn" in plan:
            # spawn chunks are what stays loaded without a player, and a new world's spawn can be anywhere: set it, and start again
            server.send("setworldspawn %d %d %d" % tuple(plan["spawn"]))
            time.sleep(2)
            server.save()
            stop(server)
            server = start(folder, jar, server, java)
        server.save()
        ids = item_ids(world) if plan["mc"].startswith("1.7") else {}
        data = level_dat(world)["Data"]
        base = [data["SpawnX"] >> 4 << 4, data["SpawnZ"] >> 4 << 4]
        for command in plan["commands"]:
            if command.startswith("wait "):
                time.sleep(int(command[5:]))
                continue
            server.send(fill(command, ids, base))
            time.sleep(1)
        time.sleep(10)
        watched = watch(server, world, plan, ids, base) if "watch" in plan else None
        if "player" in plan:
            join(server, plan["mc"], plan["player"], ids, base)
        server.save()
        stop(server)
    except BaseException:
        server.show()
        raise
    finally:
        if server.process.poll() is None:
            server.process.kill()
    server.drain()
    said = [line for line in server.log if re.search(r"Block placed|placed|has the following|[Ss]ummoned|Changed the block|<--|Unknown|Incorrect argument|Unable|Cannot|Invalid|Usage|[Ee]rror|Exception", line)]
    print("original_world: the original server said:\n%s" % "\n".join(said[-60:]))
    if modern(plan["mc"]):
        for x, z in ((0, 0), (1, 0), (0, 1), (1, 1)):
            # from 1.17 entities have region files of their own
            folder_of = "entities" if int(plan["mc"].split(".")[1]) >= 17 else "region"
            try:
                saved = read_nbt(chunk_bytes(world, x, z, folder_of))
            except (OSError, SystemExit, KeyError, ValueError):
                continue
            for entity in saved.get("Entities", saved.get("Level", {}).get("Entities", [])):
                print("original_world: the original saved %s %s" % (entity.get("id"), {k: v for k, v in entity.items()
                                                                     if k in ("Item", "HandItems", "ForgeData", "ForgeCaps", "Attributes", "CustomName", "Pos")}))
    if modern(plan["mc"]):
        level = read_nbt(chunk_bytes(world, 0, 0))
        level = level.get("Level", level)
        for tile in level.get("TileEntities", level.get("block_entities", [])):
            print("original_world: the original saved the block entity %s at %s,%s,%s %s" % (tile.get("id"), tile.get("x"), tile.get("y"), tile.get("z"),
                  str({k: v for k, v in tile.items() if k not in ("id", "x", "y", "z")})[:600]))
    positions = [tuple(p) for p in plan.get("tiles", [])]
    try:
        tiles = saved_at(world, positions)
    except SystemExit:
        server.show()
        raise
    missing = [p for p in positions if "%d,%d,%d" % p not in tiles]
    if missing:
        server.show()
        raise SystemExit("original_world: the original server saved no tile entity at %s" % missing)
    extra = survey(world, base, plan["sample"]) if "sample" in plan else {}
    if "census" in plan:
        extra["census"] = census(world, base, plan["census"], plan.get("dimension"))
        counted = extra["census"]
        print("original_world: %d chunks, %d mod blocks of %d names, %d tile entities, mod entities %s"
              % (len(counted["chunks"]), sum(len(c[2]) for c in counted["chunks"]), len(counted["names"]), len(counted["tiles"]),
                 dict(counted["entities"])))
        print("original_world: %d cells of mods' biomes" % len(counted["biomes"]))
    if watched is not None:
        extra["watched"] = watched
    extra["blocks"] = [[base[0] + x, y, base[1] + z, name, states] for x, y, z, name, states in plan.get("blocks", [])]
    shutil.rmtree(destination, ignore_errors=True)
    shutil.copytree(world, destination, ignore=shutil.ignore_patterns("session.lock"))
    # the chunks as the original server wrote them, for the scenario that compares them with what is made of them
    counted_chunks = {tuple(c) for key in ("with_entities", "loose_chunks") for c in extra.get("census", {}).get(key, [])}
    if "nbt" in plan:
        # places counted from the spawn chunk's corner, as <x+n> in the commands, whose whole tile entity the scenario compares (original/nbtdiff.js)
        extra["nbt"] = [[base[0] + x, y, base[1] + z] for x, y, z in plan["nbt"]]
        counted_chunks |= {(x >> 4, z >> 4) for x, _, z in extra["nbt"]}
        for script in ("nbtdiff.js", "datacheck.js"):
            shutil.copy2(os.path.join(SPECS, script), destination)
        # what mods saved outside the chunks: the files of the world that are not the game's regions
        files = sorted(os.path.relpath(os.path.join(at, name), world).replace(os.sep, "/")
                       for at, _, names in os.walk(world) for name in names if not name.endswith((".mca", ".lock")))
        print("original_world: files of the world: %s" % files)
        for name in files:
            if name.endswith(".dat") and not name.startswith(("level", "DIM")) and not name.lower().startswith(("data/village", "forcedchunks")):
                try:
                    with gzip.open(os.path.join(world, name)) as f:
                        print("original_world: %s holds %s" % (name, str(read_nbt(f.read()))[:900]))
                except Exception as e:  # not an NBT file: only its name is of interest
                    print("original_world: %s is not read (%s)" % (name, e))
    for x, z in [] if "dimension" in plan else sorted(counted_chunks):
        with gzip.open(os.path.join(destination, "original-chunk-%d.%d.nbt" % (x, z)), "wb") as f:
            f.write(chunk_bytes(world, x, z))
    if "player" in plan:
        files = [f for f in os.listdir(os.path.join(world, "playerdata")) if f.endswith(".dat")]
        if len(files) != 1:
            raise SystemExit("original_world: the original server wrote the player files %s" % files)
        shutil.copy2(os.path.join(world, "playerdata", files[0]), os.path.join(destination, "original-player.dat"))
        with gzip.open(os.path.join(world, "playerdata", files[0])) as f:
            print("original_world: the player the original server saved has %s" % sorted(read_nbt(f.read())))
        worn = os.path.join(world, "playerdata", plan["player"]["name"] + ".baub")
        if os.path.isfile(worn):
            with gzip.open(worn) as f:
                print("original_world: worn in Baubles slots %s" % read_nbt(f.read()))
    with open(os.path.join(destination, "expected.json"), "w", encoding="utf-8") as f:
        json.dump(dict(extra, tiles=tiles, ids={str(v): k for k, v in ids.items()}), f)
    print("original_world: %s written, the original server's tile entities: %s" % (destination, json.dumps(tiles)[:3000]))
    if "control" in plan:
        control(folder, jar, server, plan, world, base, extra["census"])


def control(folder, jar, before, plan, world, base, counted):
    """The original game keeps playing the world it saved, a player standing in it: what of the mod blocks it removes by itself in that time."""
    properties = os.path.join(folder, "server.properties")
    with open(properties) as f:
        text = f.read()
    with open(properties, "w") as f:
        f.write(text.replace("view-distance=4\n", "view-distance=10\n"))
    server = start(folder, jar, before)
    try:
        player = original_player.Player(plan["mc"], PORT, "Watcher")
        try:
            if not player.joined.wait(120) or player.failed:
                raise SystemExit("original_world: control: the player did not get in: %s" % player.failed)
            time.sleep(plan["control"])
            server.save()
        finally:
            player.leave()
        stop(server)
    except BaseException:
        server.show()
        raise
    finally:
        if server.process.poll() is None:
            server.process.kill()
    later = {(x, z): set(placed) for x, z, placed, _ in census(world, base, plan["census"])["chunks"]}
    gone, total = collections.Counter(), collections.Counter()
    for x, z, placed, _ in counted["chunks"]:
        if (x, z) not in later:
            continue
        for code in placed:
            name = counted["names"][code % 1024]
            total[name] += 1
            if code not in later[(x, z)]:
                gone[name] += 1
    print("original_world: control: after %d more seconds the original server has removed %d of %d mod blocks: %s"
          % (plan["control"], sum(gone.values()), sum(total.values()), {n: "%d/%d" % (c, total[n]) for n, c in gone.most_common()}))


if __name__ == "__main__":
    if len(sys.argv) < 3:
        raise SystemExit(__doc__)
    build(sys.argv[1], sys.argv[2], sys.argv[3:])
