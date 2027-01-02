// For scenarios that compare the land of a 1.12.2 mod's own dimensions with the land the original game made of the same seed, block for block.
// LAND.prepare(save): takes the original's region files of every dimension folder out of the save, before it is opened, so our game makes that land itself.
// LAND.look(dim): makes the chunks around 0, 0 a few at a time ("MAKING ..."), then compares the 5x5 in the middle, whose neighbours are all there in both games.
var LAND = (function () {
    var Files = Java.type("java.nio.file.Files"), NbtIo = Java.type("net.minecraft.nbt.NbtIo"), Acc = Java.type("net.minecraft.nbt.NbtAccounter");
    var Run = Java.type("java.lang.Runnable"), Pos = Java.type("net.minecraft.core.BlockPos"), ChunkPos = Java.type("net.minecraft.world.level.ChunkPos");
    var self = {}, save = null, names = null, next = {}, RING = 4, MIDDLE = 2;
    function sync(f) { var out = [null]; server.executeBlocking(new Run(function () { try { out[0] = f(); } catch (e) { out[0] = "error " + e + " " + (e.stack || ""); } })); return out[0]; }
    self.prepare = function (name) {
        save = mc.gameDirectory.toPath().resolve("saves").resolve(name);
        var kept = save.resolve("original"), moved = [];
        Files.createDirectories(kept);
        Files.copy(save.resolve("level.dat"), kept.resolve("level.dat"));
        for (var f of save.toFile().listFiles()) {
            var n = "" + f.getName();
            if (!/^DIM\d+$/.test(n) || !Files.isDirectory(f.toPath().resolve("region"))) continue;
            Files.move(f.toPath().resolve("region"), kept.resolve(n));
            moved.push(n);
        }
        return "PREPARED " + moved.sort().join(" ");
    };
    function blocks() {
        if (names) return names;
        var ids = NbtIo.readCompressed(save.resolve("original").resolve("level.dat"), Acc.unlimitedHeap()).getCompound("FML").getCompound("Registries").getCompound("minecraft:blocks").getList("ids", 10);
        names = {};
        for (var i = 0; i < ids.size(); i++) names[ids.getCompound(i).getInt("V")] = "" + ids.getCompound(i).getString("K");
        return names;
    }
    /** The original's chunk: a function (x, y, z) -> "name:meta". */
    function original(dim, cx, cz) {
        var Region = Java.type("net.minecraft.world.level.chunk.storage.RegionFile"), Info = Java.type("net.minecraft.world.level.chunk.storage.RegionStorageInfo");
        var folder = save.resolve("original").resolve("DIM" + dim), file = folder.resolve("r." + (cx >> 5) + "." + (cz >> 5) + ".mca");
        if (!Files.exists(file)) return null;
        var region = new Region(new Info("original", server.overworld().dimension(), "chunk"), file, folder, false), tag = null;
        try {
            var input = region.getChunkDataInputStream(new ChunkPos(cx, cz));
            if (input == null) return null;
            try { tag = NbtIo.read(input); } finally { input.close(); }
        } finally { region.close(); }
        tag = tag.getCompound("Level");
        if (!tag.getBoolean("TerrainPopulated")) return null;
        var by = {}, list = tag.getList("Sections", 10), known = {};
        for (var i = 0; i < list.size(); i++) {
            var s = list.getCompound(i);
            by[s.getByte("Y")] = [s.getByteArray("Blocks"), s.contains("Add") ? s.getByteArray("Add") : null, s.getByteArray("Data")];
        }
        function half(a, i) { return (a[i >> 1] >> ((i & 1) * 4)) & 15; }
        return function (x, y, z) {
            var s = by[y >> 4];
            if (!s) return "minecraft:air:0";
            var i = (y & 15) << 8 | z << 4 | x, id = (s[0][i] & 255) | (s[1] ? half(s[1], i) << 8 : 0), k = id * 16 + half(s[2], i);
            return known[k] || (known[k] = blocks()[id] + ":" + (k & 15));
        };
    }
    self.level = function (dim) {
        return server.getLevel(Java.type("org.kylebeep.legacyconnector.v1_12_2.bridge.Dimensions1122").levelKey(dim));
    };
    function top(m, n) { return Object.keys(m).sort(function (a, b) { return m[b] - m[a]; }).slice(0, n).map(function (k) { return k + " " + m[k]; }).join("; ") || "none"; }
    self.look = function (dim) {
        return sync(function () {
            var level = self.level(dim), side = 2 * RING + 1, all = side * side;
            if (level == null) return "error no dimension " + dim;
            for (var n = 0; n < 3 && (next[dim] || 0) < all; n++) {
                var i = next[dim] || 0;
                level.getChunk(i % side - RING, Math.floor(i / side) - RING);
                next[dim] = i + 1;
            }
            if (next[dim] < all) return "MAKING " + next[dim] + " of " + all;
            var Bridge = Java.type("org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122"), IDs = Java.type("net.minecraft.world.level.block.Block"), known = {};
            var same = 0, differ = 0, caveSame = 0, caveOnlyOriginal = 0, caveOnlyOurs = 0, pairs = {}, missing = 0, heights = {}, first = [], p = new Pos.MutableBlockPos();
            for (var cx = -MIDDLE; cx <= MIDDLE; cx++) for (var cz = -MIDDLE; cz <= MIDDLE; cz++) {
                var was = original(dim, cx, cz), chunk = level.getChunk(cx, cz);
                if (!was) { missing++; continue; }
                for (var y = 0; y < 128; y++) for (var x = 0; x < 16; x++) for (var z = 0; z < 16; z++) {
                    var a = was(x, y, z), state = chunk.getBlockState(p.set(cx * 16 + x, y, cz * 16 + z)), id = IDs.getId(state), b = known[id];
                    if (!b) {
                        var old = Bridge.toLegacy(state);
                        b = known[id] = state.isAir() ? "minecraft:air:0" : old.getBlock().getRegistryName() + ":" + old.getBlock().getMetaFromState(old);
                    }
                    if (a == b) { same++; if (a == "minecraft:air:0") caveSame++; continue; }
                    differ++;
                    if (a == "minecraft:air:0") caveOnlyOriginal++; else if (b == "minecraft:air:0") caveOnlyOurs++;
                    var k = a + " > " + b;
                    pairs[k] = (pairs[k] || 0) + 1;
                    heights[y >> 4] = (heights[y >> 4] || 0) + 1;
                    if (first.length < 4) first.push((cx * 16 + x) + "," + y + "," + (cz * 16 + z) + " " + k);
                }
            }
            return "LAND " + dim + " missing=" + missing + " same=" + same + " differ=" + differ + " air both=" + caveSame + " only original=" + caveOnlyOriginal + " only ours=" + caveOnlyOurs
                + " | " + top(pairs, 14) + " | by 16 layers: " + top(heights, 8) + " | first " + first.join("; ");
        });
    };
    return self;
})();
