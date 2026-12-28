package org.kylebeep.legacyconnector.core;

import com.mojang.logging.LogUtils;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Set;
import java.util.function.ToIntFunction;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * A saved chunk of the present game in the shape 1.7.10 and 1.12.2 saved it, for old mods that read region files themselves (map mods): one {@code Level}
 * tag, sections with block numbers and metadata, one biome number per column. Only what a mod reads is translated, never the file.
 *
 * <p>The old world was 256 blocks high from 0 on: what lies below or above is left out. {@code Entities} is empty, as entities have files of their own now,
 * and {@code TileTicks} is missing, as it was for a chunk without any; {@code TileEntities} holds the block entities as the present game saves them. What a
 * mod put into the chunk's data as it was saved (Forge's {@code ChunkDataEvent}) is where the mod put it, beside {@code Level} or in it. A block
 * number above 4095, which the old game did not have, puts its highest bits in {@code Add2}, the name map mods know from the mods that raised that limit.
 *
 * <p>A backup mod copies chunks from one region file into another. The chunk it reads therefore carries the present game's data along ({@link #SAVED}), and
 * {@link #writing} stores that, so a copy is as complete as the chunk it was made from.
 */
public final class OldChunkFormat {
    private static final org.slf4j.Logger LOG = LogUtils.getLogger();
    /** 1.12.2's {@code DataVersion}: a chunk up to it is in the old shape already. */
    public static final int VERSION_1122 = 1343;
    /** Beside {@code Level}: the bytes the chunk was made from. A byte array, which every reader of the old data format knows. */
    private static final String SAVED = "legacyconnector:saved";
    /** Beside it: the hash of all the rest, to see whether the mod changed something. */
    private static final String SAVED_HASH = "legacyconnector:saved_hash";
    /** What the present game and NeoForge write into a chunk ({@code ChunkSerializer.write}); every other tag is a mod's own. */
    static final Set<String> TODAYS = Set.of("DataVersion", "xPos", "yPos", "zPos", "LastUpdate", "InhabitedTime", "Status", "blending_data",
            "below_zero_retrogen", "UpgradeData", "sections", "isLightOn", "block_entities", "entities", "CarvingMasks", "block_ticks", "fluid_ticks",
            "PostProcessing", "Heightmaps", "structures", net.neoforged.neoforge.common.world.LevelChunkAuxiliaryLightManager.LIGHT_NBT_KEY,
            net.neoforged.neoforge.attachment.AttachmentHolder.ATTACHMENTS_NBT_KEY);
    private static volatile boolean told;
    /** The files a mod's change was left out of: one line in the log for each. */
    private static final Set<File> TOLD_CHANGED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private final int dataVersion;
    private final ToIntFunction<BlockState> numbers;
    private final ToIntFunction<Identifier> biomes;

    /**
     * @param dataVersion the version the old game wrote beside {@code Level}, 0 for 1.7.10, which wrote {@code V:1} in it
     * @param numbers     the block's number and its metadata, {@code number << 4 | metadata}
     * @param biomes      the biome's number; -1 (saved as 255) for "not decided", which made the old chunk ask the biome provider
     */
    public OldChunkFormat(int dataVersion, ToIntFunction<BlockState> numbers, ToIntFunction<Identifier> biomes) {
        this.dataVersion = dataVersion;
        this.numbers = numbers;
        this.biomes = biomes;
    }

    /** The chunk's data as the old game had it; anything else (a chunk in the old shape, a mod's own data) as it is. */
    public DataInputStream read(File file, DataInputStream in) {
        if (in == null || file.getParentFile() == null || !file.getParentFile().getName().equals("region") || !file.getName().endsWith(".mca")) return in;
        byte[] data;
        try (in) {
            data = in.readAllBytes();
        } catch (IOException e) {
            return null; // as for a chunk that cannot be read
        }
        // every chunk is a compound without a name
        if (data.length > 3 && data[0] == Tag.TAG_COMPOUND && data[1] == 0 && data[2] == 0) {
            try {
                CompoundTag old = convert(NbtIo.read(new DataInputStream(new ByteArrayInputStream(data)), NbtAccounter.unlimitedHeap()));
                if (old != null) {
                    int hash = old.hashCode();
                    old.putByteArray(SAVED, data);
                    old.putInt(SAVED_HASH, hash);
                    var out = new ByteArrayOutputStream();
                    NbtIo.write(old, new DataOutputStream(out));
                    data = out.toByteArray();
                }
            } catch (IOException | RuntimeException e) {
                if (!told) LOG.warn("A saved chunk of {} could not be translated for an old mod, which gets the present game's data (told once)", file.getName(), e);
                told = true;
            }
        }
        return new DataInputStream(new ByteArrayInputStream(data));
    }

    /**
     * What a mod writes a chunk to: once closed, {@code out} gets the data and is closed. A chunk that came from {@link #read} is stored as the present game
     * saved it. A change the mod made in it is not (the log says so once a file): the old shape lacks too much for the present game to take it back.
     */
    public static DataOutputStream writing(File file, DataOutputStream out) {
        if (out == null) return null;
        return new DataOutputStream(new ByteArrayOutputStream() {
            private boolean closed;

            @Override
            public void close() throws IOException {
                if (closed) return;
                closed = true;
                byte[] data = toByteArray();
                byte[] saved = saved(file, data);
                try (out) {
                    out.write(saved == null ? data : saved);
                }
            }
        });
    }

    /** The present game's data a translated chunk carries, null for anything else. */
    private static byte[] saved(File file, byte[] data) {
        if (data.length < 4 || data[0] != Tag.TAG_COMPOUND || data[1] != 0 || data[2] != 0) return null;
        CompoundTag chunk;
        try {
            chunk = NbtIo.read(new DataInputStream(new ByteArrayInputStream(data)), NbtAccounter.unlimitedHeap());
        } catch (IOException | RuntimeException e) {
            return null; // a mod's own data
        }
        if (!org.kylebeep.legacyconnector.core.OldNbt.contains(chunk, SAVED, Tag.TAG_BYTE_ARRAY)) return null;
        byte[] saved = chunk.getByteArray(SAVED).orElseGet(() -> new byte[0]);
        if (changed(chunk) && TOLD_CHANGED.add(file)) {
            LOG.warn("A mod's change in the saved chunk {}, {} is left out of {}, the chunk is written as the game saved it (told once a file)",
                    chunk.getCompoundOrEmpty("Level").getIntOr("xPos", 0), chunk.getCompoundOrEmpty("Level").getIntOr("zPos", 0), file.getName());
        }
        return saved;
    }

    /** Whether a mod changed a chunk it got from {@link #read}, in {@code Level} or beside it. Takes the marks out of it. */
    static boolean changed(CompoundTag chunk) {
        int hash = chunk.getIntOr(SAVED_HASH, 0);
        chunk.remove(SAVED);
        chunk.remove(SAVED_HASH);
        return chunk.hashCode() != hash;
    }

    /** The old shape of {@code chunk}, or null when it is not a chunk of a newer game. */
    public CompoundTag convert(CompoundTag chunk) {
        int version = chunk.getIntOr("DataVersion", 0);
        if (version <= VERSION_1122) return null;
        int current = SharedConstants.getCurrentVersion().dataVersion().version();
        if (version < current && (org.kylebeep.legacyconnector.core.OldNbt.contains(chunk, "Level", Tag.TAG_COMPOUND) || org.kylebeep.legacyconnector.core.OldNbt.contains(chunk, "sections", Tag.TAG_LIST))) {
            // a chunk of an upgraded world that nobody visited since
            chunk = net.minecraft.util.datafix.DataFixTypes.CHUNK.update(net.minecraft.util.datafix.DataFixers.getDataFixer(), chunk, version, current);
        }
        if (!org.kylebeep.legacyconnector.core.OldNbt.contains(chunk, "sections", Tag.TAG_LIST)) return null;
        CompoundTag level = new CompoundTag();
        if (dataVersion == 0) level.putByte("V", (byte) 1);
        level.putInt("xPos", chunk.getIntOr("xPos", 0));
        level.putInt("zPos", chunk.getIntOr("zPos", 0));
        level.putLong("LastUpdate", chunk.getLongOr("LastUpdate", 0L));
        // populated meant: this chunk and its neighbours have their trees and ores, so nothing is added any more
        level.putBoolean("TerrainPopulated", ChunkStatus.byName(chunk.getStringOr("Status", "")).isOrAfter(ChunkStatus.INITIALIZE_LIGHT));
        level.putBoolean("LightPopulated", chunk.getBooleanOr("isLightOn", false));
        level.putLong("InhabitedTime", chunk.getLongOr("InhabitedTime", 0L));

        CompoundTag[] saved = new CompoundTag[16];
        int topSky = Integer.MIN_VALUE;
        for (Tag t : org.kylebeep.legacyconnector.core.OldNbt.list(chunk, "sections", Tag.TAG_COMPOUND)) {
            CompoundTag s = (CompoundTag) t;
            int y = s.getByteOr("Y", (byte) 0);
            if (org.kylebeep.legacyconnector.core.OldNbt.contains(s, "SkyLight", Tag.TAG_BYTE_ARRAY)) topSky = Math.max(topSky, y);
            if (y >= 0 && y < 16) saved[y] = s;
        }
        int[] heights = new int[256];
        ListTag sections = new ListTag();
        for (int y = 15; y >= 0; y--) {
            CompoundTag section = saved[y] == null ? null : section(saved[y], y, topSky, heights);
            if (section != null) sections.add(0, section);
        }
        level.put("Sections", sections);
        level.putIntArray("HeightMap", heights);
        level.putByteArray("Biomes", biomes(saved, heights));
        level.put("Entities", new ListTag());
        level.put("TileEntities", org.kylebeep.legacyconnector.core.OldNbt.list(chunk, "block_entities", Tag.TAG_COMPOUND).copy());
        CompoundTag root = new CompoundTag();
        root.put("Level", level);
        if (dataVersion != 0) root.putInt("DataVersion", dataVersion);
        for (String key : chunk.keySet()) {
            if (key.equals("Level") && chunk.get(key) instanceof CompoundTag own) {
                for (String k : own.keySet()) if (!level.contains(k)) level.put(k, own.get(k).copy());
            } else if (!TODAYS.contains(key) && !root.contains(key)) {
                root.put(key, chunk.get(key).copy());
            }
        }
        return root;
    }

    /** Null for a section of air, which the old chunk did not have. Sets the heights of the columns whose top block is here. */
    private CompoundTag section(CompoundTag saved, int sectionY, int topSky, int[] heights) {
        CompoundTag states = saved.getCompoundOrEmpty("block_states");
        ListTag palette = org.kylebeep.legacyconnector.core.OldNbt.list(states, "palette", Tag.TAG_COMPOUND);
        if (palette.isEmpty()) return null;
        int n = palette.size();
        int[] number = new int[n];
        boolean[] dark = new boolean[n];
        boolean any = false;
        for (int i = 0; i < n; i++) {
            BlockState state = NbtUtils.readBlockState(BuiltInRegistries.BLOCK, palette.getCompoundOrEmpty(i));
            if (state.isAir()) continue;
            number[i] = numbers.applyAsInt(state);
            dark[i] = state.getLightBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) != 0;
            any = true;
        }
        if (!any) return null;
        int[] places = places(states, n, 4096, 4);
        byte[] blocks = new byte[4096], meta = new byte[2048], add = null, add2 = null;
        for (int i = 4095; i >= 0; i--) {
            int p = places[i];
            if (dark[p] && heights[i & 255] == 0) heights[i & 255] = (sectionY << 4 | i >> 8) + 1;
            int value = number[p], id = value >> 4;
            if (value == 0) continue;
            blocks[i] = (byte) id;
            nibble(meta, i, value);
            if ((id >> 8 & 15) != 0) nibble(add == null ? add = new byte[2048] : add, i, id >> 8);
            if (id >> 12 != 0) nibble(add2 == null ? add2 = new byte[2048] : add2, i, id >> 12);
        }
        CompoundTag out = new CompoundTag();
        out.putByte("Y", (byte) sectionY);
        out.putByteArray("Blocks", blocks);
        if (add != null) out.putByteArray("Add", add);
        if (add2 != null) out.putByteArray("Add2", add2);
        out.putByteArray("Data", meta);
        out.putByteArray("BlockLight", light(saved, "BlockLight", 0));
        // the game leaves the light out where all is dark and above the last section it lit; a dimension without a sky has none at all
        out.putByteArray("SkyLight", light(saved, "SkyLight", topSky != Integer.MIN_VALUE && sectionY > topSky ? 255 : 0));
        return out;
    }

    private static byte[] light(CompoundTag saved, String key, int otherwise) {
        byte[] light = saved.getByteArray(key).orElseGet(() -> new byte[0]);
        if (light.length == 2048) return light.clone();
        light = new byte[2048];
        Arrays.fill(light, (byte) otherwise);
        return light;
    }

    private static void nibble(byte[] nibbles, int i, int value) {
        nibbles[i >> 1] |= (byte) ((value & 15) << ((i & 1) << 2));
    }

    /** The palette places of a container of the save, which packs them with as few bits as the palette's size needs (at least {@code least}). */
    private static int[] places(CompoundTag container, int paletteSize, int size, int least) {
        int[] places = new int[size];
        if (paletteSize < 2) return places;
        new SimpleBitStorage(Math.max(least, Mth.ceillog2(paletteSize)), size, container.getLongArray("data").orElseGet(() -> new long[0])).unpack(places);
        return places;
    }

    /** The biome at the top of each column, as the present game has them in cubes of four blocks. */
    private byte[] biomes(CompoundTag[] saved, int[] heights) {
        byte[] out = new byte[256];
        Arrays.fill(out, (byte) -1);
        int[][] known = new int[16][];
        for (int i = 0; i < 256; i++) {
            int y = Math.min(heights[i], 255), s = y >> 4;
            if (saved[s] == null) continue;
            if (known[s] == null) known[s] = biomes(saved[s].getCompoundOrEmpty("biomes"));
            out[i] = (byte) known[s][(y & 15) >> 2 << 4 | i >> 6 << 2 | (i & 15) >> 2];
        }
        return out;
    }

    private int[] biomes(CompoundTag container) {
        ListTag palette = org.kylebeep.legacyconnector.core.OldNbt.list(container, "palette", Tag.TAG_STRING);
        int[] out = new int[64];
        Arrays.fill(out, -1);
        if (palette.isEmpty()) return out;
        int[] number = new int[palette.size()];
        for (int i = 0; i < number.length; i++) {
            Identifier id = Identifier.tryParse(org.kylebeep.legacyconnector.core.OldNbt.string(palette, i));
            number[i] = id == null ? -1 : biomes.applyAsInt(id);
        }
        int[] places = places(container, number.length, 64, 1);
        for (int i = 0; i < 64; i++) out[i] = number[places[i]];
        return out;
    }
}
