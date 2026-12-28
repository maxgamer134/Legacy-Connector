package org.kylebeep.legacyconnector.v1_7_10.dimension;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyBiomes;
import org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyEntitySpawns;

/** Biomes of a mod dimension: its provider's legacy chunk manager, mapped to the modern biomes of the legacy ones. */
public class LegacyBiomeSource extends BiomeSource implements org.kylebeep.legacyconnector.core.worldgen.LateBiomes.Source,
        org.kylebeep.legacyconnector.core.worldgen.LevelBoundGenerator {
    public static final MapCodec<LegacyBiomeSource> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.INT.fieldOf("dimension").forGetter(s -> s.dimension),
            Biome.LIST_CODEC.fieldOf("biomes").forGetter(s -> s.biomes)).apply(i, LegacyBiomeSource::new));

    private final int dimension;
    private final HolderSet<Biome> biomes;
    private volatile Map<Integer, Holder<Biome>> byLegacyId;
    private volatile Map<Identifier, Holder<Biome>> byKey = Map.of();
    private volatile WorldChunkManager manager;
    private volatile boolean failureLogged;
    /**
     * The level whose world provider answers the biomes (see {@link #bind}); null: the dimension's level found by id. Weakly held: the registries of a
     * stopped server, which keep this source, are held by NeoForge until the next one has loaded its data.
     */
    private volatile java.lang.ref.WeakReference<net.minecraft.server.level.ServerLevel> own;

    public LegacyBiomeSource(int dimension, HolderSet<Biome> biomes) {
        this.dimension = dimension;
        this.biomes = biomes;
    }

    /** Modern ids of every biome a legacy biome can generate as (vanilla ones and the mods'). */
    public static List<String> allBiomeIds() {
        List<String> out = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (BiomeGenBase b : LegacyBiomes.allModBiomes()) {
            if (org.kylebeep.legacyconnector.core.worldgen.LateBiomes.isLate(b.mcc$modernId())) continue; // a saved list may name only what data packs have
            String id = b.mcc$modernId().toString();
            if (seen.add(id)) out.add(id);
        }
        for (BiomeGenBase b : BiomeGenBase.getBiomeGenArray()) {
            if (b == null || b.mcc$isModBiome()) continue;
            Identifier id = LegacyEntitySpawns.modernBiome(b);
            if (id != null && seen.add(id.toString())) out.add(id.toString());
        }
        return out;
    }

    /**
     * Binds the biomes to the world provider of the level that loads with this source's generator (LegacyChunkGenerator.bind): two levels of
     * one id each ask their own provider's chunk manager. Tiles and the manager found by id before are dropped.
     */
    synchronized void bind(net.minecraft.server.level.ServerLevel level) {
        if (own() != null) return;
        own = new java.lang.ref.WeakReference<>(level);
        manager = null;
        for (int i = 0; i < tiles.length(); i++) tiles.set(i, null);
    }

    private net.minecraft.server.level.ServerLevel own() {
        var ref = own;
        return ref == null ? null : ref.get();
    }

    @Override
    public synchronized void releaseLevel(net.minecraft.server.level.ServerLevel level) {
        var bound = own();
        if (bound != null && bound != level) return;
        own = null;
        manager = null;
    }

    /** The world provider of this source's level: the bound level's, else the dimension's level found by id. */
    private legacyconnector.v1_7_10.net.minecraft.world.WorldProvider worldProvider() {
        var level = own();
        return level != null ? LegacyDimensions.provider(level, dimension) : LegacyDimensions.provider(dimension);
    }

    @Override
    protected MapCodec<? extends BiomeSource> codec() {
        return CODEC;
    }

    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() {
        return biomes.stream();
    }

    /** What the mod registered when its provider was created (LateBiomes). */
    private volatile Map<Identifier, Holder<Biome>> late = Map.of();

    @Override
    public java.util.Set<Holder<Biome>> possibleBiomes() {
        var known = super.possibleBiomes();
        var more = late;
        if (more.isEmpty()) return known;
        var all = new java.util.LinkedHashSet<>(known);
        all.addAll(more.values());
        return all;
    }

    @Override
    public Map<Identifier, java.util.function.Supplier<com.google.gson.JsonObject>> askProvider(net.minecraft.server.level.ServerLevel level) {
        LegacyDimensions.provider(level, dimension);
        return LegacyBiomes.registered();
    }

    @Override
    public void joined(Map<Identifier, Holder<Biome>> joined) {
        late = joined;
        byLegacyId = null;
        byInstance.clear();
        for (int i = 0; i < tiles.length(); i++) tiles.set(i, null);
    }

    private Map<Integer, Holder<Biome>> byLegacyId() {
        Map<Integer, Holder<Biome>> map = byLegacyId;
        if (map == null) {
            Map<Identifier, Holder<Biome>> keys = new HashMap<>();
            for (Holder<Biome> h : biomes) h.unwrapKey().ifPresent(k -> keys.put(k.identifier(), h));
            keys.putAll(late);
            byKey = keys;
            map = new HashMap<>();
            for (BiomeGenBase b : BiomeGenBase.getBiomeGenArray()) {
                if (b == null) continue;
                Identifier id = LegacyEntitySpawns.modernBiome(b);
                Holder<Biome> h = id == null ? null : keys.get(id);
                if (h != null) map.put(b.biomeID, h);
            }
            byLegacyId = map;
        }
        return map;
    }

    /** Tiles of 8x8 quarts (32x32 blocks): the biomes of a tile are looked up together, under one hold of the generation lock. */
    private static final int TILE_SHIFT = 3;
    private static final int TILE = 1 << TILE_SHIFT;
    /** Direct-mapped tile slots (4096 tiles: a 2048-block square, about 1 MB of references). */
    private static final int SLOTS = 4096;

    private record Tile(long key, Holder<Biome>[] biomes, BiomeGenBase[] legacy) {}

    /**
     * Biomes already looked up, read without a lock. The legacy layers must run under {@link LegacyGeneration#monitor} (they keep static
     * state), and every chunk asks for 1024 quarts, the game's structure placement for many more: one lock per lookup made the
     * generation workers of all mod dimensions queue on it (212 s of summed monitor waits in a 22-dimension pack's start).
     */
    private final java.util.concurrent.atomic.AtomicReferenceArray<Tile> tiles = new java.util.concurrent.atomic.AtomicReferenceArray<>(SLOTS);

    private static int slot(long key) {
        long h = key * 0x9E3779B97F4A7C15L;
        return (int) (h >>> 52) & (SLOTS - 1);
    }

    @Override
    public Holder<Biome> getNoiseBiome(int qx, int qy, int qz, Climate.Sampler sampler) {
        int tx = qx >> TILE_SHIFT, tz = qz >> TILE_SHIFT;
        long key = ((long) tx << 32) | (tz & 0xFFFFFFFFL);
        int slot = slot(key);
        Tile tile = tiles.get(slot);
        if (tile == null || tile.key != key) {
            tile = computeTile(tx, tz, key);
            if (tile == null) return fallback(); // no chunk manager yet, or it threw: not kept
            tiles.set(slot, tile);
        }
        return tile.biomes[((qz & (TILE - 1)) << TILE_SHIFT) | (qx & (TILE - 1))];
    }

    private Holder<Biome> fallback() {
        Holder<Biome> fallback = byLegacyId().get(1); // plains
        return fallback != null ? fallback : biomes.stream().findFirst().orElseThrow();
    }

    /** The biomes of one tile, each from the chunk manager's {@code getBiomeGenAt} at the quart's centre (null if there is no manager or it throws). */
    @SuppressWarnings("unchecked")
    private Tile computeTile(int tx, int tz, long key) {
        WorldChunkManager m = manager;
        if (m == null) {
            var provider = worldProvider();
            if (provider != null) manager = m = provider.worldChunkMgr;
        }
        if (m == null) return customTile(tx, tz, key);
        Map<Integer, Holder<Biome>> map = byLegacyId();
        Holder<Biome> fallback = fallback();
        Holder<Biome>[] out = new Holder[TILE * TILE];
        BiomeGenBase[] legacy = new BiomeGenBase[TILE * TILE];
        int qx0 = tx << TILE_SHIFT, qz0 = tz << TILE_SHIFT;
        try {
            try (org.kylebeep.legacyconnector.core.worldgen.GenerationTurns.Turn turn138 = LegacyGeneration.turn(LegacyGeneration.monitor(m), dimension, qx0 >> 2, qz0 >> 2)) { // nearest a player first
                synchronized (LegacyGeneration.monitor(m)) { // legacy layers keep per-call state, often static
                    synchronized (m) {
                        for (int dz = 0; dz < TILE; dz++) {
                            for (int dx = 0; dx < TILE; dx++) {
                                BiomeGenBase biome = m.getBiomeGenAt(((qx0 + dx) << 2) + 2, ((qz0 + dz) << 2) + 2);
                                Holder<Biome> h = holderOf(biome, map);
                                out[(dz << TILE_SHIFT) | dx] = h == null ? fallback : h;
                                legacy[(dz << TILE_SHIFT) | dx] = biome;
                            }
                        }
                        LegacyGeneration.tidy(m);
                    }
                }
            }
        } catch (RuntimeException | LinkageError e) {
            if (!failureLogged) {
                failureLogged = true;
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Dimensions").warn(
                        "The biome provider of dimension {} threw; plains stand in where it does (logged once)", dimension, e);
            }
            return null; // a broken biome provider must not take the server down
        }
        return new Tile(key, out, legacy);
    }

    /**
     * A tile of a provider without a chunk manager that answers its biomes itself (DragonAPI's {@code CustomBiomeDistributionWorld}:
     * ChromatiCraft's dimension, whose biomes stood in as plains). Null when the provider is not one.
     */
    @SuppressWarnings("unchecked")
    private Tile customTile(int tx, int tz, long key) {
        var provider = worldProvider();
        if (!legacyconnector.v1_7_10.net.minecraft.world.World.mcc$hasCustomBiomes(provider)) return null;
        var level = own();
        if (level == null) {
            var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            level = server == null ? null : server.getLevel(LegacyDimensions.levelKey(dimension));
        }
        if (level == null) return null;
        var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
        Map<Integer, Holder<Biome>> map = byLegacyId();
        Holder<Biome> fallback = fallback();
        Holder<Biome>[] out = new Holder[TILE * TILE];
        BiomeGenBase[] legacy = new BiomeGenBase[TILE * TILE];
        int qx0 = tx << TILE_SHIFT, qz0 = tz << TILE_SHIFT;
        try (org.kylebeep.legacyconnector.core.worldgen.GenerationTurns.Turn turn178 = LegacyGeneration.turn(LegacyGeneration.monitor(provider), dimension, qx0 >> 2, qz0 >> 2)) { // nearest a player first
            synchronized (LegacyGeneration.monitor(provider)) {
                for (int dz = 0; dz < TILE; dz++) {
                    for (int dx = 0; dx < TILE; dx++) {
                        BiomeGenBase biome = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$customBiome(provider, world,
                                ((qx0 + dx) << 2) + 2, ((qz0 + dz) << 2) + 2);
                        // no answer yet (a mod that fills its biome map on threads of its own): plains stand in, but the tile is not kept
                        if (biome == null) return null;
                        Holder<Biome> h = holderOf(biome, map);
                        out[(dz << TILE_SHIFT) | dx] = h == null ? fallback : h;
                        legacy[(dz << TILE_SHIFT) | dx] = biome;
                    }
                }
            }
        } catch (RuntimeException | LinkageError e) {
            return null; // the provider threw: plains stand in, not kept
        }
        return new Tile(key, out, legacy);
    }

    /** The modern biome of each legacy biome instance a chunk manager answered (read and filled without a lock: a racy fill only repeats the lookup). */
    private final Map<BiomeGenBase, Holder<Biome>> byInstance = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());

    /**
     * The modern biome of a legacy biome, known by the instance: a mod biome by its own modern id even when its legacy id was taken by
     * another biome (an id collision moved it, or it never entered the biome array), a vanilla biome by its id. Looking mod biomes up by
     * {@code biomeID} gave a dimension whose biome ids collide with vanilla ones vanilla biomes. Null if the dimension cannot generate it.
     */
    private Holder<Biome> holderOf(BiomeGenBase biome, Map<Integer, Holder<Biome>> map) {
        if (biome == null) return null;
        Holder<Biome> h = byInstance.get(biome);
        if (h != null) return h;
        if (biome.mcc$isModBiome()) h = byKey.get(biome.mcc$modernId()); // a vanilla biome a mod touched keeps the vanilla biome
        if (h == null) {
            Identifier id = LegacyEntitySpawns.modernBiome(biome);
            h = id == null ? null : byKey.get(id);
        }
        if (h == null) h = map.get(biome.biomeID);
        if (h != null) byInstance.put(biome, h);
        return h;
    }

    /**
     * The legacy biome at a block if its tile was already looked up (generation fills the tiles of every chunk it makes), else null;
     * never takes a lock. The server thread asks this first ({@code World.getBiomeGenForCoords} of a mod dimension), so a mob or a tile
     * entity asking for its biome does not wait for a worker that holds the generation lock through a whole chunk's population.
     */
    /** Chunk columns of exact per-block answers ({@link #exactLegacy}); one slot per chunk position, a newer chunk replaces an older one. */
    private static final int EXACT_SLOTS = 4096;
    private final java.util.concurrent.atomic.AtomicReferenceArray<ExactColumn> exact = new java.util.concurrent.atomic.AtomicReferenceArray<>(EXACT_SLOTS);

    private record ExactColumn(long key, BiomeGenBase[] biomes) {}

    private static long chunkKey(int blockX, int blockZ) {
        return ((long) (blockX >> 4) << 32) | ((blockZ >> 4) & 0xFFFFFFFFL);
    }

    /**
     * The chunk manager's exact answer for a block column if it was looked up before, else null; never takes a lock. A legacy generator
     * asks the biome of the same columns again and again (per height, per sapling, per attempt): each call ran the manager's layers or
     * noise again under the generation lock (a noise-based manager without a cache took a 40 s tick for one chunk's population), while
     * every other worker queued on it. A manager's biome at a column is fixed, so the first answer stands.
     */
    public BiomeGenBase exactLegacy(int blockX, int blockZ) {
        long key = chunkKey(blockX, blockZ);
        ExactColumn column = exact.get(slot(key) & (EXACT_SLOTS - 1));
        return column == null || column.key != key ? null : column.biomes[((blockZ & 15) << 4) | (blockX & 15)];
    }

    /** Keeps an answer of the chunk manager for {@link #exactLegacy} (a racing fill only repeats a lookup). */
    public void rememberExact(int blockX, int blockZ, BiomeGenBase biome) {
        if (biome == null) return;
        long key = chunkKey(blockX, blockZ);
        int slot = slot(key) & (EXACT_SLOTS - 1);
        ExactColumn column = exact.get(slot);
        if (column == null || column.key != key) {
            column = new ExactColumn(key, new BiomeGenBase[256]);
            exact.set(slot, column);
        }
        column.biomes[((blockZ & 15) << 4) | (blockX & 15)] = biome;
    }

    public BiomeGenBase peekLegacy(int blockX, int blockZ) {
        int qx = blockX >> 2, qz = blockZ >> 2;
        long key = ((long) (qx >> TILE_SHIFT) << 32) | ((qz >> TILE_SHIFT) & 0xFFFFFFFFL);
        Tile tile = tiles.get(slot(key));
        return tile == null || tile.key != key ? null : tile.legacy[((qz & (TILE - 1)) << TILE_SHIFT) | (qx & (TILE - 1))];
    }
}
