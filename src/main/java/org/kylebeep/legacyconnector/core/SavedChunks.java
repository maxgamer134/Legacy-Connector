package org.kylebeep.legacyconnector.core;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.visitors.CollectFields;
import net.minecraft.nbt.visitors.FieldSelector;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;

/**
 * Whether a chunk of a running level was made before, for old mods that ask {@code isChunkGeneratedAt} (1.12.2) or Forge's
 * {@code AnvilChunkLoader.chunkExists} (1.7.10). The original looked in the table at the
 * start of the region file and in the chunks still waiting to be written, so it was cheap, and mods ask for every block column within 200 blocks
 * (a teleporter that looks for its portal). The game's own read unpacks the whole chunk on another thread: started at every question it filled the
 * memory, and its answer came too late.
 *
 * <p>1.21.1 also saves chunks it has only begun, around the ones it finished. Those count as not made: a mod that is told otherwise asks for the
 * chunk, and that would make it. So the state of a chunk is read as well, once for each time the game has saved it.
 */
public final class SavedChunks {
    private static final Map<ServerLevel, SavedChunks> LEVELS = new WeakHashMap<>();
    private static final int CHUNKS = 1024;

    private static final class Region {
        final int[] table = new int[2 * CHUNKS]; // where each chunk lies, then when it was saved
        final int[] known = new int[2 * CHUNKS]; // the same two numbers when its state was read
        final boolean[] full = new boolean[CHUNKS];
        long read;
    }

    private final File folder;
    private final Map<Long, Region> regions = new HashMap<>();
    /** Chunks that were finished since the level was loaded: the game may not have written them yet, also while they are being unloaded. */
    private final LongOpenHashSet seen = new LongOpenHashSet();

    SavedChunks(File folder) {
        this.folder = folder;
    }

    private static SavedChunks of(ServerLevel level) {
        synchronized (LEVELS) {
            return LEVELS.computeIfAbsent(level, l -> new SavedChunks(
                    DimensionType.getStorageFolder(l.dimension(), l.getServer().getWorldPath(LevelResource.ROOT)).resolve("region").toFile()));
        }
    }

    /** From here on, every chunk that is finished, new or read from its save, is remembered. */
    public static void init() {
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Load e) -> {
            if (e.getLevel() instanceof ServerLevel level) of(level).finished(e.getChunk().getPos().x, e.getChunk().getPos().z);
        });
    }

    /** Whether the chunk was finished before: in this session, or in the save. */
    public static boolean has(ServerLevel level, int x, int z) {
        return of(level).has(x, z, level.getServer().getTickCount());
    }

    synchronized void finished(int x, int z) {
        seen.add(ChunkPos.pack(x, z));
    }

    /** @param now the table is read again when this differs from the last time */
    synchronized boolean has(int x, int z, long now) {
        if (seen.contains(ChunkPos.pack(x, z))) return true;
        Region region = regions.get(ChunkPos.pack(x >> 5, z >> 5));
        if (region == null) {
            if (regions.size() >= 256) regions.clear(); // as many as the original kept open
            regions.put(ChunkPos.pack(x >> 5, z >> 5), region = new Region());
            region.read = now - 1;
        }
        File file = new File(folder, "r." + (x >> 5) + "." + (z >> 5) + ".mca");
        if (region.read != now) {
            region.read = now;
            readTable(file, region.table);
        }
        int i = (x & 31) + (z & 31) * 32;
        int place = region.table[i], time = region.table[CHUNKS + i];
        if (place == 0) return false;
        if (region.known[i] != place || region.known[CHUNKS + i] != time) {
            Boolean finished = finished(file, x, z);
            if (finished == null) return true; // the table has it; the next question reads again
            region.full[i] = finished;
            region.known[i] = place;
            region.known[CHUNKS + i] = time;
        }
        return region.full[i];
    }

    private static void readTable(File file, int[] table) {
        byte[] bytes = new byte[4 * table.length];
        if (file.isFile()) {
            try (var in = new RandomAccessFile(file, "r")) {
                if (in.length() >= bytes.length) in.readFully(bytes);
            } catch (IOException e) {
                bytes = new byte[bytes.length];
            }
        }
        java.nio.ByteBuffer.wrap(bytes).asIntBuffer().get(table);
    }

    /**
     * A chunk that says nothing of its state (older than 1.18) counts as made. So does one that was finished in a world from before 1.18 and waits for
     * its part below 0: the game's ChunkHeightAndBiomeFix calls it empty and notes the target "heightmaps", now "spawn" (RemapChunkStatusFix). Null when it could not be read: the game writes the chunk, then the
     * table, then gives the old place away, so another chunk may stand there when the save came between the two reads here.
     */
    private static Boolean finished(File file, int x, int z) {
        try (DataInputStream in = LiveRegions.read(file, x & 31, z & 31)) {
            if (in == null) return null;
            var fields = new CollectFields(new FieldSelector(StringTag.TYPE, "Status"), new FieldSelector(IntTag.TYPE, "xPos"), new FieldSelector(IntTag.TYPE, "zPos"),
                    new FieldSelector("below_zero_retrogen", StringTag.TYPE, "target_status"));
            NbtIo.parse(in, fields, NbtAccounter.unlimitedHeap());
            if (!(fields.getResult() instanceof CompoundTag tag)) return null;
            if (tag.contains("xPos") && tag.contains("zPos") && (tag.getIntOr("xPos", 0) != x || tag.getIntOr("zPos", 0) != z)) return null;
            String state = tag.getStringOr("Status", "");
            if (state.isEmpty() || state.equals("minecraft:full") || state.equals("full")) return true;
            String target = tag.getCompoundOrEmpty("below_zero_retrogen").getStringOr("target_status", "");
            return target.equals("minecraft:spawn") || target.equals("spawn") || target.equals("minecraft:heightmaps") || target.equals("heightmaps");
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }
}
