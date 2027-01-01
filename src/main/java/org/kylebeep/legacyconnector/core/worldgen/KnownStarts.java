package org.kylebeep.legacyconnector.core.worldgen;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Where the game has laid out the buildings that 1.7.10 had too, per dimension and saved. 1.7.10 kept every start it laid out (the files Temple.dat,
 * Village.dat...), and a structure finder answered from them: the nearest one known, at any distance. The modern game keeps a start in its chunk only,
 * and its own search makes land to find one.
 *
 * <p>Filled where the game says that a chunk's starts are there, which it does for those it lays out and for those it reads from disk. In a world from
 * before this list the buildings of old land therefore come in as their chunks are read; until then they are not known. A question loads nothing,
 * makes nothing and waits for nothing, so any thread may ask, also while land is made.</p>
 */
public final class KnownStarts extends SavedData {
    private static final String NAME = "legacyconnector_known_starts";
    /** The buildings 1.7.10 knew, by the path of their modern names. */
    private static final Set<String> KEPT = Set.of("stronghold", "village_plains", "village_desert", "village_savanna", "village_snowy", "village_taiga",
            "mineshaft", "mineshaft_mesa", "desert_pyramid", "jungle_pyramid", "swamp_hut", "fortress");
    private static final Map<ServerLevel, KnownStarts> OPEN = Collections.synchronizedMap(new WeakHashMap<>());
    private static boolean registered;

    /** By structure, then by chunk: the middle of its first piece ({@code BlockPos.asLong}). */
    private final Map<String, Map<Long, Long>> places = new ConcurrentHashMap<>();

    /** Opens the list with its level, when a mod is installed that can ask. */
    public static synchronized void register() {
        if (registered) return;
        registered = true;
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.LevelEvent.Load e) -> {
            if (e.getLevel() instanceof ServerLevel level && org.kylebeep.legacyconnector.core.LegacyMods.hasFamily("1.7.10")) open(level);
        });
    }

    /** On the server thread, as all saved data is opened. */
    private static void open(ServerLevel level) {
        OPEN.put(level, org.kylebeep.legacyconnector.core.SavedDataFiles.open(level.getDataStorage(), factory(), NAME));
    }

    static SavedData.Factory<KnownStarts> factory() {
        return new SavedData.Factory<>(KnownStarts::new, KnownStarts::load, null);
    }

    /** For tests: the list of a level. */
    public static void open(ServerLevel level, KnownStarts starts) {
        OPEN.put(level, starts);
    }

    /** The starts of this chunk are there, laid out or read. Called by the threads that make land. */
    public static void available(ServerLevel level, ChunkAccess chunk) {
        KnownStarts known = OPEN.get(level);
        if (known == null) return;
        Map<Structure, StructureStart> starts = chunk.getAllStarts();
        Map<String, BlockPos> here = Map.of();
        if (!starts.isEmpty()) {
            var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
            here = new HashMap<>();
            for (var e : starts.entrySet()) {
                StructureStart start = e.getValue();
                if (start == null || !start.isValid() || start.getPieces().isEmpty()) continue;
                var id = registry.getKey(e.getKey());
                if (id == null || !"minecraft".equals(id.getNamespace()) || !KEPT.contains(id.getPath())) continue;
                here.put(id.getPath(), start.getPieces().get(0).getLocatorPosition());
            }
        }
        known.chunk(chunk.getPos().toLong(), here);
    }

    /** What stands in a chunk now. A building that a mod took out again is no longer known; one that is known keeps the place it was first given. */
    void chunk(long chunk, Map<String, BlockPos> here) {
        boolean changed = false;
        for (var e : places.entrySet()) if (!here.containsKey(e.getKey()) && e.getValue().remove(chunk) != null) changed = true;
        for (var e : here.entrySet()) {
            if (places.computeIfAbsent(e.getKey(), k -> new ConcurrentHashMap<>()).putIfAbsent(chunk, e.getValue().asLong()) == null) changed = true;
        }
        if (changed) setDirty();
    }

    /** The nearest known building of these kinds, null when none is known. */
    public static BlockPos nearest(ServerLevel level, Collection<String> kinds, int x, int y, int z) {
        KnownStarts known = OPEN.get(level);
        return known == null ? null : known.nearest(kinds, x, y, z);
    }

    BlockPos nearest(Collection<String> kinds, int x, int y, int z) {
        double best = Double.MAX_VALUE;
        long found = 0;
        for (String kind : kinds) {
            Map<Long, Long> of = places.get(kind);
            if (of == null) continue;
            for (long at : of.values()) {
                double dx = BlockPos.getX(at) - x, dy = BlockPos.getY(at) - y, dz = BlockPos.getZ(at) - z;
                double d = dx * dx + dy * dy + dz * dz;
                // of two at one distance always the same one, whatever order they came in
                if (d < best || d == best && at < found) {
                    best = d;
                    found = at;
                }
            }
        }
        return best == Double.MAX_VALUE ? null : BlockPos.of(found);
    }

    static KnownStarts load(CompoundTag tag, HolderLookup.Provider registries) {
        KnownStarts out = new KnownStarts();
        CompoundTag all = tag.getCompound("starts");
        for (String kind : all.getAllKeys()) {
            long[] flat = all.getLongArray(kind);
            Map<Long, Long> of = new ConcurrentHashMap<>();
            for (int i = 0; i + 1 < flat.length; i += 2) of.put(flat[i], flat[i + 1]);
            out.places.put(kind, of);
        }
        return out;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag all = new CompoundTag();
        for (var e : places.entrySet()) {
            var flat = new it.unimi.dsi.fastutil.longs.LongArrayList();
            e.getValue().forEach((chunk, at) -> {
                flat.add(chunk.longValue());
                flat.add(at.longValue());
            });
            if (!flat.isEmpty()) all.putLongArray(e.getKey(), flat.toLongArray());
        }
        tag.put("starts", all);
        return tag;
    }
}
