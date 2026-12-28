package org.kylebeep.legacyconnector.v1_16_5.world;

import net.minecraft.core.IdMap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * 1.16's {@code ChunkBiomeContainer} (forward stage A1, mc-classes.tsv): a chunk's biomes as 4x64x4 quarter cells, index {@code y << 4 | z << 2 | x},
 * y 0 at block 0 (1.16's height range). 1.18 moved biomes into the chunk sections' paletted containers. {@code chunk.getBiomes()} (mc-calls.tsv)
 * answers one container per chunk ({@link #of}), as 1.16's chunk kept its own, holding the chunk's biomes in the 1.16 layout. A mod writes the array
 * itself ({@code container.biomes[i] = biome}: a mob that changes the biome around it, a magic item); an array store cannot be hooked, so changed
 * cells are written into the chunk's sections ({@link #flush}) the next time the chunk's container is asked for, and for a live chunk at the end of
 * its level's tick, on that level's thread (server and client alike, as 1.16's write changed the chunk on the side that made it). A container given
 * to a proto chunk ({@code setBiomes}, {@link Chunks1165#setBiomes}) replaces its biomes as before.
 */
public class ChunkBiomeContainer1165 {
    public static final int WIDTH_BITS = 2;
    public static final int HORIZONTAL_MASK = 3;
    public static final int VERTICAL_MASK = 63;
    public static final int BIOMES_SIZE = 1024;

    /** 1.16's {@code biomes} field, read and written by mods. */
    public final Biome[] biomes;
    private final IdMap<Biome> registry;
    /** The chunk whose sections the array writes go to (none for a container a mod built itself). */
    private final java.lang.ref.WeakReference<ChunkAccess> chunk;
    /** The cells as last written to or read from the chunk; a cell of {@link #biomes} that differs was written by a mod. */
    private final Biome[] synced;

    /** 1.16's {@code new ChunkBiomeContainer(registry, biomes)}. */
    public ChunkBiomeContainer1165(IdMap<Biome> registry, Biome[] biomes) {
        this.registry = registry;
        this.biomes = biomes;
        this.chunk = null;
        this.synced = null;
    }

    /** 1.16's {@code new ChunkBiomeContainer(registry, ids)}: biomes from their numeric ids (a chunk packet's or a save's). */
    public ChunkBiomeContainer1165(IdMap<Biome> registry, int[] ids) {
        this.registry = registry;
        this.biomes = new Biome[ids.length];
        this.chunk = null;
        this.synced = null;
        for (int i = 0; i < ids.length; i++) biomes[i] = registry.byId(ids[i]);
    }

    /**
     * 1.16's {@code new ChunkBiomeContainer(registry, pos, source)}: the chunk's biomes as the biome source places them (the sampler of the server level
     * generating with that source; none when no level does).
     */
    public ChunkBiomeContainer1165(IdMap<Biome> registry, ChunkPos pos, BiomeSource source) {
        this(registry, pos, source, null);
    }

    /** 1.16's {@code new ChunkBiomeContainer(registry, pos, source, ids)}: the biomes of the ids, the source's where an id is unknown or there are none. */
    public ChunkBiomeContainer1165(IdMap<Biome> registry, ChunkPos pos, BiomeSource source, int[] ids) {
        this.registry = registry;
        this.biomes = new Biome[BIOMES_SIZE];
        this.chunk = null;
        this.synced = null;
        int x0 = pos.getMinBlockX() >> 2;
        int z0 = pos.getMinBlockZ() >> 2;
        Climate.Sampler sampler = null;
        for (int i = 0; i < BIOMES_SIZE; i++) {
            Biome biome = ids != null && i < ids.length && registry != null ? registry.byId(ids[i]) : null;
            if (biome == null && source != null) {
                if (sampler == null) sampler = samplerFor(source);
                int dx = i & HORIZONTAL_MASK;
                int dy = i >> (WIDTH_BITS + WIDTH_BITS) & VERTICAL_MASK;
                int dz = i >> WIDTH_BITS & HORIZONTAL_MASK;
                biome = source.getNoiseBiome(x0 + dx, dy, z0 + dz, sampler).value();
            }
            biomes[i] = biome;
        }
    }

    /** The climate sampler of the server level whose generator uses {@code source}, else none (sources that ignore the climate need none). */
    static Climate.Sampler samplerFor(BiomeSource source) {
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            for (net.minecraft.server.level.ServerLevel level : server.getAllLevels()) {
                var cache = level.getChunkSource();
                if (cache.getGenerator().getBiomeSource() == source) return cache.randomState().sampler();
            }
        }
        return Climate.empty();
    }

    /** The chunk's biomes in 1.16's layout, written back to the chunk by {@link #flush}. */
    public ChunkBiomeContainer1165(ChunkAccess chunk) {
        this.registry = null;
        this.biomes = new Biome[BIOMES_SIZE];
        this.synced = new Biome[BIOMES_SIZE];
        this.chunk = new java.lang.ref.WeakReference<>(chunk);
        for (int i = 0; i < BIOMES_SIZE; i++) {
            int x = i & HORIZONTAL_MASK;
            int z = (i >> WIDTH_BITS) & HORIZONTAL_MASK;
            int y = i >> (WIDTH_BITS + WIDTH_BITS);
            Biome biome;
            try {
                biome = chunk.getNoiseBiome(x, y, z).value();
            } catch (RuntimeException e) {
                biome = null;
            }
            biomes[i] = biome;
            synced[i] = biome;
        }
    }

    /** 1.16's {@code getNoiseBiome(x, y, z)} in quarter cells. */
    public Biome getNoiseBiome(int x, int y, int z) {
        int i = x & HORIZONTAL_MASK;
        int j = Math.max(0, Math.min(VERTICAL_MASK, y));
        int k = z & HORIZONTAL_MASK;
        return biomes[j << (WIDTH_BITS + WIDTH_BITS) | k << WIDTH_BITS | i];
    }

    /** 1.16's {@code writeBiomes()}: the biomes' numeric ids (-1 for an unknown one). */
    public int[] writeBiomes() {
        int[] ids = new int[biomes.length];
        IdMap<Biome> map = registry;
        for (int i = 0; i < biomes.length; i++) ids[i] = map != null && biomes[i] != null ? map.getId(biomes[i]) : -1;
        return ids;
    }

    /** Containers by chunk: 1.16's chunk kept one container, so a mod writing a chunk's biomes twice writes the same array. */
    private static final java.util.Map<ChunkAccess, ChunkBiomeContainer1165> BY_CHUNK = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    /** Containers handed out since their level's last tick end, held until that tick end so a write is flushed even if the mod drops the container. */
    /** A mod's own container subclass set on a proto chunk ({@link Chunks1165#setBiomes}), held as long as that chunk is. */
    private static final java.util.Map<ChunkAccess, ChunkBiomeContainer1165> SET_BY_MOD = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** {@code chunk.setBiomes(container)}: a mod's subclass is what {@link #of} answers for the chunk from then on; the layer's own view is not kept. */
    static void setOn(ChunkAccess chunk, ChunkBiomeContainer1165 container) {
        if (container.getClass() == ChunkBiomeContainer1165.class) SET_BY_MOD.remove(chunk);
        else SET_BY_MOD.put(chunk, container);
    }

    private static final java.util.Set<ChunkBiomeContainer1165> RECENT = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static volatile boolean listening;

    /**
     * 1.16 {@code chunk.getBiomes()}: the chunk's container, its pending array writes written to the chunk first and the cells nobody wrote read
     * again from the chunk (the chunk's biomes may have changed by other means, a {@code /fillbiome} or generation).
     */
    public static ChunkBiomeContainer1165 of(ChunkAccess chunk) {
        // 1.16's chunk.getBiomes() answered the container set on it: a mod's own subclass (its biome data with it) comes back as it was set
        ChunkBiomeContainer1165 set = SET_BY_MOD.get(chunk);
        if (set != null) return set;
        ChunkBiomeContainer1165 container;
        synchronized (BY_CHUNK) {
            container = BY_CHUNK.get(chunk);
            if (container == null) {
                container = new ChunkBiomeContainer1165(chunk);
                // the map holds the container weakly through the chunk only: the container keeps the chunk weakly
                BY_CHUNK.put(chunk, container);
            }
        }
        container.flush();
        container.refresh(chunk);
        if (chunk instanceof net.minecraft.world.level.chunk.LevelChunk) {
            RECENT.add(container);
            listen();
        }
        return container;
    }

    private static void listen() {
        if (listening) return;
        synchronized (RECENT) {
            if (listening) return;
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.LevelTickEvent.Post e) -> flushLevel(e.getLevel()));
            listening = true;
        }
    }

    /** At the end of a level's tick, on its thread: the array writes to that level's live chunks reach their sections. */
    static void flushLevel(net.minecraft.world.level.Level level) {
        java.util.List<ChunkBiomeContainer1165> live;
        synchronized (BY_CHUNK) {
            live = new java.util.ArrayList<>(BY_CHUNK.values());
        }
        for (ChunkBiomeContainer1165 c : live) {
            if (c.chunk.get() instanceof net.minecraft.world.level.chunk.LevelChunk lc && lc.getLevel() == level) {
                c.flush();
                RECENT.remove(c);
            }
        }
        RECENT.removeIf(c -> !(c.chunk.get() instanceof net.minecraft.world.level.chunk.LevelChunk));
    }

    /**
     * Writes the cells a mod changed in {@link #biomes} into the chunk's sections (quarter cell y {@code j} is blocks {@code 4j} to {@code 4j + 3},
     * as in 1.16; cells outside the chunk's height are kept in the array only) and marks the chunk unsaved, as a changed 1.16 chunk was saved. A
     * container a mod built itself has no chunk and writes nothing. Never throws.
     */
    public synchronized void flush() {
        ChunkAccess target = chunk == null ? null : chunk.get();
        if (target == null) return;
        net.minecraft.core.Registry<Biome> registry = null;
        boolean changed = false;
        for (int i = 0; i < BIOMES_SIZE; i++) {
            Biome biome = biomes[i];
            if (biome == synced[i]) continue;
            synced[i] = biome;
            if (biome == null) continue;
            int x = i & HORIZONTAL_MASK;
            int z = (i >> WIDTH_BITS) & HORIZONTAL_MASK;
            int quartY = i >> (WIDTH_BITS + WIDTH_BITS);
            int blockY = net.minecraft.core.QuartPos.toBlock(quartY);
            if (blockY < target.getMinY() || blockY >= (target.getMaxY() + 1)) continue;
            try {
                if (registry == null) registry = registry(target);
                net.minecraft.world.level.chunk.LevelChunkSection section = target.getSection(target.getSectionIndex(blockY));
                if (section.getBiomes() instanceof net.minecraft.world.level.chunk.PalettedContainer<net.minecraft.core.Holder<Biome>> palette) {
                    palette.getAndSetUnchecked(x, quartY & 3, z, Chunks1165.holder(registry, biome));
                    changed = true;
                }
            } catch (RuntimeException e) {
                if (WARNED.compareAndSet(false, true)) {
                    org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.16.5").warn("A 1.16 biome array write could not reach chunk {}", target.getPos(), e);
                }
            }
        }
        if (changed) target.setUnsaved(true);
    }

    private static final java.util.concurrent.atomic.AtomicBoolean WARNED = new java.util.concurrent.atomic.AtomicBoolean();

    /** Reads again from the chunk every cell no mod has written since the last flush. */
    private synchronized void refresh(ChunkAccess target) {
        for (int i = 0; i < BIOMES_SIZE; i++) {
            if (biomes[i] != synced[i]) continue;
            Biome biome;
            try {
                biome = target.getNoiseBiome(i & HORIZONTAL_MASK, i >> (WIDTH_BITS + WIDTH_BITS), (i >> WIDTH_BITS) & HORIZONTAL_MASK).value();
            } catch (RuntimeException e) {
                continue;
            }
            biomes[i] = biome;
            synced[i] = biome;
        }
    }

    private static net.minecraft.core.Registry<Biome> registry(ChunkAccess chunk) {
        if (chunk instanceof net.minecraft.world.level.chunk.LevelChunk lc) {
            return lc.getLevel().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME);
        }
        return Chunks1165.biomes();
    }
}
