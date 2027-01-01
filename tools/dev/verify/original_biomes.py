"""The biome maps the ORIGINAL game makes without mods, for original_world.py specs with "maps" (docs/wiki/Original-Worlds.md, "Biome maps"): its server
generates the 25x25 chunks around several spawn points of several seeds, and the biome numbers are read out of the region files."""
import base64
import json
import os
import shutil
import time
import zlib

import original_world as world

SIDE, NONE = 25 * 16, 255  # blocks a side of a map; a column the server did not save


def biome_map(saved, spawn):
    """The biome numbers of the chunks around a spawn point, row by row (z, then x), and the map's lowest x and z."""
    cx, cz = (spawn[0] >> 4) - 12, (spawn[1] >> 4) - 12
    present = set(world.saved_chunks(saved))
    out = bytearray([NONE]) * (SIDE * SIDE)
    for z in range(25):
        for x in range(25):
            if (cx + x, cz + z) not in present:
                continue
            biomes = bytes(world.chunk(saved, cx + x, cz + z).get("Biomes", []))
            for row in range(16 if len(biomes) == 256 else 0):
                at = (z * 16 + row) * SIDE + x * 16
                out[at:at + 16] = biomes[row * 16:row * 16 + 16]
    return bytes(out), cx * 16, cz * 16


def build(plan, destination):
    folder, jar = world.install(plan["mc"], plan["forge"])
    saved = os.path.join(folder, "world")
    shutil.rmtree(destination, ignore_errors=True)
    os.makedirs(destination)
    maps = []
    for wanted in plan["maps"]:
        world.fresh(folder, [], wanted["level-type"], wanted["seed"])
        for spawn in [None] + wanted["spawns"]:  # None: where the game itself puts the spawn
            server = world.start(folder, jar, None)
            try:
                if spawn is not None:  # the chunks around the spawn are made when a server starts
                    server.send("setworldspawn %d 90 %d" % tuple(spawn))
                    time.sleep(2)
                    server.save()
                    world.stop(server)
                    server = world.start(folder, jar, server)
                server.save()
                world.stop(server)
            except BaseException:
                server.show()
                raise
            finally:
                if server.process.poll() is None:
                    server.process.kill()
            data = world.level_dat(saved)["Data"]
            cells, x, z = biome_map(saved, (data["SpawnX"], data["SpawnZ"]))
            name = "biomes-%d.bin" % len(maps)
            with open(os.path.join(destination, name), "wb") as f:
                f.write(cells)
            maps.append({"file": name, "seed": wanted["seed"], "type": wanted["level-type"], "x": x, "z": z, "side": SIDE,
                         "saved": len(cells) - cells.count(NONE)})
            # the numbers in the log too: that is what a comparison outside the game reads
            print("original_biomes: %s %s %d %s %d %d %d %s" % (plan["mc"], name, wanted["seed"], wanted["level-type"], x, z, SIDE,
                                                                base64.b64encode(zlib.compress(cells, 9)).decode()), flush=True)
    with open(os.path.join(destination, "expected.json"), "w", encoding="utf-8") as f:
        json.dump({"maps": maps}, f)
