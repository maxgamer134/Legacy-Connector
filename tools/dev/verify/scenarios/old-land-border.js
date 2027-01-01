// helpers of old-land-border-*.txt (loaded once with load(...)); mc, server and log are the control bindings
var LB = (function () {
    var J = Java.type, BP = J("net.minecraft.core.BlockPos"), Blocks = J("net.minecraft.world.level.block.Blocks");
    var KEEP = 2, AREAS = { whole: [313, 313], cut: [-313, 313] }; // the middle chunk of each area; the player's land is the 5x5 chunks around it
    var stone = /^(stone|granite|diorite|andesite|deepslate|tuff)$/, ore = /^(dirt|gravel|granite|diorite|andesite|tuff|clay|(deepslate_)?[a-z]+_ore|infested_[a-z]+)$/;
    var shelves = [200, 210], folder = null, before = {};

    function onServer(f) {
        var Supplier = J("java.util.function.Supplier");
        return server.submit(new Supplier({ get: function () { try { return f(); } catch (e) { return "error: " + e + " " + (e.stack || ""); } } })).get();
    }
    function each(area, r, f) { for (var x = -r; x <= r; x++) for (var z = -r; z <= r; z++) f(AREAS[area][0] + x, AREAS[area][1] + z, x, z); }
    function name(state) { return String(J("net.minecraft.core.registries.BuiltInRegistries").BLOCK.getKey(state.getBlock()).getPath()); }
    function runs(mod, x, z) { var n = J("lctest.reach" + mod + ".LcMarks").RUNS.get(x + "," + z); return n == null ? 0 : n; }

    return {
        late: function (on) {
            var values = J("org.kylebeep.legacyconnector.core.LegacyConfig").class.getDeclaredMethod("values");
            values.setAccessible(true);
            values.invoke(null).setProperty("worldgen.latePopulation", on ? "true" : "false");
            return "LATE " + J("org.kylebeep.legacyconnector.core.LegacyConfig").latePopulation();
        },
        // dx, dz: chunks from the area's middle
        go: function (area, dx, dz) { return onServer(function () {
            var p = server.getPlayerList().getPlayers().get(0);
            p.setGameMode(J("net.minecraft.world.level.GameType").SPECTATOR);
            p.teleportTo(server.overworld(), (AREAS[area][0] + dx) * 16 + 8.5, 290.0, (AREAS[area][1] + dz) * 16 + 8.5, 0.0, 90.0);
            return "WENT " + area + " " + dx + " " + dz;
        }); },
        // the 7x7 chunks around the player are finished: so those up to 4 away have their features, and what waited in the 7x7 has run
        full: function () { return onServer(function () {
            var level = server.overworld(), at = server.getPlayerList().getPlayers().get(0).chunkPosition(), n = 0;
            for (var x = -3; x <= 3; x++) for (var z = -3; z <= 3; z++) if (level.getChunkSource().getChunkNow(at.x + x, at.z + z) != null) n++;
            return (n == 49 ? "FULL " : "MISSING ") + n;
        }); },
        // the player's land: a gold floor at both heights over the 5x5 chunks up to their edge, and a copy of every block as it is now
        build: function (area) { return onServer(function () {
            var level = server.overworld(), kept = {}, gold = 0, shelf = 0;
            each(area, KEEP, function (cx, cz) {
                var c = level.getChunk(cx, cz);
                shelves.forEach(function (y) {
                    for (var x = 0; x < 16; x++) for (var z = 0; z < 16; z++) {
                        var p = new BP(cx * 16 + x, y, cz * 16 + z);
                        if (name(c.getBlockState(p)) == "bookshelf") shelf++;
                        level.setBlock(p, Blocks.GOLD_BLOCK.defaultBlockState(), 2);
                        gold++;
                    }
                });
                var sections = [];
                for (var i = 0; i < c.getSectionsCount(); i++) sections.push(c.getSection(i).hasOnlyAir() ? null : c.getSection(i).getStates().copy());
                kept[cx + "," + cz] = sections;
            });
            before[area] = kept;
            return "BUILT " + area + " gold " + gold + " over shelves " + shelf;
        }); },
        // the world's folder gets a name the scenario can open; asked before the world is left
        leave: function () {
            folder = server.getWorldPath(J("net.minecraft.world.level.storage.LevelResource").ROOT).normalize().toFile();
            return "WORLD " + folder.isDirectory();
        },
        // the world is closed: of the area "cut" only the player's land stays in the region files, as after a map tool deleted the rest
        cut: function () {
            var File = J("java.io.File"), Raf = J("java.io.RandomAccessFile"), to = new File(folder.getParentFile(), "lcborder"), gone = 0, left = 0;
            J("java.nio.file.Files").move(folder.toPath(), to.toPath());
            each("cut", 14, function (cx, cz, x, z) {
                var file = new File(to, "region/r." + (cx >> 5) + "." + (cz >> 5) + ".mca");
                if (!file.isFile()) return;
                var raf = new Raf(file, "rw");
                try {
                    raf.seek(4 * ((cx & 31) + (cz & 31) * 32));
                    if (raf.readInt() == 0) return;
                    if (Math.abs(x) <= KEEP && Math.abs(z) <= KEEP) { left++; return; }
                    raf.seek(4 * ((cx & 31) + (cz & 31) * 32));
                    raf.writeInt(0);
                    gone++;
                } finally { raf.close(); }
            });
            ["1710", "1122"].forEach(function (mod) { J("lctest.reach" + mod + ".LcMarks").RUNS.clear(); });
            return "CUT " + (gone > 24 ? "ring gone" : "only " + gone) + ", left " + left;
        },
        // Every block of the player's land against the copy; water and lava may run on their own. The game's own ore features (dirt, gravel, granite, coal ... in place of
        // stone) reach over the edge of a finished chunk: OreFeature writes into chunk sections, which ImposterProtoChunk hands out of the finished chunk. They are
        // counted apart ("ores"): the two test mods place bookshelves only, and a floor of gold is no stone.
        compare: function (area) { return onServer(function () {
            var level = server.overworld(), bad = {}, n = 0, ores = 0, ran = 0, compared = 0, again = 0;
            each(area, KEEP, function (cx, cz, dx, dz) {
                var c = level.getChunk(cx, cz), kept = before[area][cx + "," + cz];
                again += runs("1710", cx, cz) + runs("1122", cx, cz);
                for (var i = 0; i < kept.length; i++) {
                    var s = c.getSection(i), now = s.getStates();
                    if (kept[i] == null && s.hasOnlyAir()) continue;
                    for (var y = 0; y < 16; y++) for (var z = 0; z < 16; z++) for (var x = 0; x < 16; x++) {
                        var b = now.get(x, y, z), a = kept[i] == null ? Blocks.AIR.defaultBlockState() : kept[i].get(x, y, z);
                        compared++;
                        if (a === b || a.getBlock() === b.getBlock()) continue;
                        if (!a.getFluidState().isEmpty() || !b.getFluidState().isEmpty()) { ran++; continue; }
                        if (stone.test(name(a)) && ore.test(name(b))) { ores++; continue; }
                        n++;
                        var side = (dz == -KEEP ? "N" : dz == KEEP ? "S" : "") + (dx == -KEEP ? "W" : dx == KEEP ? "E" : ""), k = (side || "inside") + " " + name(a) + ">" + name(b);
                        bad[k] = (bad[k] || 0) + 1;
                    }
                }
            });
            var r = area + " changed " + n + " generators again " + again + (compared > 500000 ? " enough" : " few") + " blocks";
            for (var k in bad) r += ", " + k + " " + bad[k];
            log.info("BORDER " + r + "; compared " + compared + ", fluids " + ran + ", ores " + ores);
            return r;
        }); },
        // the new land: each generator ran once in every chunk of the rings 3 and 4, and ring 4 has all nine shelves of both, those from the far side too
        land: function (area) { return onServer(function () {
            var level = server.overworld(), out = {}, chunks = 0, shelf = 0, most = 0, least = 9;
            each(area, 4, function (cx, cz, dx, dz) {
                var ring = Math.max(Math.abs(dx), Math.abs(dz));
                if (ring < 3) return;
                ["1710", "1122"].forEach(function (mod) { var r = runs(mod, cx, cz); most = Math.max(most, r); least = Math.min(least, r); });
                if (ring < 4) return;
                chunks++;
                var c = level.getChunk(cx, cz);
                shelves.forEach(function (y) { for (var x = 0; x < 16; x++) for (var z = 0; z < 16; z++) if (name(c.getBlockState(new BP(cx * 16 + x, y, cz * 16 + z))) == "bookshelf") shelf++; });
            });
            return "LAND " + area + " runs " + least + " to " + most + ", " + chunks + " chunks with " + shelf + " shelves";
        }); }
    };
})();
