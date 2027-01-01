package org.kylebeep.legacyconnector.core.worldgen;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.common.NeoForge;
import org.kylebeep.legacyconnector.core.LegacyTickTurns;
import org.kylebeep.legacyconnector.core.ReadyChunks;
import org.kylebeep.legacyconnector.core.SavedDataFiles;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The part of a vein that lies in a chunk the game has not read yet.
 *
 * <p>An old mod that adds ore to land from before it was installed does so in its tick callback, and its veins reach into the chunks beside. The old games
 * loaded such a chunk for the first look at it. Here nothing is loaded for a tick, and a block nobody has read is air, in which no ore goes: that part of the
 * vein was lost. A vein asks of each block by itself whether it may be replaced, so the question waits with its ore ({@link Ore}) and is asked of the block
 * that stands there once the chunk is in the world. What was dug stays dug, and what was built stays. Waiting ore is saved with its level.
 */
public final class LateVeins extends SavedData {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/WorldGen");
    private static final String NAME = "legacyconnector_late_veins";
    /** So many blocks wait in a level at most; each takes about ten bytes. */
    static final int MOST = 1_000_000;

    /** One generator's ore and what it may replace. */
    public interface Ore {
        /** Asks what the generator asks of the block there, and sets the ore as the generator does. The chunk is in the world. */
        void place(ServerLevel level, BlockPos pos);

        /** What {@link #reader} makes the same ore of, or null when that cannot be written down. */
        CompoundTag save();
    }

    private static final Map<String, Function<CompoundTag, Ore>> READERS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<ServerLevel, LateVeins> OPEN = new WeakHashMap<>();
    private static boolean registered;

    /** By chunk, then by ore: the places, in the order they were asked for. */
    private final Map<Long, Map<Ore, LongArrayList>> waiting = new LinkedHashMap<>();
    private final Set<Long> arrived = new HashSet<>();
    private int blocks;
    private long lost;

    /** {@code game}: what {@link Ore#save} writes as "game". */
    public static void reader(String game, Function<CompoundTag, Ore> reader) {
        READERS.put(game, reader);
    }

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.LevelEvent.Load e) -> {
            if (e.getLevel() instanceof ServerLevel level) OPEN.put(level, SavedDataFiles.open(level.getDataStorage(), factory(), NAME));
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.LevelEvent.Unload e) -> {
            if (e.getLevel() instanceof ServerLevel level) OPEN.remove(level);
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.ChunkEvent.Load e) -> {
            if (e.getLevel() instanceof ServerLevel level) arrived(level, e.getChunk().getPos());
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.LevelTickEvent.Post e) -> {
            if (e.getLevel() instanceof ServerLevel level) place(level);
        });
    }

    static SavedData.Factory<LateVeins> factory() {
        return new SavedData.Factory<>(LateVeins::new, LateVeins::load, null);
    }

    /** For tests: what waits in a level. */
    static void open(ServerLevel level, LateVeins veins) {
        OPEN.put(level, veins);
    }

    /** Whether the blocks of this chunk cannot be looked at now, in the tick callback of an old mod. */
    public static boolean waits(ServerLevel level, int cx, int cz) {
        return LegacyTickTurns.running() && level.getServer().isSameThread() && OPEN.containsKey(level)
                && !ReadyChunks.ready(level, cx, cz) && ReadyChunks.atHand(level, cx, cz) == null;
    }

    /** A block of a vein in a chunk that {@link #waits}; {@code ore} is the same object for all of the vein. */
    public static void add(ServerLevel level, BlockPos pos, Ore ore) {
        LateVeins veins = OPEN.get(level);
        if (veins == null || level.isOutsideBuildHeight(pos)) return;
        if (veins.blocks >= MOST) {
            if (Long.bitCount(++veins.lost) == 1) LOG.warn("{} block(s) of late veins were dropped: {} wait already for chunks that are not loaded", veins.lost, MOST);
            return;
        }
        var places = veins.waiting.computeIfAbsent(ChunkPos.asLong(pos), k -> new LinkedHashMap<>()).computeIfAbsent(ore, k -> new LongArrayList());
        long at = pos.asLong();
        if (places.contains(at)) return; // a vein comes by the same place several times
        places.add(at);
        veins.blocks++;
        veins.setDirty();
    }

    static void arrived(ServerLevel level, ChunkPos chunk) {
        LateVeins veins = OPEN.get(level);
        if (veins != null && veins.waiting.containsKey(chunk.toLong())) veins.arrived.add(chunk.toLong());
    }

    /** Sets what waited for chunks that are in the world now. */
    static void place(ServerLevel level) {
        LateVeins veins = OPEN.get(level);
        if (veins == null || veins.arrived.isEmpty()) return;
        for (long key : List.copyOf(veins.arrived)) {
            if (!ReadyChunks.ready(level, ChunkPos.getX(key), ChunkPos.getZ(key))) continue; // on its way, or gone again: then it arrives once more
            veins.arrived.remove(key);
            var ores = veins.waiting.remove(key); // first: what a block does when it is set must not find it again
            if (ores == null) continue;
            veins.setDirty();
            ores.forEach((ore, places) -> {
                veins.blocks -= places.size();
                int failed = 0;
                for (long at : places) {
                    try {
                        ore.place(level, BlockPos.of(at));
                    } catch (RuntimeException | LinkageError e) {
                        if (failed++ == 0) LOG.warn("An ore of a late vein at {} could not be set", BlockPos.of(at), e);
                    }
                }
                if (failed > 1) LOG.warn("{} of {} blocks of that vein could not be set", failed, places.size());
            });
        }
    }

    /** How many blocks wait. */
    int blocks() {
        return blocks;
    }

    static LateVeins load(CompoundTag tag, HolderLookup.Provider registries) {
        LateVeins veins = new LateVeins();
        List<Ore> ores = new ArrayList<>();
        for (Tag t : tag.getList("ores", Tag.TAG_COMPOUND)) ores.add(new Saved((CompoundTag) t));
        for (Tag t : tag.getList("chunks", Tag.TAG_COMPOUND)) {
            CompoundTag part = (CompoundTag) t;
            int ore = part.getInt("ore");
            if (ore < 0 || ore >= ores.size()) continue;
            var places = new LongArrayList(part.getLongArray("places"));
            var byOre = veins.waiting.computeIfAbsent(part.getLong("chunk"), k -> new LinkedHashMap<>());
            Ore one = ores.get(ore);
            if (byOre.containsKey(one)) one = new Saved(one.save()); // another vein of an equal ore keeps its own turn
            byOre.put(one, places);
            veins.blocks += places.size();
        }
        return veins;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        Map<Ore, Integer> numbers = new IdentityHashMap<>();
        Map<CompoundTag, Integer> equal = new HashMap<>(); // a mod may make a generator for every vein; what such an ore replaces can be a long list
        ListTag ores = new ListTag(), chunks = new ListTag();
        waiting.forEach((chunk, byOre) -> byOre.forEach((ore, places) -> {
            Integer number = numbers.get(ore);
            if (number == null) {
                CompoundTag written = ore.save();
                number = written == null ? -1 : equal.computeIfAbsent(written, w -> {
                    ores.add(w);
                    return ores.size() - 1;
                });
                numbers.put(ore, number);
            }
            if (number < 0) return;
            CompoundTag part = new CompoundTag();
            part.putLong("chunk", chunk);
            part.putInt("ore", number);
            part.putLongArray("places", places.toLongArray());
            chunks.add(part);
        }));
        tag.put("ores", ores);
        tag.put("chunks", chunks);
        return tag;
    }

    /** An ore from the disk, kept as written: its mod may be gone for now. */
    private static class Saved implements Ore {
        private final CompoundTag tag;
        private Ore ore;

        Saved(CompoundTag tag) {
            this.tag = tag;
        }

        @Override
        public void place(ServerLevel level, BlockPos pos) {
            if (ore == null) {
                var reader = READERS.get(tag.getString("game"));
                ore = reader == null ? null : reader.apply(tag);
                if (ore == null) ore = new Saved(tag) { // its mod is gone
                    @Override public void place(ServerLevel l, BlockPos p) {}
                };
            }
            ore.place(level, pos);
        }

        @Override
        public CompoundTag save() {
            return tag;
        }
    }
}
