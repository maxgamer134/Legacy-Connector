package org.kylebeep.legacyconnector.core.original;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** An old chunk goes through the game's own upgrade and comes out with its mods' blocks where they were. */
class OriginalChunksTest {
    @TempDir
    Path world;

    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @AfterAll
    static void forget() {
        OriginalIds.onLevelRead(new CompoundTag(), Path.of("level.dat"));
        OriginalIds.onServerStopped();
    }

    /** Stand-ins for hosted content: blocks show the metadata in their state, stacks become a vanilla item that names them. */
    static final OriginalLane LANE = new OriginalLane() {
        @Override
        public BlockState block(String name, int meta) {
            return switch (name) {
                case "somemod:low" -> Blocks.WHEAT.defaultBlockState().setValue(net.minecraft.world.level.block.CropBlock.AGE, meta);
                case "somemod:high" -> Blocks.WATER.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL, meta);
                default -> null;
            };
        }

        @Override
        public CompoundTag item(String name, CompoundTag stack, HolderLookup.Provider registries) {
            if (!name.equals("somemod:ingot")) return null;
            CompoundTag out = new CompoundTag(), components = new CompoundTag(), custom = new CompoundTag();
            out.putString("id", "minecraft:diamond");
            out.putInt("count", stack.getInt("Count"));
            custom.put("was", stack.copy());
            components.put("minecraft:custom_data", custom);
            out.put("components", components);
            return out;
        }

        @Override
        public CompoundTag entity(CompoundTag entity) {
            if (!entity.getString("id").equals("somemod.Walker")) return null;
            entity.putString("id", "somemod:walker");
            return entity;
        }

        @Override
        public CompoundTag blockEntity(BlockState state, BlockPos pos, CompoundTag tile) {
            if (!tile.getString("id").equals("SomeMachine")) return null;
            CompoundTag out = new CompoundTag();
            out.putString("id", "minecraft:barrel");
            out.putInt("x", pos.getX());
            out.putInt("y", pos.getY());
            out.putInt("z", pos.getZ());
            out.put("legacy", tile);
            return out;
        }

        @Override
        public boolean untouched(CompoundTag hosted, CompoundTag tile) {
            return hosted.getCompound("legacy").getString("id").equals(tile.getString("id")) && hosted.getCompound("legacy").size() == 1;
        }

        @Override
        public String currentName(boolean block, String name) {
            return name.equalsIgnoreCase("SomeMod:Low") ? "somemod:low" : name;
        }
    };

    private static HolderLookup.Provider registries() {
        return RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    private static final UnaryOperator<CompoundTag> GAME = tag -> DataFixTypes.CHUNK.updateToCurrentVersion(DataFixers.getDataFixer(), tag,
            tag.contains("DataVersion") ? tag.getInt("DataVersion") : 99);

    private void table() {
        ListTag ids = new ListTag();
        for (var e : List.of("\u0001minecraft:stone=1", "\u0001somemod:low=200", "\u0001somemod:high=700", "\u0001gone:block=701", "\u0002minecraft:stone=1", "\u0002somemod:ingot=4500",
                "\u0002gone:thing=4501",
                "\u0001minecraft:red_flower=38", "\u0001somemod:high=5000", "\u0002minecraft:red_flower=38")) {
            CompoundTag one = new CompoundTag();
            one.putString("K", e.substring(0, e.indexOf('=')));
            one.putInt("V", Integer.parseInt(e.substring(e.indexOf('=') + 1)));
            ids.add(one);
        }
        CompoundTag fml = new CompoundTag();
        fml.put("ItemData", ids);
        CompoundTag root = new CompoundTag();
        root.put("Data", new CompoundTag());
        root.put("FML", fml);
        OriginalIds.onLevelRead(root, world.resolve("level.dat"));
        OriginalChunks.lanes = () -> List.of(LANE);
    }

    private static void put(byte[] blocks, byte[] add, byte[] data, int x, int y, int z, int number, int meta) {
        int i = y << 8 | z << 4 | x, shift = (i & 1) * 4;
        blocks[i] = (byte) number;
        add[i >> 1] |= (byte) ((number >> 8) << shift);
        data[i >> 1] |= (byte) (meta << shift);
    }

    /** A chunk as 1.7.10 saved it: stone floor, mod blocks below and above 255 in section 0, one more in section 3 where nothing else is. */
    private static CompoundTag chunk() {
        ListTag sections = new ListTag();
        for (int y : new int[] {0, 3}) {
            byte[] blocks = new byte[4096], add = new byte[2048], data = new byte[2048];
            if (y == 0) {
                for (int i = 0; i < 256; i++) blocks[i] = 1;
                put(blocks, add, data, 1, 1, 2, 200, 3);
                put(blocks, add, data, 2, 1, 2, 700, 5);
                put(blocks, add, data, 3, 1, 2, 701, 7);
            } else {
                put(blocks, add, data, 4, 5, 6, 700, 1);
            }
            CompoundTag s = new CompoundTag();
            s.putByte("Y", (byte) y);
            s.putByteArray("Blocks", blocks);
            s.putByteArray("Add", add);
            s.putByteArray("Data", data);
            s.putByteArray("BlockLight", new byte[2048]);
            s.putByteArray("SkyLight", new byte[2048]);
            sections.add(s);
        }
        CompoundTag level = new CompoundTag();
        level.putInt("xPos", 2);
        level.putInt("zPos", -1);
        level.putByte("TerrainPopulated", (byte) 1);
        level.putByte("LightPopulated", (byte) 1);
        level.put("Sections", sections);
        level.put("Entities", new ListTag());
        level.put("TileEntities", new ListTag());
        CompoundTag root = new CompoundTag();
        root.put("Level", level);
        return root;
    }

    private static BlockState at(CompoundTag upgraded, int x, int y, int z) {
        ListTag sections = upgraded.getList("sections", Tag.TAG_COMPOUND);
        for (int i = 0; i < sections.size(); i++) {
            CompoundTag s = sections.getCompound(i);
            if (s.getByte("Y") != y >> 4 || !s.contains("block_states")) continue;
            return PalettedContainer.codecRW(Block.BLOCK_STATE_REGISTRY, BlockState.CODEC, PalettedContainer.Strategy.SECTION_STATES, Blocks.AIR.defaultBlockState())
                    .parse(NbtOps.INSTANCE, s.getCompound("block_states")).getOrThrow().get(x, y & 15, z);
        }
        return Blocks.AIR.defaultBlockState();
    }

    /**
     * The other version's platform finds any name among the modern registries and answers with its default state, which lost every variant:
     * only the platform of the world's version is asked, wherever it stands in the list.
     */
    @Test
    void onlyThePlatformOfTheWorldsVersionIsAsked() {
        table();
        OriginalLane other = lane(true, Blocks.BEDROCK.defaultBlockState());
        OriginalLane own = lane(false, Blocks.DIRT.defaultBlockState());
        OriginalChunks.lanes = () -> List.of(other, own);
        CompoundTag out = OriginalChunks.upgrade(chunk(), GAME, world.resolve("kept"), registries());
        assertEquals(Blocks.DIRT.defaultBlockState(), at(out, 1, 1, 2));
        assertEquals(List.of(own), OriginalChunks.lanes());
    }

    @Test
    void theWorldsVersionSaysWhichPlatformItIs() {
        // 1.7.10: one list of names
        assertEquals(false, read("", "", true).on1122());
        // 1.8: the same list, written by Forge 11
        assertEquals(true, read("Forge", "11.14.4.1563", true).on1122());
        // 1.8.9 to 1.12.2: a list per registry
        assertEquals(true, read("Forge", "14.23.5.2860", false).on1122());
        // a world whose kept table an affected build wrote says so once it was one of the 1.12.2 platform's
        OriginalIds now = read("Forge", "14.23.5.2860", false);
        assertEquals(false, now.lostVariants());
        CompoundTag root = new CompoundTag();
        root.put("Data", new CompoundTag());
        OriginalIds.onLevelWrite(root, world.resolve("level.dat"));
        assertEquals(false, OriginalIds.read(root).lostVariants());
        root.getCompound(OriginalIds.KEY).remove("converter");
        root.getCompound(OriginalIds.KEY).remove("on1122");
        assertEquals(true, OriginalIds.read(root).lostVariants());
        root.getCompound(OriginalIds.KEY).putBoolean("numbered", true);
        assertEquals(false, OriginalIds.read(root).lostVariants());
    }

    private OriginalIds read(String mod, String version, boolean numbered) {
        CompoundTag fml = new CompoundTag(), one = new CompoundTag(), root = new CompoundTag();
        ListTag ids = new ListTag(), mods = new ListTag();
        one.putString("K", numbered ? "\u0001somemod:low" : "somemod:low");
        one.putInt("V", 200);
        ids.add(one);
        if (numbered) {
            fml.put("ItemData", ids);
        } else {
            CompoundTag blocks = new CompoundTag(), registry = new CompoundTag();
            registry.put("ids", ids);
            blocks.put("minecraft:blocks", registry);
            fml.put("Registries", blocks);
        }
        CompoundTag forge = new CompoundTag();
        forge.putString("ModId", mod);
        forge.putString("ModVersion", version);
        mods.add(forge);
        fml.put("ModList", mods);
        root.put("Data", new CompoundTag());
        root.put("FML", fml);
        OriginalIds.onLevelRead(root, world.resolve("level.dat"));
        return OriginalIds.current();
    }

    /** The plain lane with mods' data fixes: they mark what they were given, and the hosted forms are marked too. */
    private static OriginalLane fixing(java.util.List<String> said, boolean throwing) {
        return new OriginalLane() {
            @Override
            public BlockState block(String name, int meta) {
                return LANE.block(name, meta);
            }

            @Override
            public CompoundTag item(String name, CompoundTag stack, HolderLookup.Provider registries) {
                return LANE.item(name, stack, registries);
            }

            @Override
            public CompoundTag blockEntity(BlockState state, BlockPos pos, CompoundTag tile) {
                return LANE.blockEntity(state, pos, tile);
            }

            @Override
            public CompoundTag fixChunk(CompoundTag chunk) {
                if (throwing) throw new IllegalStateException("test");
                CompoundTag out = chunk.copy();
                out.getCompound("Level").getList("TileEntities", Tag.TAG_COMPOUND).getCompound(0).putString("fixed", "chunk");
                return out;
            }

            @Override
            public CompoundTag fixPlayer(CompoundTag player) {
                if (throwing) throw new IllegalStateException("test");
                said.add("player");
                CompoundTag out = player.copy();
                out.putString("fixed", "player");
                return out;
            }

            @Override
            public CompoundTag fixLevel(CompoundTag data) {
                said.add("level");
                CompoundTag out = data.copy();
                out.putString("fixed", "level");
                return out;
            }

            @Override
            public void fixed(CompoundTag hosted) {
                hosted.putString("stamped", "yes");
            }

            @Override
            public void setAside(CompoundTag kept, CompoundTag chunk) {
                kept.putInt("savedWith", chunk.getCompound("ForgeDataVersion").getInt("gone"));
            }
        };
    }

    /** {@link #chunk} with the machine that {@link #LANE} hosts where a mod block stands. */
    private static CompoundTag chunkWithMachine() {
        CompoundTag chunk = chunk();
        CompoundTag tile = new CompoundTag();
        tile.putString("id", "SomeMachine");
        tile.putInt("x", 2 * 16 + 1);
        tile.putInt("y", 1);
        tile.putInt("z", -16 + 2);
        ListTag tiles = new ListTag();
        tiles.add(tile);
        chunk.getCompound("Level").put("TileEntities", tiles);
        return chunk;
    }

    @Test
    void aLanesDataFixRunsBeforeTheChunkIsTakenApart() {
        table();
        OriginalChunks.lanes = () -> List.of(fixing(new java.util.ArrayList<>(), false));
        CompoundTag old = chunkWithMachine(), read = old.copy();
        CompoundTag hosted = OriginalChunks.upgrade(old, GAME, world.resolve("kept"), registries()).getList("block_entities", Tag.TAG_COMPOUND).getCompound(0);
        assertEquals("chunk", hosted.getCompound("legacy").getString("fixed"));
        assertEquals("yes", hosted.getString("stamped"));
        assertEquals(read, old);
    }

    /** What no mod here hosts is kept with what its chunk was saved with. */
    @Test
    void whatIsSetAsideIsToldOfItsChunk() throws Exception {
        table();
        OriginalChunks.lanes = () -> List.of(fixing(new java.util.ArrayList<>(), false));
        CompoundTag old = chunkWithMachine(), versions = new CompoundTag();
        versions.putInt("gone", 3);
        old.put("ForgeDataVersion", versions);
        ListTag tiles = old.getCompound("Level").getList("TileEntities", Tag.TAG_COMPOUND), entities = new ListTag();
        tiles.add(tile("GoneThing", 35, 1, -14));
        entities.add(entity("gone.Beast"));
        old.getCompound("Level").put("Entities", entities);
        OriginalChunks.upgrade(old, GAME, world.resolve("kept"), registries());
        CompoundTag kept = NbtIo.readCompressed(world.resolve("kept/c.2.-1.nbt"), NbtAccounter.unlimitedHeap());
        assertEquals(3, kept.getList("blockEntities", Tag.TAG_COMPOUND).getCompound(0).getInt("savedWith"));
        assertEquals(3, kept.getList("entities", Tag.TAG_COMPOUND).getCompound(0).getInt("savedWith"));
    }

    @Test
    void aFailingDataFixLeavesTheChunkAsItWas() {
        table();
        OriginalChunks.lanes = () -> List.of(fixing(new java.util.ArrayList<>(), true));
        CompoundTag old = chunkWithMachine(), read = old.copy();
        CompoundTag out = OriginalChunks.upgrade(old, GAME, world.resolve("kept"), registries());
        CompoundTag hosted = out.getList("block_entities", Tag.TAG_COMPOUND).getCompound(0);
        assertEquals("SomeMachine", hosted.getCompound("legacy").getString("id"));
        assertEquals(false, hosted.getCompound("legacy").contains("fixed"));
        assertEquals(read, old);
    }

    @Test
    void aPlayerFileAndLevelDatGoThroughTheLanesDataFixes() {
        table();
        java.util.List<String> said = new java.util.ArrayList<>();
        OriginalChunks.lanes = () -> List.of(fixing(said, false));
        CompoundTag player = new CompoundTag();
        CompoundTag read = OriginalPlayers.read(player);
        assertEquals("player", read.getString("fixed"));
        assertEquals(false, player.contains("fixed"));

        CompoundTag item = new CompoundTag(), blocks = new CompoundTag(), fml = new CompoundTag(), root = new CompoundTag(), data = new CompoundTag();
        item.putString("K", "\u0001somemod:low");
        item.putInt("V", 200);
        ListTag ids = new ListTag();
        ids.add(item);
        fml.put("ItemData", ids);
        root.put("FML", fml);
        root.put("Data", data);
        assertEquals("level", OriginalPlayers.readLevel(root).getCompound("Data").getString("fixed"));
        assertEquals(false, data.contains("fixed"));
        assertEquals(List.of("player", "level"), said);

        OriginalChunks.lanes = () -> List.of(fixing(said, true));
        CompoundTag kept = new CompoundTag();
        assertEquals(false, OriginalPlayers.read(kept).contains("fixed"));
    }

    private static OriginalLane lane(boolean on1122, BlockState all) {
        return new OriginalLane() {
            @Override
            public boolean reads(boolean world1122) {
                return world1122 == on1122;
            }

            @Override
            public BlockState block(String name, int meta) {
                return all;
            }

            @Override
            public CompoundTag item(String name, CompoundTag stack, HolderLookup.Provider registries) {
                return null;
            }

            @Override
            public CompoundTag blockEntity(BlockState state, BlockPos pos, CompoundTag tile) {
                return null;
            }
        };
    }

    /** The same chunk as each ID extender saves it, with one block of a number only it can hold. */
    @Test
    void theSectionsOfIdExtendersAreRead() {
        table();
        CompoundTag plain = OriginalChunks.upgrade(chunk(), GAME, world.resolve("kept"), registries());
        for (String format : new String[] {"Blocks16", "Blocks16 old", "BlocksB2Hi", "Palette", "Add2"}) {
            CompoundTag saved = chunk();
            ListTag sections = saved.getCompound("Level").getList("Sections", Tag.TAG_COMPOUND);
            for (int s = 0; s < sections.size(); s++) extend(sections.getCompound(s), format, s == 0);
            saved.getCompound("Level").putIntArray("Biomes", new int[256]);
            CompoundTag out = OriginalChunks.upgrade(saved, GAME, world.resolve("kept"), registries());
            for (int[] at : new int[][] {{0, 0, 0}, {1, 1, 2}, {2, 1, 2}, {3, 1, 2}, {4, 53, 6}}) {
                assertEquals(at(plain, at[0], at[1], at[2]), at(out, at[0], at[1], at[2]), format);
            }
            // block number 5000, the same mod's block as 700
            assertEquals(at(plain, 2, 1, 2), at(out, 9, 1, 2), format);
            assertEquals(Blocks.STONE.defaultBlockState(), at(out, 15, 0, 15), format);
        }
    }

    /** Rewrites a section of the game's format; {@code extra}: with number 5000 and metadata 5 at 9, 1, 2. */
    private static void extend(CompoundTag section, String format, boolean extra) {
        byte[] blocks = section.getByteArray("Blocks"), add = section.getByteArray("Add"), data = section.getByteArray("Data");
        int[] numbers = new int[4096], meta = new int[4096];
        for (int i = 0; i < 4096; i++) {
            numbers[i] = blocks[i] & 0xFF | (add[i >> 1] >> ((i & 1) * 4) & 15) << 8;
            meta[i] = data[i >> 1] >> ((i & 1) * 4) & 15;
        }
        if (extra) {
            numbers[1 << 8 | 2 << 4 | 9] = 5000;
            meta[1 << 8 | 2 << 4 | 9] = 5;
        }
        section.remove("Add");
        if (format.startsWith("Blocks16")) {
            section.remove("Blocks");
            var wide = java.nio.ByteBuffer.allocate(8192);
            var wideMeta = java.nio.ByteBuffer.allocate(8192);
            for (int i = 0; i < 4096; i++) {
                wide.putShort((short) numbers[i]);
                wideMeta.putShort((short) meta[i]);
            }
            section.putByteArray("Blocks16", wide.array());
            if (format.equals("Blocks16")) {
                section.remove("Data");
                section.putByteArray("Data16", wideMeta.array());
            } else {
                section.putByteArray("Data", nibbles(meta, 0));
            }
        } else if (format.equals("Palette")) {
            var palette = new java.util.LinkedHashMap<Integer, Integer>();
            byte[] low = new byte[4096];
            int[] at = new int[4096];
            for (int i = 0; i < 4096; i++) {
                at[i] = palette.computeIfAbsent(numbers[i] << 4 | meta[i], k -> palette.size());
                low[i] = (byte) (at[i] >> 4);
            }
            section.putByteArray("Blocks", low);
            section.putByteArray("Data", nibbles(at, 0));
            section.putIntArray("Palette", palette.keySet().stream().mapToInt(Integer::intValue).toArray());
        } else {
            byte[] low = new byte[4096];
            for (int i = 0; i < 4096; i++) low[i] = (byte) numbers[i];
            section.putByteArray("Blocks", low);
            section.putByteArray("Add", nibbles(numbers, 8));
            section.putByteArray(format, nibbles(numbers, 12));
            section.putByteArray("Data", nibbles(meta, 0));
        }
    }

    private static byte[] nibbles(int[] values, int shift) {
        byte[] out = new byte[2048];
        for (int i = 0; i < 4096; i++) out[i >> 1] |= (byte) ((values[i] >> shift & 15) << ((i & 1) * 4));
        return out;
    }

    @Test
    void theOldFolderOfAModsDimensionIsUsedAndItsPlayerStandsThereAgain() throws java.io.IOException {
        table();
        var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("somemod", "moon"));
        OriginalChunks.lanes = () -> List.of(new OriginalLane() {
            @Override
            public net.minecraft.world.level.block.state.BlockState block(String name, int meta) {
                return null;
            }

            @Override
            public CompoundTag item(String name, CompoundTag stack, net.minecraft.core.HolderLookup.Provider registries) {
                return null;
            }

            @Override
            public CompoundTag blockEntity(net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.BlockPos pos, CompoundTag tile) {
                return null;
            }

            @Override
            public String dimensionKey(int id) {
                return id == 7 ? "somemod:moon" : null;
            }

            @Override
            public String dimensionFolder(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
                return dimension == key ? "DIM7" : null;
            }
        });
        Path modern = world.resolve("dimensions/somemod/moon");
        assertEquals(modern, OriginalDimensions.folder(key, world, modern)); // the old game never made it
        java.nio.file.Files.createDirectories(world.resolve("DIM7/region"));
        assertEquals(world.resolve("DIM7"), OriginalDimensions.folder(key, world, modern));
        java.nio.file.Files.createDirectories(modern.resolve("region"));
        assertEquals(modern, OriginalDimensions.folder(key, world, modern)); // chunks the game wrote itself are never left behind

        for (int[] id : new int[][] {{7, 1}, {-1, 0}, {8, 0}}) {
            CompoundTag player = new CompoundTag();
            player.putInt("Dimension", id[0]);
            OriginalPlayers.read(player);
            OriginalDimensions.apply(player);
            assertEquals(id[1] == 1 ? "somemod:moon" : null, player.contains("Dimension", Tag.TAG_STRING) ? player.getString("Dimension") : null);
            assertEquals(1, player.getAllKeys().size(), player.toString());
        }
    }

    @Test
    void aModsBiomeIsWrittenOverWhatTheUpgradeMade() {
        table();
        OriginalChunks.lanes = () -> List.of(new OriginalLane() {
            @Override
            public net.minecraft.world.level.block.state.BlockState block(String name, int meta) {
                return null;
            }

            @Override
            public CompoundTag item(String name, CompoundTag stack, net.minecraft.core.HolderLookup.Provider registries) {
                return null;
            }

            @Override
            public CompoundTag blockEntity(net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.BlockPos pos, CompoundTag tile) {
                return null;
            }

            @Override
            public net.minecraft.resources.ResourceLocation biome(String name, int id) {
                return id == 40 || id == 200 ? net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("somemod", "biome_" + id) : null;
            }
        });
        CompoundTag level = new CompoundTag();
        byte[] columns = new byte[256];
        java.util.Arrays.fill(columns, (byte) 1);
        for (int z = 0; z < 4; z++) for (int x = 0; x < 4; x++) columns[z * 16 + x] = 40; // the first cell
        columns[(3 * 4 + 2) * 16 + 2 * 4 + 2] = (byte) 200; // the sample of cell x 2, z 3
        level.putByteArray("Biomes", columns);
        String[] cells = OriginalBiomes.read(level, OriginalIds.current(), registries());

        CompoundTag chunk = new CompoundTag(), section = new CompoundTag(), biomes = new CompoundTag();
        ListTag palette = new ListTag(), sections = new ListTag();
        palette.add(net.minecraft.nbt.StringTag.valueOf("minecraft:plains"));
        biomes.put("palette", palette);
        section.put("biomes", biomes);
        sections.add(section);
        chunk.put("sections", sections);
        OriginalBiomes.apply(chunk, cells);

        assertEquals("[\"minecraft:plains\",\"somemod:biome_40\",\"somemod:biome_200\"]".length(), biomes.getList("palette", Tag.TAG_STRING).toString().length());
        long[] data = biomes.getLongArray("data");
        assertEquals(2, data.length); // three names, two bits each
        var names = biomes.getList("palette", Tag.TAG_STRING);
        for (int i = 0; i < 64; i++) {
            String want = (i & 15) == 0 ? "somemod:biome_40" : (i & 15) == 14 ? "somemod:biome_200" : "minecraft:plains";
            assertEquals(want, names.getString((int) (data[i / 32] >>> (i % 32 * 2) & 3)), "cell " + i);
        }
    }

    @Test
    void whatModsSavedOnAPlayerIsHandedToTheHostedPlayer() {
        table();
        OriginalChunks.lanes = () -> List.of(new OriginalLane() {
            @Override
            public net.minecraft.world.level.block.state.BlockState block(String name, int meta) {
                return null;
            }

            @Override
            public CompoundTag item(String name, CompoundTag stack, net.minecraft.core.HolderLookup.Provider registries) {
                return null;
            }

            @Override
            public CompoundTag blockEntity(net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.BlockPos pos, CompoundTag tile) {
                return null;
            }

            @Override
            public String playerDataKey() {
                return "Hosted";
            }
        });
        CompoundTag player = new CompoundTag(), research = new CompoundTag(), forge = new CompoundTag();
        research.putInt("aspects", 3);
        forge.putBoolean("gotTheBook", true);
        player.put("Research", research);
        player.put("ForgeData", forge);
        ListTag inventory = new ListTag();
        CompoundTag stack = new CompoundTag();
        stack.putShort("id", (short) 4500);
        stack.putByte("Count", (byte) 1);
        inventory.add(stack);
        player.put("Inventory", inventory);
        CompoundTag persistent = OriginalPlayers.read(player).getCompound("NeoForgeData");
        assertEquals(3, persistent.getCompound("Hosted").getCompound("Research").getInt("aspects"));
        assertTrue(persistent.getBoolean("gotTheBook"));
        assertTrue(!persistent.getCompound("Hosted").contains("Inventory"));
    }

    @Test
    void whatAPlayerWoreIsAskedForAgainOnlyWhenItCouldNotBeWorn() throws java.io.IOException {
        table();
        CompoundTag player = new CompoundTag(), caps = new CompoundTag(), container = new CompoundTag();
        ListTag items = new ListTag();
        for (int slot = 0; slot < 2; slot++) {
            CompoundTag stack = new CompoundTag();
            stack.putByte("Slot", (byte) slot);
            stack.putString("id", "somemod:ring" + slot);
            items.add(stack);
        }
        container.put("Items", items);
        caps.put("baubles:container", container);
        player.put("ForgeCaps", caps);
        ListTag pending = OriginalPlayers.read(player).getCompound("NeoForgeData").getCompound("PlayerPersisted")
                .getList(OriginalSlots.PENDING, Tag.TAG_COMPOUND);
        assertEquals(2, pending.size());
        ListTag left = OriginalSlots.give(pending, (slot, stack) -> {
            if (slot == 1) throw new IllegalStateException("that mod's item fails");
            return true;
        });
        assertEquals("somemod:ring1", left.getCompound(0).getString("id"));
        assertEquals(1, left.size());

        CompoundTag file = new CompoundTag();
        file.put("Baubles.Inventory", items.copy());
        net.minecraft.nbt.NbtIo.writeCompressed(file, world.resolve("Alex.baub"));
        assertEquals(2, OriginalSlots.baubFile(world, "Alex").size());
        assertEquals(0, OriginalSlots.baubFile(world, "Steve").size());
        assertEquals(0, OriginalSlots.baubFile(world, "../Alex").size());
    }

    @Test
    void aFlowerPotKeepsItsPlant() {
        table();
        CompoundTag saved = chunk();
        CompoundTag section = saved.getCompound("Level").getList("Sections", Tag.TAG_COMPOUND).getCompound(0);
        section.getByteArray("Blocks")[2 << 8 | 9 << 4 | 8] = (byte) 140;
        CompoundTag pot = new CompoundTag();
        pot.putString("id", "FlowerPot");
        pot.putInt("x", 32 + 8);
        pot.putInt("y", 2);
        pot.putInt("z", -16 + 9);
        pot.putInt("Item", 38);
        pot.putInt("Data", 0);
        saved.getCompound("Level").getList("TileEntities", Tag.TAG_COMPOUND).add(pot);
        CompoundTag out = OriginalChunks.upgrade(saved, GAME, world.resolve("kept"), registries());
        assertEquals(Blocks.POTTED_POPPY, at(out, 8, 2, 9).getBlock());
    }

    @Test
    void aSignWithLinesSavedAsNullKeepsItsText() {
        ListTag ids = new ListTag();
        CompoundTag one = new CompoundTag(), registry = new CompoundTag(), registries = new CompoundTag(), fml = new CompoundTag(), root = new CompoundTag();
        one.putString("K", "somemod:high");
        one.putInt("V", 700);
        ids.add(one);
        registry.put("ids", ids);
        registries.put("minecraft:blocks", registry);
        fml.put("Registries", registries);
        root.put("Data", new CompoundTag());
        root.put("FML", fml);
        OriginalIds.onLevelRead(root, world.resolve("level.dat"));

        CompoundTag saved = chunk();
        saved.putInt("DataVersion", 1343);
        CompoundTag sign = new CompoundTag(), held = new CompoundTag(), tag = new CompoundTag(), carried = new CompoundTag();
        sign.putString("id", "minecraft:sign");
        sign.putString("Text1", "{\"text\":\"Hello\"}");
        for (int i = 2; i <= 4; i++) sign.putString("Text" + i, "null");
        saved.getCompound("Level").getList("TileEntities", Tag.TAG_COMPOUND).add(sign);
        carried.putString("Text1", "null");
        tag.put("BlockEntityTag", carried);
        held.put("tag", tag);
        assertEquals(4, OriginalRepairs.apply(held, OriginalIds.current()));

        String out = OriginalChunks.upgrade(saved, GAME, world.resolve("kept"), registries()).getList("block_entities", Tag.TAG_COMPOUND).toString();
        assertTrue(out.contains("Hello") && !out.contains("null"), out);
    }

    @Test
    void theModsBlocksStayWithTheirMetadata() throws Exception {
        table();
        CompoundTag saved = chunk(), before = saved.copy();
        Path kept = world.resolve("kept");
        CompoundTag out = OriginalChunks.upgrade(saved, GAME, kept, registries());
        assertEquals(before, saved, "the chunk as read is not changed");
        assertEquals(Blocks.STONE.defaultBlockState(), at(out, 1, 0, 2));
        assertEquals(LANE.block("somemod:low", 3), at(out, 1, 1, 2));
        assertEquals(LANE.block("somemod:high", 5), at(out, 2, 1, 2));
        assertEquals(LANE.block("somemod:high", 1), at(out, 4, 53, 6));
        assertEquals(Blocks.AIR.defaultBlockState(), at(out, 3, 1, 2), "no mod here has it");

        CompoundTag noted = NbtIo.readCompressed(kept.resolve("c.2.-1.nbt"), NbtAccounter.unlimitedHeap()).getList("blocks", Tag.TAG_COMPOUND).getCompound(0);
        assertEquals("gone:block", noted.getString("name"));
        assertEquals(7, noted.getByte("meta"));
        assertEquals(35, noted.getInt("x"));
        assertEquals(-14, noted.getInt("z"));
    }

    @Test
    void theGameAloneLosesThem() {
        CompoundTag out = GAME.apply(chunk());
        assertTrue(at(out, 2, 1, 2).isAir());
        assertTrue(!at(out, 1, 1, 2).equals(LANE.block("somemod:low", 3)), "number 200 is another block to the game");
    }

    @Test
    void otherChunksAndWorldsPassThrough() {
        table();
        CompoundTag modern = new CompoundTag();
        modern.putInt("DataVersion", 3955);
        assertEquals(modern, OriginalChunks.upgrade(modern, tag -> tag, null, registries()));
        CompoundTag old = chunk();
        OriginalIds.onLevelRead(new CompoundTag(), world.resolve("level.dat"));
        assertTrue(OriginalChunks.upgrade(old, tag -> tag, null, registries()) == old);
    }

    /** One chunk that breaks the conversion is left to the game. */
    @Test
    void aBrokenChunkIsLeftToTheGame() throws Exception {
        table();
        CompoundTag broken = chunk();
        CompoundTag[] given = new CompoundTag[2];
        int[] calls = {0};
        CompoundTag out = OriginalChunks.upgrade(broken, tag -> {
            given[calls[0]++] = tag;
            if (calls[0] == 1) {
                CompoundTag bad = new CompoundTag();
                CompoundTag section = new CompoundTag();
                section.putByte("Y", (byte) 0);
                CompoundTag states = new CompoundTag();
                states.putString("palette", "not a palette");
                section.put("block_states", states);
                ListTag list = new ListTag();
                list.add(section);
                bad.put("sections", list);
                return bad;
            }
            return tag;
        }, world.resolve("kept"), registries());
        assertEquals(2, calls[0]);
        assertEquals(broken, out);
        CompoundTag whole = NbtIo.readCompressed(world.resolve("kept/c.2.-1.nbt"), NbtAccounter.unlimitedHeap()).getCompound("chunk");
        assertEquals(broken, whole, "what the game is about to drop is kept");
    }

    private static CompoundTag stack(int id, int count, int damage, Integer slot) {
        CompoundTag s = new CompoundTag();
        s.putShort("id", (short) id);
        s.putByte("Count", (byte) count);
        s.putShort("Damage", (short) damage);
        if (slot != null) s.putByte("Slot", (byte) (int) slot);
        return s;
    }

    private static CompoundTag tile(String id, int x, int y, int z, CompoundTag... items) {
        CompoundTag t = new CompoundTag();
        t.putString("id", id);
        t.putInt("x", x);
        t.putInt("y", y);
        t.putInt("z", z);
        ListTag list = new ListTag();
        for (CompoundTag i : items) list.add(i);
        t.put("Items", list);
        return t;
    }

    private static CompoundTag entity(String id) {
        CompoundTag e = new CompoundTag();
        e.putString("id", id);
        ListTag pos = new ListTag();
        for (double d : new double[] {33, 2, -10}) pos.add(net.minecraft.nbt.DoubleTag.valueOf(d));
        e.put("Pos", pos);
        return e;
    }

    private static CompoundTag named(ListTag list, String key, String value) {
        for (int i = 0; i < list.size(); i++) if (list.getCompound(i).getString(key).equals(value)) return list.getCompound(i);
        return null;
    }

    /** The mod's ingot, with a stack of its own inside its tag, as the hosted lane saw it. */
    private static CompoundTag ingot(int count, Integer slot) {
        CompoundTag s = stack(4500, count, 2, slot);
        CompoundTag tag = new CompoundTag();
        ListTag inside = new ListTag();
        inside.add(stack(4500, 1, 0, 0));
        tag.put("Items", inside);
        s.put("tag", tag);
        return s;
    }

    private static void assertIngot(CompoundTag hosted, int count) {
        assertEquals("minecraft:diamond", hosted.getString("id"), hosted.toString());
        assertEquals(count, hosted.getInt("count"));
        CompoundTag was = hosted.getCompound("components").getCompound("minecraft:custom_data").getCompound("was");
        assertEquals(4500, was.getShort("id"), "the number the mod wrote");
        assertEquals(2, was.getShort("Damage"));
        assertEquals(4500, was.getCompound("tag").getList("Items", Tag.TAG_COMPOUND).getCompound(0).getShort("id"), "its own data is not touched");
    }

    @Test
    void stacksAndBlockEntitiesComeOver() throws Exception {
        table();
        CompoundTag saved = chunk();
        CompoundTag level = saved.getCompound("Level");
        byte[] blocks = level.getList("Sections", Tag.TAG_COMPOUND).getCompound(0).getByteArray("Blocks");
        blocks[1 << 8 | 2 << 4 | 5] = 54; // a chest of the game's at 37, 1, -14
        CompoundTag machine = tile("SomeMachine", 34, 1, -14, stack(4500, 3, 0, 0));
        ListTag tiles = level.getList("TileEntities", Tag.TAG_COMPOUND);
        tiles.add(tile("Chest", 37, 1, -14, stack(1, 7, 0, 0), ingot(5, 1), stack(4501, 1, 0, 2)));
        tiles.add(machine.copy());
        tiles.add(tile("GoneThing", 35, 1, -14));
        level.put("TileEntities", tiles);
        ListTag entities = new ListTag();
        CompoundTag item = entity("Item");
        item.put("Item", ingot(2, null));
        entities.add(item);
        CompoundTag frame = entity("ItemFrame");
        frame.put("Item", ingot(1, null));
        entities.add(frame);
        CompoundTag zombie = entity("Zombie");
        ListTag worn = new ListTag();
        worn.add(ingot(1, null));
        for (int i = 0; i < 4; i++) worn.add(new CompoundTag());
        zombie.put("Equipment", worn);
        entities.add(zombie);
        entities.add(entity("somemod.Beast"));
        CompoundTag walker = entity("somemod.Walker");
        walker.putLong("UUIDMost", 11);
        walker.putLong("UUIDLeast", 12);
        walker.putString("Mood", "calm");
        CompoundTag pig = entity("Pig");
        pig.put("Riding", walker);
        entities.add(pig);
        level.put("Entities", entities);
        CompoundTag before = saved.copy();

        CompoundTag out = OriginalChunks.upgrade(saved, GAME, world.resolve("kept"), registries());
        assertEquals(before, saved);
        ListTag upTiles = out.getList("block_entities", Tag.TAG_COMPOUND);
        ListTag chest = named(upTiles, "id", "minecraft:chest").getList("Items", Tag.TAG_COMPOUND);
        assertEquals("minecraft:stone", chest.getCompound(0).getString("id"), "the game's own the game converts");
        assertIngot(chest.getCompound(1), 5);
        assertEquals(1, chest.getCompound(1).getByte("Slot"));
        CompoundTag barrel = named(upTiles, "id", "minecraft:barrel");
        assertEquals(machine, barrel.getCompound("legacy"), "the old tile entity, unchanged");
        assertEquals(34, barrel.getInt("x"));

        ListTag upEntities = out.getList("entities", Tag.TAG_COMPOUND);
        assertIngot(named(upEntities, "id", "minecraft:item").getCompound("Item"), 2);
        assertIngot(named(upEntities, "id", "minecraft:item_frame").getCompound("Item"), 1);
        // where the game's own upgrade puts a 1.7.10 mob's equipment is its business; the stack in it is the hosted one
        String mob = named(upEntities, "id", "minecraft:zombie").toString();
        assertTrue(mob.contains("minecraft:diamond") && !mob.contains(OriginalStacks.STAND_IN), mob);
        CompoundTag hosted = named(upEntities, "id", "somemod:walker");
        assertEquals("calm", hosted.getString("Mood"), "the mod's own data, unchanged");
        assertEquals(new java.util.UUID(11, 12), hosted.getUUID("UUID"));
        assertTrue(!named(upEntities, "id", "minecraft:pig").isEmpty(), "what rode it stands beside it");
        assertEquals(5, upEntities.size(), "the entity no mod has here is not in the chunk");

        CompoundTag kept = NbtIo.readCompressed(world.resolve("kept/c.2.-1.nbt"), NbtAccounter.unlimitedHeap());
        assertEquals("GoneThing", kept.getList("blockEntities", Tag.TAG_COMPOUND).getCompound(0).getString("id"));
        assertEquals("somemod.Beast", kept.getList("entities", Tag.TAG_COMPOUND).getCompound(0).getString("id"));
        assertEquals(4501, kept.getList("items", Tag.TAG_COMPOUND).getCompound(0).getShort("id"));
    }

    private static final UnaryOperator<CompoundTag> PLAYER = tag -> DataFixTypes.PLAYER.updateToCurrentVersion(DataFixers.getDataFixer(), tag,
            tag.contains("DataVersion") ? tag.getInt("DataVersion") : 99);

    private static CompoundTag player() {
        CompoundTag player = new CompoundTag();
        ListTag inventory = new ListTag(), ender = new ListTag();
        inventory.add(ingot(9, 0));
        inventory.add(ingot(1, 103)); // worn on the head
        ender.add(ingot(4, 5));
        player.put("Inventory", inventory);
        player.put("EnderItems", ender);
        return player;
    }

    @Test
    void aModInstalledLaterGetsItsBlocksBackOnce() throws Exception {
        table();
        Path kept = world.resolve("kept"), file = kept.resolve("c.2.-1.nbt");
        CompoundTag old = chunk();
        ListTag entities = new ListTag();
        entities.add(entity("somemod.Walker"));
        old.getCompound("Level").put("Entities", entities);
        OriginalChunks.lanes = () -> List.of();
        CompoundTag saved = OriginalChunks.upgrade(old, GAME, kept, registries());
        saved.putInt("DataVersion", net.minecraft.SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        saved.putString("Status", "minecraft:full"); // as this version saves it once the chunk has loaded
        assertTrue(at(saved, 3, 1, 2).isAir() && at(saved, 1, 1, 2).isAir());

        table(); // the next start: a new table object, and the mod is there
        CompoundTag read = OriginalChunks.upgrade(saved, GAME, kept, registries());
        assertEquals(LANE.block("somemod:low", 3), at(read, 1, 1, 2));
        CompoundTag walker = read.getList("entities", Tag.TAG_COMPOUND).getCompound(0);
        assertEquals("somemod:walker", walker.getString("id"));
        assertEquals(read, OriginalChunks.upgrade(saved, GAME, kept, registries()), "until it is saved, every read gets it");

        // the chunk has loaded, and the game stops before anything is saved
        OriginalKept.joined(walker.getUUID("UUID"));
        OriginalKept.newSession();
        assertEquals(read, OriginalChunks.upgrade(saved, GAME, kept, registries()), "nothing is lost, nothing is there twice");

        // the chunk is saved, its entities are not: the game stops in between
        OriginalKept.joined(walker.getUUID("UUID"));
        CompoundTag onDisk = read.copy();
        onDisk.remove("entities");
        OriginalKept.newSession();
        CompoundTag second = OriginalChunks.upgrade(onDisk, GAME, kept, registries());
        assertEquals(read, second, "the blocks are there once, and the entity comes again");
        assertEquals(4 - 1, NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getList("restored", Tag.TAG_COMPOUND).size(), "three blocks");

        // in the same session the chunk is read again while the entity is somewhere else
        OriginalKept.joined(walker.getUUID("UUID"));
        assertEquals(onDisk, OriginalChunks.upgrade(onDisk, GAME, kept, registries()));
        CompoundTag toSave = new CompoundTag(), cart = new CompoundTag();
        ListTag list = new ListTag(), riders = new ListTag();
        riders.add(walker.copy());
        cart.put("Passengers", riders);
        list.add(cart);
        toSave.put("Entities", list);
        // a save that fails says nothing, one that is written does
        OriginalKept.saving(toSave, java.util.concurrent.CompletableFuture.failedFuture(new java.io.IOException("disk full")));
        assertEquals(1, NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getList("entities", Tag.TAG_COMPOUND).size());
        var written = new java.util.concurrent.CompletableFuture<Void>();
        OriginalKept.saving(toSave, written);
        assertEquals(1, NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getList("entities", Tag.TAG_COMPOUND).size(), "not before it is on disk");
        written.complete(null);
        OriginalKept.newSession();

        CompoundTag after = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
        assertEquals(1, after.getList("blocks", Tag.TAG_COMPOUND).size(), "gone:block still has no mod");
        assertEquals(4, after.getList("restored", Tag.TAG_COMPOUND).size(), "three blocks and the entity");
        assertTrue(!after.toString().contains("giving"), after.toString());
        CompoundTag mined = onDisk.copy();
        mined.put("sections", saved.get("sections").copy());
        assertEquals(mined, OriginalChunks.upgrade(mined, GAME, kept, registries()), "a block broken since is not put back");
    }

    /** What an entity that came back was worth is in the world once it died or was picked up: it does not come back another time. */
    @Test
    void anEntityThatIsGoneStaysGoneOnceTheWorldIsSaved() throws Exception {
        table();
        Path kept = world.resolve("kept"), file = kept.resolve("c.2.-1.nbt");
        CompoundTag old = chunk();
        ListTag entities = new ListTag();
        entities.add(entity("somemod.Walker"));
        old.getCompound("Level").put("Entities", entities);
        OriginalChunks.lanes = () -> List.of();
        CompoundTag saved = OriginalChunks.upgrade(old, GAME, kept, registries());
        saved.putInt("DataVersion", net.minecraft.SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        saved.putString("Status", "minecraft:full");
        table();
        var id = OriginalChunks.upgrade(saved, GAME, kept, registries()).getList("entities", Tag.TAG_COMPOUND).getCompound(0).getUUID("UUID");
        OriginalKept.joined(id);
        OriginalKept.gone(id);
        OriginalKept.newSession();
        assertEquals(1, OriginalChunks.upgrade(saved, GAME, kept, registries()).getList("entities", Tag.TAG_COMPOUND).size(), "no save says that it was there");
        OriginalKept.joined(id);
        OriginalKept.gone(id);
        OriginalKept.savedWithoutGone();
        OriginalKept.newSession();
        assertEquals(0, OriginalChunks.upgrade(saved, GAME, kept, registries()).getList("entities", Tag.TAG_COMPOUND).size());
        assertEquals(0, NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getList("entities", Tag.TAG_COMPOUND).size());
    }

    /** The block of a mod that had stopped while loading was placed, its block entity set aside (#770): later it comes back, unless something is in it now. */
    @Test
    void aBlockPlacedWithoutItsDataGetsItBack() throws Exception {
        table();
        Path kept = world.resolve("kept"), file = kept.resolve("c.2.-1.nbt");
        OriginalChunks.lanes = () -> List.of((OriginalLane) java.lang.reflect.Proxy.newProxyInstance(OriginalLane.class.getClassLoader(), new Class<?>[] {OriginalLane.class},
                (proxy, method, args) -> method.getName().equals("block") ? LANE.block((String) args[0], (int) args[1])
                        : method.getName().equals("currentName") ? args[1] : method.getName().equals("reads") ? (Object) true : method.getReturnType() == boolean.class ? false : null));
        CompoundTag old = chunk(), machine = new CompoundTag();
        machine.putString("id", "SomeMachine");
        machine.putInt("x", 2 * 16 + 1);
        machine.putInt("y", 1);
        machine.putInt("z", -16 + 2);
        machine.putInt("Energy", 77);
        ListTag tiles = new ListTag();
        tiles.add(machine);
        old.getCompound("Level").put("TileEntities", tiles);
        CompoundTag saved = OriginalChunks.upgrade(old, GAME, kept, registries());
        saved.putInt("DataVersion", net.minecraft.SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        saved.putString("Status", "minecraft:full");
        assertEquals(LANE.block("somemod:low", 3), at(saved, 1, 1, 2));
        assertEquals(1, NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getList("blockEntities", Tag.TAG_COMPOUND).size());
        // what the block made for itself since, as the chunk was saved
        CompoundTag fresh = LANE.blockEntity(null, OriginalChunks.pos(machine), new CompoundTag() {{ putString("id", "SomeMachine"); }});
        saved.put("block_entities", new ListTag());
        saved.getList("block_entities", Tag.TAG_COMPOUND).add(fresh);

        table();
        CompoundTag used = saved.copy(), stack = new CompoundTag();
        stack.putShort("id", (short) 4);
        stack.putByte("Count", (byte) 1);
        used.getList("block_entities", Tag.TAG_COMPOUND).getCompound(0).getCompound("legacy").put("Slot", stack);
        assertEquals(used, OriginalChunks.upgrade(used, GAME, kept, registries()), "somebody put a stack into it");
        CompoundTag filled = saved.copy(), tank = new CompoundTag();
        tank.putString("FluidName", "water");
        tank.putInt("Amount", 1000);
        filled.getList("block_entities", Tag.TAG_COMPOUND).getCompound(0).getCompound("legacy").put("tank", tank);
        assertEquals(filled, OriginalChunks.upgrade(filled, GAME, kept, registries()), "somebody filled it");

        CompoundTag given = OriginalChunks.upgrade(saved, GAME, kept, registries());
        ListTag now = given.getList("block_entities", Tag.TAG_COMPOUND);
        assertEquals(1, now.size());
        assertEquals(77, now.getCompound(0).getCompound("legacy").getInt("Energy"));
        assertEquals(given, OriginalChunks.upgrade(saved, GAME, kept, registries()), "the game stopped before the chunk was saved");
        // the chunk is saved, and the mod's block starts anew
        CompoundTag later = given.copy();
        later.put("block_entities", saved.get("block_entities").copy());
        assertEquals(later, OriginalChunks.upgrade(later, GAME, kept, registries()), "once");
    }

    @Test
    void aKeptBlockDoesNotReplaceWhatIsThereNow() {
        table();
        Path kept = world.resolve("kept");
        OriginalChunks.lanes = () -> List.of();
        CompoundTag saved = OriginalChunks.upgrade(chunk(), GAME, kept, registries());
        saved.putInt("DataVersion", net.minecraft.SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        saved.putString("Status", "minecraft:full"); // as this version saves it once the chunk has loaded
        table();
        CompoundTag built = OriginalChunks.upgrade(saved, GAME, kept, registries()); // as if the player had built there
        assertEquals(built, OriginalChunks.upgrade(built, GAME, kept, registries()));
    }

    @Test
    void thePlayersStacksComeOver() {
        table();
        CompoundTag loaded = PLAYER.apply(OriginalPlayers.read(player()));
        OriginalPlayers.load(loaded, registries());
        ListTag inventory = loaded.getList("Inventory", Tag.TAG_COMPOUND);
        assertIngot(inventory.getCompound(0), 9);
        assertEquals(103, inventory.getCompound(1).getByte("Slot"));
        assertIngot(inventory.getCompound(1), 1);
        assertIngot(loaded.getList("EnderItems", Tag.TAG_COMPOUND).getCompound(0), 4);
    }

    /** The game's own entities of a 1.7.10 chunk come through its upgrade as it does them, with the mods' stacks they carry hosted. */
    @Test
    void vanillaMobsFramesAndChestMinecartsKeepWhatTheyHad() {
        table();
        CompoundTag saved = chunk();
        ListTag entities = new ListTag();
        CompoundTag sheep = entity("Sheep");
        sheep.putByte("Color", (byte) 14);
        sheep.putBoolean("Sheared", true);
        entities.add(sheep);
        CompoundTag wolf = entity("Wolf");
        wolf.putString("OwnerUUID", "0a0b0c0d-0000-0000-0000-000000000001");
        wolf.putByte("CollarColor", (byte) 4);
        entities.add(wolf);
        CompoundTag skeleton = entity("Skeleton");
        skeleton.putByte("SkeletonType", (byte) 1);
        entities.add(skeleton);
        CompoundTag cart = entity("MinecartChest");
        ListTag items = new ListTag();
        items.add(stack(1, 7, 0, 0));
        items.add(ingot(5, 13));
        cart.put("Items", items);
        entities.add(cart);
        CompoundTag frame = entity("ItemFrame");
        frame.put("Item", ingot(1, null));
        frame.putByte("ItemRotation", (byte) 3);
        entities.add(frame);
        saved.getCompound("Level").put("Entities", entities);

        ListTag out = OriginalChunks.upgrade(saved, GAME, world.resolve("kept"), registries()).getList("entities", Tag.TAG_COMPOUND);
        assertEquals(5, out.size(), out.toString());
        assertEquals(14, named(out, "id", "minecraft:sheep").getByte("Color"));
        assertEquals(11, named(out, "id", "minecraft:wolf").getByte("CollarColor"), "the game turns the old dye number round: 15 - 4");
        assertNotNull(named(out, "id", "minecraft:wither_skeleton"), out.toString());
        ListTag carried = named(out, "id", "minecraft:chest_minecart").getList("Items", Tag.TAG_COMPOUND);
        assertEquals("minecraft:stone", carried.getCompound(0).getString("id"));
        assertIngot(carried.getCompound(1), 5);
        assertEquals(13, carried.getCompound(1).getByte("Slot"));
        CompoundTag hung = named(out, "id", "minecraft:item_frame");
        assertIngot(hung.getCompound("Item"), 1);
        assertEquals(3, hung.getByte("ItemRotation"), "as the game's upgrade leaves it");
    }

    @Test
    void aPlayerKeepsExperienceSpawnAndEnderChest() {
        table();
        CompoundTag player = player();
        player.putInt("XpLevel", 30);
        player.putInt("XpTotal", 1395);
        player.putFloat("XpP", 0.5f);
        player.putInt("SpawnX", 100);
        player.putInt("SpawnY", 70);
        player.putInt("SpawnZ", -40);
        player.putInt("foodLevel", 11);
        CompoundTag loaded = PLAYER.apply(OriginalPlayers.read(player));
        OriginalPlayers.load(loaded, registries());
        assertEquals(30, loaded.getInt("XpLevel"));
        assertEquals(1395, loaded.getInt("XpTotal"));
        assertEquals(0.5f, loaded.getFloat("XpP"));
        assertEquals(100, loaded.getInt("SpawnX"));
        assertEquals(-40, loaded.getInt("SpawnZ"));
        assertEquals(11, loaded.getInt("foodLevel"));
        assertIngot(loaded.getList("EnderItems", Tag.TAG_COMPOUND).getCompound(0), 4);
        assertEquals(5, loaded.getList("EnderItems", Tag.TAG_COMPOUND).getCompound(0).getByte("Slot"));
    }

    /** 1.12.2: stacks are saved by name, and a shulker box carries its content with it; the game moves that into a component. */
    @Test
    void aModsStackInsideAShulkerBoxInTheInventoryComesOver() {
        table();
        CompoundTag inside = new CompoundTag();
        inside.putByte("Slot", (byte) 0);
        inside.putString("id", "somemod:ingot");
        inside.putByte("Count", (byte) 3);
        inside.putShort("Damage", (short) 2);
        ListTag content = new ListTag();
        content.add(inside);
        CompoundTag entityTag = new CompoundTag(), tag = new CompoundTag(), box = new CompoundTag();
        entityTag.put("Items", content);
        tag.put("BlockEntityTag", entityTag);
        box.putByte("Slot", (byte) 0);
        box.putString("id", "minecraft:purple_shulker_box");
        box.putByte("Count", (byte) 1);
        box.putShort("Damage", (short) 0);
        box.put("tag", tag);
        ListTag inventory = new ListTag();
        inventory.add(box);
        CompoundTag player = new CompoundTag();
        player.putInt("DataVersion", 1343);
        player.put("Inventory", inventory);

        CompoundTag loaded = PLAYER.apply(OriginalPlayers.read(player));
        OriginalPlayers.load(loaded, registries());
        String after = loaded.getList("Inventory", Tag.TAG_COMPOUND).getCompound(0).toString();
        ListTag held = loaded.getList("Inventory", Tag.TAG_COMPOUND).getCompound(0).getCompound("components").getList("minecraft:container", Tag.TAG_COMPOUND);
        CompoundTag item = held.getCompound(0).getCompound("item");
        assertEquals("minecraft:diamond", item.getString("id"), after);
        assertEquals(3, item.getInt("count"), after);
        assertTrue(!after.contains(OriginalStacks.STAND_IN), after);
    }

    @Test
    void aModInstalledLaterGetsItsStacksBackInContainersAndOnEntities() {
        table();
        CompoundTag stack = new CompoundTag();
        stack.putShort("id", (short) 4500);
        stack.putByte("Count", (byte) 5);
        stack.putShort("Damage", (short) 0);
        stack.putByte("Slot", (byte) 2);
        CompoundTag chest = new CompoundTag();
        chest.putString("id", "Chest");
        ListTag items = new ListTag();
        items.add(stack);
        chest.put("Items", items);
        CompoundTag saved = chunk();
        saved.getCompound("Level").getList("TileEntities", Tag.TAG_COMPOUND).add(chest);
        CompoundTag player = new CompoundTag(), entity = new CompoundTag();
        player.put("Inventory", items.copy());

        var installed = OriginalChunks.lanes;
        OriginalChunks.lanes = List::of;
        CompoundTag converted = OriginalChunks.upgrade(saved, GAME, world.resolve("kept"), registries());
        OriginalPlayers.read(player);
        entity.put("Item", player.getList("Inventory", Tag.TAG_COMPOUND).getCompound(0).copy());
        converted.putString("Status", "minecraft:full");
        converted.putInt("DataVersion", net.minecraft.SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        String without = converted.toString();
        assertTrue(without.contains(OriginalStacks.STAND_IN) && without.contains("somemod:ingot"), without);

        OriginalChunks.lanes = installed;
        String read = OriginalChunks.upgrade(converted, GAME, world.resolve("kept"), registries()).getList("block_entities", Tag.TAG_COMPOUND).toString();
        assertTrue(!read.contains(OriginalStacks.STAND_IN), read);
        OriginalPlayers.load(entity, registries());
        assertTrue(!entity.toString().contains(OriginalStacks.STAND_IN), entity.toString());
    }

    @Test
    void thePlayerInLevelDatIsWrappedWithTheFilesOwnTable() {
        table();
        CompoundTag root = new CompoundTag(), data = new CompoundTag(), fml = new CompoundTag();
        ListTag ids = new ListTag();
        CompoundTag one = new CompoundTag();
        one.putString("K", "\u0002somemod:ingot");
        one.putInt("V", 4500);
        ids.add(one);
        fml.put("ItemData", ids);
        data.put("Player", player());
        root.put("Data", data);
        root.put("FML", fml);
        OriginalIds.onLevelRead(new CompoundTag(), world.resolve("level.dat"));
        CompoundTag wrapped = OriginalPlayers.readLevel(root).getCompound("Data").getCompound("Player");
        assertEquals(OriginalStacks.STAND_IN, wrapped.getList("Inventory", Tag.TAG_COMPOUND).getCompound(0).getString("id"));
    }

    @Test
    void namedStacksOfLaterVersionsAreFoundByName() {
        table();
        CompoundTag player = new CompoundTag();
        player.putInt("DataVersion", 1343);
        ListTag inventory = new ListTag();
        CompoundTag named = new CompoundTag();
        named.putString("id", "somemod:ingot");
        named.putByte("Count", (byte) 3);
        named.putShort("Damage", (short) 0);
        named.putByte("Slot", (byte) 0);
        inventory.add(named);
        player.put("Inventory", inventory);
        CompoundTag loaded = PLAYER.apply(OriginalPlayers.read(player));
        OriginalPlayers.load(loaded, registries());
        assertEquals("minecraft:diamond", loaded.getList("Inventory", Tag.TAG_COMPOUND).getCompound(0).getString("id"));
    }

    @Test
    void aNumberedWorldStartsWithItsNumbers() {
        table();
        CompoundTag version = OriginalNumbers.saved().getCompound("1.7.10");
        assertEquals(200, version.getCompound("block").getCompound("numbers").getInt("somemod:low"));
        assertEquals(4500, version.getCompound("item").getCompound("numbers").getInt("somemod:ingot"));
        assertTrue(!version.getCompound("block").getCompound("numbers").contains("minecraft:stone"));
    }

    /** A number that nobody has in the world's own list was air there; the game's upgrade reads 188 as a fence. */
    @Test
    void aNumberTheWorldDoesNotListIsNoBlock() {
        table();
        CompoundTag saved = chunk();
        CompoundTag section = saved.getCompound("Level").getList("Sections", Tag.TAG_COMPOUND).getCompound(0);
        put(section.getByteArray("Blocks"), section.getByteArray("Add"), section.getByteArray("Data"), 11, 1, 3, 188, 0);
        CompoundTag[] given = new CompoundTag[1];
        OriginalChunks.upgrade(saved, tag -> {
            given[0] = tag.copy();
            return GAME.apply(tag);
        }, world.resolve("kept"), registries());
        assertEquals(0, given[0].getCompound("Level").getList("Sections", Tag.TAG_COMPOUND).getCompound(0).getByteArray("Blocks")[1 << 8 | 3 << 4 | 11]);
        assertEquals(1, given[0].getCompound("Level").getList("Sections", Tag.TAG_COMPOUND).getCompound(0).getByteArray("Blocks")[0], "the game's own stay");
    }

    /** 1.12.2 worlds name four kinds of things by number, and mods save such numbers as they are. */
    @Test
    void a1122WorldStartsWithItsNumbers() {
        CompoundTag registries = new CompoundTag();
        for (String[] e : new String[][] {{"blocks", "somemod:rock", "300"}, {"items", "somemod:ingot", "4500"}, {"potions", "somemod:sleep", "40"},
                {"enchantments", "somemod:edge", "80"}}) {
            CompoundTag one = new CompoundTag(), of = new CompoundTag();
            one.putString("K", e[1]);
            one.putInt("V", Integer.parseInt(e[2]));
            ListTag list = new ListTag();
            list.add(one);
            of.put("ids", list);
            registries.put("minecraft:" + e[0], of);
        }
        CompoundTag fml = new CompoundTag(), root = new CompoundTag(), data = new CompoundTag();
        fml.put("Registries", registries);
        data.putInt("DataVersion", 1343);
        root.put("Data", data);
        root.put("FML", fml);
        OriginalIds.onLevelRead(root, world.resolve("level.dat"));
        OriginalChunks.lanes = () -> List.of(LANE);
        CompoundTag tables = OriginalNumbers.saved().getCompound("1.12.2");
        assertEquals(300, tables.getCompound("block").getCompound("numbers").getInt("somemod:rock"));
        assertEquals(4500, tables.getCompound("item").getCompound("numbers").getInt("somemod:ingot"));
        assertEquals(40, tables.getCompound("potion").getCompound("numbers").getInt("somemod:sleep"));
        assertEquals(80, tables.getCompound("enchantment").getCompound("numbers").getInt("somemod:edge"));
        assertTrue(!OriginalNumbers.saved().contains("1.7.10"));
        // and still after the game dropped FML's table with its first write
        CompoundTag written = new CompoundTag();
        written.put("Data", new CompoundTag());
        OriginalIds.onLevelWrite(written, world.resolve("level.dat"));
        OriginalIds.onLevelRead(written, world.resolve("level.dat"));
        assertEquals(tables, OriginalNumbers.saved().getCompound("1.12.2"));
        // 1.8 still wrote the one list of 1.7.10, and its mods run on 1.12.2's platform
        written.getCompound("legacyconnector_original").putBoolean("numbered", true);
        OriginalIds.onLevelRead(written, world.resolve("level.dat"));
        assertEquals(tables, OriginalNumbers.saved().getCompound("1.12.2"));
    }

    /** The question of a world that is converted names only the mods that are not here, and its backup cannot be declined. */
    @Test
    void theQuestionBacksUpAlways() {
        table();
        org.kylebeep.legacyconnector.core.WorldQuestion.begin();
        org.kylebeep.legacyconnector.core.OriginalWorld.onLevelRead(originalLevel(), world);
        var question = org.kylebeep.legacyconnector.core.WorldQuestion.take();
        System.setProperty("fml.doNotBackup", "true");
        try {
            assertTrue(question.backs());
            String said = question.message(true).getString();
            assertTrue(said.contains("converts") && said.contains("- somemod"), said);
        } finally {
            System.clearProperty("fml.doNotBackup");
        }
    }

    private static CompoundTag originalLevel() {
        CompoundTag root = new CompoundTag(), fml = new CompoundTag(), one = new CompoundTag();
        ListTag ids = new ListTag();
        one.putString("K", "\u0002somemod:ingot");
        one.putInt("V", 4500);
        ids.add(one);
        fml.put("ItemData", ids);
        root.put("Data", new CompoundTag());
        root.put("FML", fml);
        return root;
    }
}
