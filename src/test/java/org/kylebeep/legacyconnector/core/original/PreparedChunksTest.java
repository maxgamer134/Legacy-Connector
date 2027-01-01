package org.kylebeep.legacyconnector.core.original;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.zip.DeflaterOutputStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A mod unpacks a finished map of 1.7.10 into its dimension's folder after the world was opened, and its generator makes nothing. */
class PreparedChunksTest {
    private static final ResourceKey<Level> MAZE = ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("somemod", "maze"));
    private static final ChunkPos POS = new ChunkPos(33, -2);

    private static final OriginalLane LANE = new OriginalLane() {
        @Override
        public BlockState block(String name, int meta) {
            return name.equals("somemod:door") ? Blocks.WHEAT.defaultBlockState().setValue(net.minecraft.world.level.block.CropBlock.AGE, meta) : null;
        }

        @Override
        public CompoundTag item(String name, CompoundTag stack, HolderLookup.Provider registries) {
            return null;
        }

        @Override
        public CompoundTag blockEntity(BlockState state, BlockPos pos, CompoundTag tile) {
            return null;
        }

        @Override
        public String dimensionFolder(ResourceKey<Level> dimension) {
            return dimension == MAZE ? "DIM77" : null;
        }

        @Override
        public OriginalIds numbersOfNewWorld() {
            return OriginalIds.of(Map.of(176, "somemod:door"), Map.of(), false);
        }
    };

    private static final HolderLookup.Provider REGISTRIES = RegistryAccess.EMPTY;
    private static final UnaryOperator<CompoundTag> GAME = tag -> DataFixTypes.CHUNK.updateToCurrentVersion(DataFixers.getDataFixer(), tag,
            tag.contains("DataVersion") ? tag.getInt("DataVersion") : 99);
    /** What the level does with a chunk tag, old blocks of mods included. */
    private static final UnaryOperator<CompoundTag> LEVEL = tag -> OriginalChunks.upgrade(tag, GAME, null, REGISTRIES);

    @TempDir
    Path world;
    private Supplier<List<OriginalLane>> before;

    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @BeforeEach
    void lane() {
        before = OriginalChunks.lanes;
        OriginalIds.forget();
        OriginalChunks.lanes = () -> List.of(LANE);
        PreparedChunks.open(MAZE, world, world.resolve("dimensions/somemod/maze"));
    }

    @AfterEach
    void back() {
        OriginalChunks.lanes = before;
        PreparedChunks.onServerStopped();
    }

    /** As 1.7.10 saved it; empty: without a section. */
    private static CompoundTag old(boolean empty) {
        ListTag sections = new ListTag();
        if (!empty) {
            byte[] blocks = new byte[4096], data = new byte[2048];
            Arrays.fill(blocks, 0, 256, (byte) 1);
            blocks[256 + 2 * 16 + 1] = (byte) 176; // 1, 1, 2
            data[(256 + 2 * 16 + 1) >> 1] = (byte) (5 << 4);
            CompoundTag s = new CompoundTag();
            s.putByte("Y", (byte) 0);
            s.putByteArray("Blocks", blocks);
            s.putByteArray("Data", data);
            s.putByteArray("BlockLight", new byte[2048]);
            s.putByteArray("SkyLight", new byte[2048]);
            sections.add(s);
        }
        CompoundTag level = new CompoundTag(), root = new CompoundTag();
        level.putInt("xPos", POS.x);
        level.putInt("zPos", POS.z);
        level.putByte("TerrainPopulated", (byte) 1);
        level.putByte("LightPopulated", (byte) 1);
        level.put("Sections", sections);
        level.put("Entities", new ListTag());
        level.put("TileEntities", new ListTag());
        root.put("Level", level);
        return root;
    }

    private Path unpack(CompoundTag chunk, int missing) throws Exception {
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(new DeflaterOutputStream(packed))) {
            NbtIo.write(chunk, out);
        }
        byte[] data = packed.toByteArray();
        ByteBuffer file = ByteBuffer.allocate(8192 + 5 + data.length);
        file.putInt((POS.x & 31) * 4 + (POS.z & 31) * 128, 2 << 8 | 1);
        file.putInt(8192, data.length + 1).put(8196, (byte) 2).put(8197, data);
        Path region = world.resolve("DIM77/region/r.1.-1.mca");
        Files.createDirectories(region.getParent());
        Files.write(region, Arrays.copyOf(file.array(), file.capacity() - missing));
        return region;
    }

    private static CompoundTag modern(String block) {
        CompoundTag entry = new CompoundTag(), states = new CompoundTag(), section = new CompoundTag(), chunk = new CompoundTag();
        entry.putString("Name", block);
        ListTag palette = new ListTag(), sections = new ListTag();
        palette.add(entry);
        states.put("palette", palette);
        section.putByte("Y", (byte) 0);
        section.put("block_states", states);
        sections.add(section);
        chunk.put("sections", sections);
        return chunk;
    }

    private static Optional<CompoundTag> read(Optional<CompoundTag> saved) {
        return PreparedChunks.read(MAZE, POS, saved, LEVEL);
    }

    private static BlockState at(CompoundTag chunk, int x, int y, int z) {
        return OriginalChunks.stateAt(chunk, new BlockPos(x, y, z));
    }

    /** Forge made it for every dimension: some archives begin with a file, which fails without the folder. */
    @Test
    void theOldFolderIsThereWhenTheWorldOpens() {
        assertTrue(Files.isDirectory(world.resolve("DIM77")));
        assertFalse(Files.exists(world.resolve("DIM77/region")));
    }

    @Test
    void aPreparedChunkIsReadWithTheModsOwnBlocks() throws Exception {
        assertEquals(Optional.empty(), read(Optional.empty()), "nothing unpacked yet");
        Path file = unpack(old(false), 0);
        byte[] bytes = Files.readAllBytes(file);
        CompoundTag chunk = read(Optional.empty()).orElseThrow();
        assertEquals(Blocks.STONE.defaultBlockState(), at(chunk, 7, 0, 7));
        assertEquals(LANE.block("somemod:door", 5), at(chunk, 1, 1, 2));
        assertNull(OriginalIds.current(), "the table is only for the chunk");
        assertTrue(Arrays.equals(bytes, Files.readAllBytes(file)), "the mod's file is only read");
        assertEquals(Optional.empty(), PreparedChunks.read(MAZE, new ChunkPos(34, -2), Optional.empty(), LEVEL), "no such chunk in the file");
    }

    /** A world from before this: the dungeon was entered and its chunks are saved without a block. */
    @Test
    void aChunkSavedWithoutBlocksGivesWay() throws Exception {
        unpack(old(false), 0);
        assertEquals(Blocks.STONE.defaultBlockState(), at(read(Optional.of(modern("minecraft:air"))).orElseThrow(), 7, 0, 7));
    }

    @Test
    void whatWasPlayedStays() throws Exception {
        unpack(old(false), 0);
        Optional<CompoundTag> played = Optional.of(modern("minecraft:torch"));
        assertSame(played, read(played));
        CompoundTag chest = modern("minecraft:air");
        ListTag tiles = new ListTag();
        tiles.add(new CompoundTag());
        chest.put("block_entities", tiles);
        Optional<CompoundTag> held = Optional.of(chest);
        assertSame(held, read(held));
    }

    @Test
    void anEmptyPreparedChunkReplacesNothing() throws Exception {
        unpack(old(true), 0);
        Optional<CompoundTag> saved = Optional.of(modern("minecraft:air"));
        assertSame(saved, read(saved));
        assertTrue(read(Optional.empty()).isPresent(), "but it is the chunk where the game has none");
    }

    @Test
    void aFileStillBeingWrittenIsLeftAlone() throws Exception {
        unpack(old(false), 20);
        assertEquals(Optional.empty(), read(Optional.empty()));
    }

    @Test
    void otherDimensionsAreNotAsked() {
        assertFalse(PreparedChunks.has(Level.NETHER));
        PreparedChunks.open(MAZE, world, world.resolve("DIM77"));
        assertFalse(PreparedChunks.has(MAZE), "an original world's dimension is stored in that folder itself");
    }

    /** The lowest free number, as Forge gave them: a map made with one mod alone counts on it. */
    @Test
    void numbersAreGivenFromTheLowestFreeOne() {
        assertEquals(List.of(165, 166, 167, 168, 169, 176, 177), OriginalNumbers.lowestFree(7, n -> n < 165 || n >= 170 && n <= 175));
    }
}
