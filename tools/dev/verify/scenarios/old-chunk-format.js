// helpers of old-chunk-format.txt (loaded with load(...)); mc, server and log are the control bindings
var OC = (function () {
    var J = Java.type, X = 49, Y = 149, Z = 50; // chunk 3, 3
    var BP = J("net.minecraft.core.BlockPos"), Blocks = J("net.minecraft.world.level.block.Blocks"), File = J("java.io.File");
    var shim = { "1.7.10": "legacyconnector.v1_7_10.net.minecraft.", "1.12.2": "legacyconnector.v1_12_2.net.minecraft." };

    function onServer(f) {
        var Supplier = J("java.util.function.Supplier");
        return server.submit(new Supplier({ get: function () { try { return f(); } catch (e) { return "error: " + e + " " + (e.stack || ""); } } })).get();
    }
    function world() { return server.getWorldPath(J("net.minecraft.world.level.storage.LevelResource").ROOT).normalize().toFile(); }
    function cls(v, name) { return J(shim[v] + name); }
    function chunk(v) { // as a mod does it: the region file, then the tag
        var raw = cls(v, "world.chunk.storage.RegionFileCache").getChunkInputStream(world(), 3, 3);
        return cls(v, "nbt.CompressedStreamTools")["read(java.io.DataInputStream)"](raw);
    }
    function write(v, dir, tag) {
        var Cache = cls(v, "world.chunk.storage.RegionFileCache"), out = Cache.getChunkOutputStream(dir, 3, 3);
        cls(v, "nbt.CompressedStreamTools")["write(" + shim[v] + "nbt.NBTTagCompound,java.io.DataOutput)"](tag, out);
        out.close();
        Cache.clearRegionFileReferences();
    }
    function game() { return server.overworld().getChunkSource().chunkMap.read(new (J("net.minecraft.world.level.ChunkPos"))(3, 3)).join().get(); }

    return {
        place: function () { return onServer(function () {
            var level = server.overworld();
            [Blocks.STONE, Blocks.DIAMOND_ORE, Blocks.AMETHYST_BLOCK, Blocks.CHEST].forEach(function (b, i) { level.setBlock(new BP(X + i, Y, Z), b.defaultBlockState(), 3); });
            level.getBlockEntity(new BP(X + 3, Y, Z)).setItem(0, new (J("net.minecraft.world.item.ItemStack"))(J("net.minecraft.world.item.Items").DIAMOND, 5));
            server.saveEverything(true, true, true);
            return "PLACED";
        }); },
        // the chunk as a mod of that version finds it on disk
        read: function (v) { return onServer(function () {
            var level = chunk(v).getCompoundTag("Level"), sections = level.getTagList("Sections", 10), Block = cls(v, "block.Block");
            var names = v == "1.7.10" ? Block.blockRegistry : Block.REGISTRY, r = "READ " + v + " at " + level.getInteger("xPos") + " " + level.getInteger("zPos");
            for (var s = 0; s < sections.tagCount(); s++) {
                var section = sections.getCompoundTagAt(s);
                if (section.getByte("Y") != Y >> 4) continue;
                var low = section.getByteArray("Blocks"), high = section.getByteArray("Add");
                for (var i = 0; i < 3; i++) {
                    var at = (Y & 15) << 8 | (Z & 15) << 4 | (X + i & 15), add = high.length == 0 ? 0 : high[at >> 1] >> (at & 1) * 4 & 15;
                    var number = add << 8 | low[at] & 255;
                    r += ", " + names.getNameForObject(Block.getBlockById(number)) + (number < 256 ? " " + number : "");
                }
            }
            return r + ", chests " + level.getTagList("TileEntities", 10).tagCount();
        }); },
        // written as it was read to a backup, which holds what the game saved; the write into the running world is refused and leaves its chunk alone
        copy: function (v) { return onServer(function () {
            var before = game(), tag = chunk(v), dir = new File(world(), "backup" + v);
            write(v, dir, tag);
            var Region = J("net.minecraft.world.level.chunk.storage.RegionFile"), Info = J("net.minecraft.world.level.chunk.storage.RegionStorageInfo");
            var folder = new File(dir, "region").toPath(), Pos = J("net.minecraft.world.level.ChunkPos");
            var file = new Region(new Info("backup", J("net.minecraft.world.level.Level").OVERWORLD, "chunk"), folder.resolve("r.0.0.mca"), folder, false);
            var backup = J("net.minecraft.nbt.NbtIo")["read(java.io.DataInput)"](file.getChunkDataInputStream(new Pos(3, 3)));
            file.close();
            write(v, world(), tag);
            return "COPIED " + v + " backup " + before.equals(backup) + " world " + before.equals(game());
        }); },
        now: function () { return onServer(function () {
            var level = server.overworld(), r = "NOW";
            for (var i = 0; i < 4; i++) r += " " + J("net.minecraft.core.registries.BuiltInRegistries").BLOCK.getKey(level.getBlockState(new BP(X + i, Y, Z)).getBlock());
            return r + " " + level.getBlockEntity(new BP(X + 3, Y, Z)).getItem(0);
        }); }
    };
})();
