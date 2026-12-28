package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Supplier;
import java.util.zip.DeflaterOutputStream;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;

/** A chunk the present game saved, as an old map mod reads it from the region file. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class OldChunkFormatTest {
    private static Block[] WOOL; // the blocks need the game started

    @TempDir
    Path folder;
    private Supplier<Path> before;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        WOOL = new Block[] {Blocks.WHITE_WOOL, Blocks.ORANGE_WOOL, Blocks.MAGENTA_WOOL, Blocks.LIGHT_BLUE_WOOL, Blocks.YELLOW_WOOL, Blocks.LIME_WOOL,
            Blocks.PINK_WOOL, Blocks.GRAY_WOOL, Blocks.LIGHT_GRAY_WOOL, Blocks.CYAN_WOOL, Blocks.PURPLE_WOOL, Blocks.BLUE_WOOL, Blocks.BROWN_WOOL, Blocks.GREEN_WOOL,
            Blocks.RED_WOOL, Blocks.BLACK_WOOL};
        TestStates.number(Blocks.AIR, Blocks.STONE);
        TestStates.number(WOOL);
    }

    @BeforeEach
    void world() {
        before = LiveRegions.world;
        LiveRegions.world = () -> folder;
    }

    @AfterEach
    void back() {
        LiveRegions.world = before;
    }

    private static final class TestStates {
        static void number(Block... blocks) {
            for (Block b : blocks) {
                for (BlockState s : b.getStateDefinition().getPossibleStates()) if (Block.BLOCK_STATE_REGISTRY.getId(s) < 0) Block.BLOCK_STATE_REGISTRY.add(s);
            }
        }
    }

    /** A section with its blocks packed by the game's own codec. */
    private static CompoundTag section(int y, java.util.function.IntFunction<Block> at) {
        var air = Blocks.AIR.defaultBlockState();
        var states = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, air, PalettedContainer.Strategy.SECTION_STATES);
        for (int i = 0; i < 4096; i++) states.set(i & 15, i >> 8, i >> 4 & 15, at.apply(i).defaultBlockState());
        var codec = PalettedContainer.codecRW(Block.BLOCK_STATE_REGISTRY, BlockState.CODEC, PalettedContainer.Strategy.SECTION_STATES, air);
        CompoundTag s = new CompoundTag();
        s.putByte("Y", (byte) y);
        s.put("block_states", codec.encodeStart(NbtOps.INSTANCE, states).getOrThrow());
        CompoundTag biomes = new CompoundTag();
        ListTag palette = new ListTag();
        palette.add(StringTag.valueOf("minecraft:plains"));
        palette.add(StringTag.valueOf("minecraft:desert"));
        biomes.put("palette", palette);
        var bits = new SimpleBitStorage(1, 64);
        for (int i = 0; i < 64; i++) bits.set(i, (i & 3) == 3 ? 1 : 0); // x 12 to 15
        biomes.putLongArray("data", bits.getRaw());
        s.put("biomes", biomes);
        return s;
    }

    private static CompoundTag chunk() {
        CompoundTag c = new CompoundTag();
        c.putInt("DataVersion", SharedConstants.getCurrentVersion().dataVersion().version());
        c.putInt("xPos", 2);
        c.putInt("yPos", -4);
        c.putInt("zPos", 0);
        c.putLong("LastUpdate", 77);
        c.putLong("InhabitedTime", 5);
        c.putString("Status", "minecraft:full");
        c.putBoolean("isLightOn", true);
        ListTag sections = new ListTag();
        sections.add(section(-1, i -> Blocks.STONE));
        CompoundTag stone = section(0, i -> Blocks.STONE);
        sections.add(stone);
        // 17 kinds of block need five bits a place
        CompoundTag wool = section(1, i -> i >> 8 > 3 ? Blocks.AIR : WOOL[i & 15]);
        byte[] sky = new byte[2048];
        sky[2047] = (byte) 0xF0;
        wool.putByteArray("SkyLight", sky);
        sections.add(wool);
        sections.add(section(2, i -> Blocks.AIR));
        sections.add(section(3, i -> i == 0 ? Blocks.STONE : Blocks.AIR));
        c.put("sections", sections);
        c.put("block_entities", new ListTag());
        return c;
    }

    /** What the game's region file holds. */
    private File saved(byte[] data) throws Exception {
        File file = folder.resolve("region").resolve("r.0.0.mca").toFile();
        Files.createDirectories(file.toPath().getParent());
        var packed = new ByteArrayOutputStream();
        try (var out = new DeflaterOutputStream(packed)) {
            out.write(data);
        }
        try (var out = new RandomAccessFile(file, "rw")) {
            out.setLength(8192);
            out.seek(2 * 4L);
            out.writeInt(2 << 8 | packed.size() / 4096 + 1);
            out.seek(8192);
            out.writeInt(packed.size() + 1);
            out.writeByte(2);
            out.write(packed.toByteArray());
        }
        return file;
    }

    private static byte[] bytes(CompoundTag tag) throws Exception {
        var out = new ByteArrayOutputStream();
        NbtIo.write(tag, new DataOutputStream(out));
        return out.toByteArray();
    }

    private static void checkBlocks(CompoundTag level) {
        assertEquals(2, level.getIntOr("xPos", 0));
        assertTrue(level.getBooleanOr("TerrainPopulated", false));
        assertTrue(level.getBooleanOr("LightPopulated", false));
        assertEquals(77, level.getLongOr("LastUpdate", 0L));
        ListTag sections = org.kylebeep.legacyconnector.core.OldNbt.list(level, "Sections", 10);
        assertEquals(3, sections.size(), "no section of air, none below the old world");
        CompoundTag stone = sections.getCompoundOrEmpty(0), wool = sections.getCompoundOrEmpty(1), top = sections.getCompoundOrEmpty(2);
        assertEquals(0, stone.getByteOr("Y", (byte) 0));
        assertEquals(3, top.getByteOr("Y", (byte) 0));
        assertEquals(1, stone.getByteArray("Blocks").orElseGet(() -> new byte[0])[4095]);
        assertFalse(stone.contains("Add"));
        for (int x = 0; x < 16; x++) {
            assertEquals(35, wool.getByteArray("Blocks").orElseGet(() -> new byte[0])[x]);
        }
        assertEquals(1 << 4, wool.getByteArray("Data").orElseGet(() -> new byte[0])[0] & 255, "white at x 0, orange at x 1");
        assertEquals(15 << 4 | 14, wool.getByteArray("Data").orElseGet(() -> new byte[0])[7] & 255, "red at x 14, black at x 15");
        assertEquals(0, wool.getByteArray("Blocks").orElseGet(() -> new byte[0])[4 << 8]);
        assertEquals(0xF0, wool.getByteArray("SkyLight").orElseGet(() -> new byte[0])[2047] & 255);
        assertEquals(0, stone.getByteArray("SkyLight").orElseGet(() -> new byte[0])[0], "dark below");
        assertEquals(255, top.getByteArray("SkyLight").orElseGet(() -> new byte[0])[0] & 255, "open sky above the last lit section");
        assertEquals(49, level.getIntArray("HeightMap").orElseGet(() -> new int[0])[0], "the block over the top one");
        assertEquals(20, level.getIntArray("HeightMap").orElseGet(() -> new int[0])[1]);
        assertEquals(1, level.getByteArray("Biomes").orElseGet(() -> new byte[0])[1], "plains");
        assertEquals(2, level.getByteArray("Biomes").orElseGet(() -> new byte[0])[12], "desert");
    }

    @Test
    void a1710ModReadsTheOldShape() throws Exception {
        var region = new legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.RegionFile(saved(bytes(chunk())));
        CompoundTag root = NbtIo.read(region.getChunkDataInputStream(2, 0));
        assertFalse(root.contains("DataVersion"));
        assertEquals(1, root.getCompoundOrEmpty("Level").getByteOr("V", (byte) 0));
        checkBlocks(root.getCompoundOrEmpty("Level"));
    }

    @Test
    void a1122ModReadsTheOldShape() throws Exception {
        var region = new legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.RegionFile(saved(bytes(chunk())));
        CompoundTag root = NbtIo.read(region.getChunkDataInputStream(2, 0));
        assertEquals(1343, root.getIntOr("DataVersion", 0));
        checkBlocks(root.getCompoundOrEmpty("Level"));
    }

    /** What a mod put into the chunk as it was saved (Forge's ChunkDataEvent) it finds where it put it, with none of today's tags beside it. */
    @Test
    void aModsOwnDataIsThere() throws Exception {
        CompoundTag chunk = chunk();
        chunk.put("structures", new CompoundTag());
        chunk.put("Heightmaps", new CompoundTag());
        CompoundTag own = new CompoundTag();
        own.putLong("stamp", 42);
        chunk.put("OwnStamp", own);
        CompoundTag inLevel = new CompoundTag();
        inLevel.putInt("OwnCount", 7);
        inLevel.putInt("xPos", 99);
        chunk.put("Level", inLevel);
        File file = saved(bytes(chunk));
        CompoundTag seven = NbtIo.read(new legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.RegionFile(file).getChunkDataInputStream(2, 0));
        CompoundTag twelve = NbtIo.read(new legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.RegionFile(file).getChunkDataInputStream(2, 0));
        for (CompoundTag root : new CompoundTag[] {seven, twelve}) {
            assertEquals(own, root.get("OwnStamp"));
            assertEquals(7, root.getCompoundOrEmpty("Level").getIntOr("OwnCount", 0));
            checkBlocks(root.getCompoundOrEmpty("Level"));
            for (String today : new String[] {"sections", "structures", "Heightmaps", "Status", "xPos"}) assertFalse(root.contains(today), today);
            assertFalse(OldChunkFormat.changed(root.copy()));
            root.getCompoundOrEmpty("OwnStamp").putLong("stamp", 43);
            assertTrue(OldChunkFormat.changed(root), "a change beside Level is one too");
        }
    }

    /** A backup mod reads a chunk and writes it into a region file of its own: nothing of it is lost, not even when the mod wrote something into it. */
    @Test
    void aCopyIsComplete() throws Exception {
        CompoundTag chunk = chunk();
        chunk.putString("a_later_field", "kept");
        byte[] data = bytes(chunk);
        File file = saved(data);
        for (boolean changed : new boolean[] {false, true}) {
            File copy = folder.resolve("backup" + changed).resolve("region").resolve("r.0.0.mca").toFile();
            Files.createDirectories(copy.toPath().getParent());
            var from = new legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.RegionFile(file);
            var to = new legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.RegionFile(copy);
            var tag = legacyconnector.v1_7_10.net.minecraft.nbt.CompressedStreamTools.read(from.getChunkDataInputStream(2, 0));
            if (changed) tag.getCompoundTag("Level").setLong("InhabitedTime", 0);
            try (var out = to.getChunkDataOutputStream(2, 0)) {
                legacyconnector.v1_7_10.net.minecraft.nbt.CompressedStreamTools.write(tag, (java.io.DataOutput) out);
            }
            to.close();
            assertArrayEquals(data, raw(copy));

            var from12 = new legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.RegionFile(file);
            var to12 = new legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.RegionFile(copy);
            try (var in = from12.getChunkDataInputStream(2, 0); var out = to12.getChunkDataOutputStream(2, 0)) {
                out.write(in.readAllBytes());
            }
            to12.close();
            from12.close();
            assertArrayEquals(data, raw(copy));
        }
    }

    /** What a mod writes that came from no chunk stays, and a stream it never closes stores nothing. */
    @Test
    void ownDataIsWrittenAsItIs() throws Exception {
        File file = folder.resolve("own").resolve("region").resolve("r.0.0.mca").toFile();
        Files.createDirectories(file.toPath().getParent());
        var region = new legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.RegionFile(file);
        region.getChunkDataOutputStream(2, 0).write(1);
        assertFalse(region.isChunkSaved(2, 0));
        for (byte[] data : new byte[][] {"own data".getBytes(), {10, 0, 0, 99, 5}, bytes(new CompoundTag())}) {
            try (var out = region.getChunkDataOutputStream(2, 0)) {
                out.write(data);
            }
            assertArrayEquals(data, raw(file));
        }
        region.close();
    }

    /** The chunk as it lies in the file. */
    private static byte[] raw(File file) throws Exception {
        try (var in = new RandomAccessFile(file, "r")) {
            in.seek(2 * 4L);
            in.seek((in.readInt() >> 8) * 4096L);
            byte[] packed = new byte[in.readInt() - 1];
            assertEquals(2, in.readByte());
            in.readFully(packed);
            return new java.util.zip.InflaterInputStream(new java.io.ByteArrayInputStream(packed)).readAllBytes();
        }
    }

    @Test
    void largeNumbers() {
        CompoundTag root = new OldChunkFormat(0, s -> s.is(Blocks.STONE) ? 0x5ABC << 4 | 3 : 0, id -> -1).convert(chunk());
        CompoundTag stone = org.kylebeep.legacyconnector.core.OldNbt.list(root.getCompoundOrEmpty("Level"), "Sections", 10).getCompoundOrEmpty(0);
        assertEquals((byte) 0xBC, stone.getByteArray("Blocks").orElseGet(() -> new byte[0])[1]);
        assertEquals((byte) 0xAA, stone.getByteArray("Add").orElseGet(() -> new byte[0])[0]);
        assertEquals((byte) 0x55, stone.getByteArray("Add2").orElseGet(() -> new byte[0])[0]);
        assertEquals((byte) 0x33, stone.getByteArray("Data").orElseGet(() -> new byte[0])[0]);
        assertEquals((byte) 255, root.getCompoundOrEmpty("Level").getByteArray("Biomes").orElseGet(() -> new byte[0])[0], "not decided");
    }

    /** A chunk in the old shape and a mod's own data come back byte for byte. */
    @Test
    void whatIsNoNewChunkStays() throws Exception {
        CompoundTag old = new CompoundTag();
        old.put("Level", new CompoundTag());
        old.putInt("DataVersion", 1343);
        for (byte[] data : new byte[][] {bytes(old), {10, 0, 0, 99, 5}, "own data".getBytes()}) {
            File file = saved(data);
            assertArrayEquals(data, new legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.RegionFile(file).getChunkDataInputStream(2, 0).readAllBytes());
            assertArrayEquals(data, new legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.RegionFile(file).getChunkDataInputStream(2, 0).readAllBytes());
        }
        DataInputStream in = new DataInputStream(new java.io.ByteArrayInputStream(bytes(chunk())));
        assertSame(in, new OldChunkFormat(0, s -> 0, id -> 0).read(new File("own/r.0.0.mca"), in), "a file elsewhere is not opened at all");
    }
}
