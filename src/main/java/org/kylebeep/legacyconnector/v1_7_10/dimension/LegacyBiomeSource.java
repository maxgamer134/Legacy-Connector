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
import net.minecraft.resources.ResourceLocation;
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
    private volatile Map<ResourceLocation, Holder<Biome>> byKey = Map.of();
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
            ResourceLocation id = LegacyEntitySpawns.modernBiome(b);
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
        for (int i = 0; i < exact.length(); i++) exact.set(i, null); // the other level's manager answered these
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
    private volatile Map<ResourceLocation, Holder<Biome>> late = Map.of();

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
    public Map<ResourceLocation, java.util.function.Supplier<com.google.gson.JsonObject>> askProvider(net.minecraft.server.level.ServerLevel level) {
        LegacyDimensions.provider(level, dimension);
        return LegacyBiomes.registered();
    }

    @Override
    public void joined(Map<ResourceLocation, Holder<Biome>> joined) {
        late = joined;
        byLegacyId = null;
        byInstance.clear();
        for (int i = 0; i < tiles.length(); i++) tiles.set(i, null);
    }

    private Map<Integer, Holder<Biome>> byLegacyId() {
        Map<Integer, Holder<Biome>> map = byLegacyId;
        if (map == null) {
            Map<ResourceLocation, Holder<Biome>> keys = new HashMap<>();
            for (Holder<Biome> h : biomes) h.unwrapKey().ifPresent(k -> keys.put(k.location(), h));
            keys.putAll(late);
            byKey = keys;
            map = new HashMap<>();
            for (BiomeGenBase b : BiomeGenBase.getBiomeGenArray()) {
                if (b == null) continue;
                ResourceLocation id = LegacyEntitySpawns.modernBiome(b);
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

    /**
     * The biomes of one tile, each from the chunk manager's {@code getBiomeGenAt} at the quart's centre (null if there is no manager or it throws). A manager
     * that answers only the generators itself is asked as they ask ({@link WorldChunkManager#mcc$hasOwnChunks}).
     */
    @SuppressWarnings("unchecked")
    private Tile computeTile(int tx, int tz, long key) {
        WorldChunkManager m = manager;
        if (m == null) {
            var provider = worldProvider();
            // a view of the world's biomes asks this very source
            if (provider != null && !(provider.worldChunkMgr instanceof WorldChunkManager.WorldView)) manager = m = provider.worldChunkMgr;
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
                        boolean chunks = m.mcc$hasOwnChunks();
                        BiomeGenBase[][] areas = chunks ? new BiomeGenBase[4][] : null;
                        for (int dz = 0; dz < TILE; dz++) {
                            for (int dx = 0; dx < TILE; dx++) {
                                int x = ((qx0 + dx) << 2) + 2, z = ((qz0 + dz) << 2) + 2;
                                BiomeGenBase biome;
                                if (chunks) {
                                    int of = dz >> 2 << 1 | dx >> 2;
                                    if (areas[of] == null) areas[of] = m.mcc$chunkArea(x >> 4, z >> 4);
                                    biome = areas[of][(z & 15) << 4 | (x & 15)];
                                } else biome = m.getBiomeGenAt(x, z);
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
            level = server == null ? null : server.getLevel(LegacyDimensions.generatedKey(dimension));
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
            ResourceLocation id = LegacyEntitySpawns.modernBiome(biome);
            h = id == null ? null : byKey.get(id);
        }
        if (h == null) h = map.get(biome.biomeID);
        if (h != null) byInstance.put(biome, h);
        return h;
    }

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
        int i = ((blockZ & 15) << 4) | (blockX & 15);
        if (column.biomes[i] == null) column.biomes[i] = biome; // a full array may be shared by the chunks of one biome
    }

    /** One full array per biome, for the chunks that lie in one biome (most do). */
    private final Map<BiomeGenBase, BiomeGenBase[]> uniform = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());

    /**
     * Keeps the 256 answers of one chunk (index {@code z << 4 | x}). Nothing is kept unless all are there and the ones at the centres of the biome cells are
     * what the chunk manager said there: a generator may leave its chunk's biome array unset or fill it with something of its own
     * ({@link #placeGenerated}).
     */
    boolean rememberChunk(int cx, int cz, BiomeGenBase[] biomes) {
        for (int i = 0; i < 256; i++) if (biomes[i] == null) return false;
        for (int z = 2; z < 16; z += 4) {
            for (int x = 2; x < 16; x += 4) if (peekLegacy((cx << 4) + x, (cz << 4) + z) != biomes[z << 4 | x]) return false;
        }
        keepColumns(cx, cz, biomes);
        return true;
    }

    private void keepColumns(int cx, int cz, BiomeGenBase[] biomes) {
        BiomeGenBase first = biomes[0];
        boolean one = true;
        for (BiomeGenBase biome : biomes) one &= biome == first;
        long key = chunkKey(cx << 4, cz << 4);
        exact.set(slot(key) & (EXACT_SLOTS - 1), new ExactColumn(key, one ? uniform.computeIfAbsent(first, b -> biomes.clone()) : biomes.clone()));
    }

    /**
     * The biome array of a chunk the mod's generator just made: 1.7.10 kept it with the chunk and answered every column from it. Costs the
     * chunk manager nothing, and the server thread later finds each column without waiting for a worker that generates.
     */
    void rememberGenerated(int cx, int cz, int[] ids) {
        if (ids == null || ids.length < 256) return;
        BiomeGenBase[] known = BiomeGenBase.getBiomeGenArray();
        BiomeGenBase[] biomes = new BiomeGenBase[256];
        for (int i = 0; i < 256; i++) {
            int id = ids[i];
            if (id < 0 || id >= known.length || (biomes[i] = known[id]) == null) return; // -1: not set, the manager is asked
        }
        rememberChunk(cx, cz, biomes);
    }

    /**
     * Biomes a generator wrote into its chunk that are not what the chunk manager says there: 1.7.10 answered every column from the chunk, so they stood. A
     * cell gets the one at its centre, as the manager's do; the columns are kept as well when the generator set all of them. {@code whole}: the ids are not
     * only the lower byte of the generator's.
     */
    void placeGenerated(net.minecraft.world.level.chunk.ChunkAccess chunk, int[] ids, boolean whole) {
        ids = completed(chunk.getPos().x, chunk.getPos().z, ids, whole);
        if (ids == null || ids.length < 256) return;
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        BiomeGenBase[] known = BiomeGenBase.getBiomeGenArray();
        @SuppressWarnings("unchecked")
        Holder<Biome>[] cells = new Holder[16];
        boolean written = false;
        for (int i = 0; i < 16; i++) {
            int x = (i & 3) * 4 + 2, z = (i >> 2) * 4 + 2, id = ids[z << 4 | x];
            if (id < 0 || id >= known.length || known[id] == null) continue; // not set
            BiomeGenBase said = peekLegacy(x0 + x, z0 + z);
            if (said == null) {
                getNoiseBiome((x0 + x) >> 2, 0, (z0 + z) >> 2, null); // not remembered any more
                said = peekLegacy(x0 + x, z0 + z);
            }
            if (said != null && (whole ? said.biomeID : said.biomeID & 255) == id) continue; // the manager's own, also where two biomes share a number
            cells[i] = holderOf(known[id], byLegacyId());
            written |= cells[i] != null;
        }
        if (!written) return;
        chunk.fillBiomesFromNoise((qx, qy, qz, sampler) -> {
            Holder<Biome> cell = cells[(qz & 3) << 2 | (qx & 3)];
            return cell != null ? cell : chunk.getNoiseBiome(qx, qy, qz);
        }, null);
        BiomeGenBase[] columns = new BiomeGenBase[256];
        for (int i = 0; i < 256; i++) {
            int id = ids[i];
            if (id < 0 || id >= known.length || (columns[i] = known[id]) == null) return;
        }
        keepColumns(chunk.getPos().x, chunk.getPos().z, columns);
    }

    /**
     * The columns a generator left unset: 1.7.10 asked the chunk manager for the column then ({@code Chunk.getBiomeGenForWorldCoords}). Only a manager that
     * tells the generators something else ({@link WorldChunkManager#mcc$hasOwnChunks}) needs them here; for the others this source asked the same already.
     */
    private int[] completed(int cx, int cz, int[] ids, boolean whole) {
        WorldChunkManager m = manager;
        if (m == null || !m.mcc$hasOwnChunks()) return ids;
        boolean all = ids != null && ids.length >= 256;
        for (int i = 0; all && i < 256; i++) all = ids[i] >= 0;
        if (all) return ids;
        int[] out = new int[256];
        try (var turn = LegacyGeneration.turn(LegacyGeneration.monitor(m), dimension, cx, cz)) {
            synchronized (LegacyGeneration.monitor(m)) {
                synchronized (m) {
                    for (int i = 0; i < 256; i++) {
                        out[i] = ids == null || i >= ids.length ? -1 : ids[i];
                        if (out[i] >= 0) continue;
                        BiomeGenBase biome = m.getBiomeGenAt((cx << 4) + (i & 15), (cz << 4) + (i >> 4));
                        if (biome != null) out[i] = whole ? biome.biomeID : biome.biomeID & 255;
                    }
                }
            }
        } catch (RuntimeException | LinkageError e) {
            return ids; // as in computeTile: a manager that throws leaves the land as it is
        }
        return out;
    }

    /** The modern biome this source puts where the chunk manager says {@code biome}. */
    public Holder<Biome> placed(BiomeGenBase biome) {
        Holder<Biome> h = holderOf(biome, byLegacyId());
        return h == null ? fallback() : h;
    }

    /** The modern biome this source gave the biome cell of a block, if it still knows; never takes a lock. */
    public Holder<Biome> peekPlaced(int blockX, int blockZ) {
        int qx = blockX >> 2, qz = blockZ >> 2;
        long key = ((long) (qx >> TILE_SHIFT) << 32) | ((qz >> TILE_SHIFT) & 0xFFFFFFFFL);
        Tile tile = tiles.get(slot(key));
        return tile == null || tile.key != key ? null : tile.biomes[((qz & (TILE - 1)) << TILE_SHIFT) | (qx & (TILE - 1))];
    }

    /** What the chunk manager said at the centre of a block's biome cell, if its tile is still known: right for that one column, not for the cell. */
    public BiomeGenBase peekLegacy(int blockX, int blockZ) {
        int qx = blockX >> 2, qz = blockZ >> 2;
        long key = ((long) (qx >> TILE_SHIFT) << 32) | ((qz >> TILE_SHIFT) & 0xFFFFFFFFL);
        Tile tile = tiles.get(slot(key));
        return tile == null || tile.key != key ? null : tile.legacy[((qz & (TILE - 1)) << TILE_SHIFT) | (qx & (TILE - 1))];
    }
}
