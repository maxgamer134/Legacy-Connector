package org.kylebeep.legacyconnector.core.worldgen;

import org.kylebeep.legacyconnector.core.flags.Flags;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import org.kylebeep.legacyconnector.core.LegacyConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Makes what legacy world generators build in place (ChromatiCraft's pylons and dungeons, Thaumcraft's mounds and obelisks, Witchery's
 * huts: written block by block from an {@code IWorldGenerator}) locatable with {@code /locate structure}, without changing generation.
 *
 * <p>Every legacy generator with a placed feature of its own ({@link LegacyGenerators}) gets a modern structure
 * {@code <mod>:<name>} ({@link LegacyGeneratorStructure}; the name is the generator's class without {@code _generator}, e.g.
 * {@code chromaticraft:pylon}; a mod's single world generator is {@code <mod>:structures}), with a structure set and the
 * biome tag {@code <mod>:has_structure/<name>} (the overworld, the Nether and the End). The game never lays out a start of it.
 * Instead, each run of the generator in a chunk's decoration is observed: the writes the legacy world makes ({@link #observeWrite}, from
 * {@link InPlaceStructureGuard#allowWrite}). When the run built a structure ({@value #BUILD_MIN_DEFAULT} or more blocks into air, water
 * or plants, of which at least {@value #MADE_MIN_DEFAULT} are not natural: not ground, ores, logs, leaves, plants or fluids, or block
 * entities), a start with one {@link LegacyMarkerPiece} covering the built area is added to the chunk at its centre and the chunk's
 * structure data is refreshed, so the start is saved with the chunk and {@code /locate} finds it like any modern structure. Trees and
 * plants are natural, ores replace ground: neither counts. A generator that "builds" in more than a quarter of the chunks it ran in is
 * no structure generator; it is no longer recorded (logged once).
 *
 * <p>Limits: only structures in chunks that have generated are found (locate does not create them in new chunks, see
 * {@link LegacyGeneratorStructure#findGenerationPoint}); one structure per run (of several kinds built in one run, the first names it);
 * a mod's own dimension is observed building by building ({@link LegacyDimensionStructures});
 * a call undone by {@link InPlaceStructureGuard} is not recorded; writes a generator defers past its region are not part of the box.
 * Switch: {@code structures.locatable} (when false, the structures stay defined without biomes, so recorded starts still load).
 */
public final class LegacyGeneratorStructures {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Structures");
    static final int BUILD_MIN_DEFAULT = 24;
    static final int MADE_MIN_DEFAULT = 8;
    /** Solid blocks one run puts in above which a rare build is a landmark whatever it is made of (a giant tree). */
    static final int LANDMARK_MIN = 1500;
    /** Solid blocks a structure class puts in at once above which one block that is not natural makes the run a structure. */
    static final int LISTED_MIN = 100;
    private static final int BUILD_MIN = Flags.LOCATABLE_BUILD_MIN.getInt(BUILD_MIN_DEFAULT);
    private static final int MADE_MIN = Flags.LOCATABLE_MADE_MIN.getInt(MADE_MIN_DEFAULT);
    /** Runs before a generator's build share is judged, and the share above which it is no structure generator. */
    private static final int SHARE_MIN_CALLS = 256;
    private static final double SHARE_MAX = 0.25;

    /** Feature id of the generator ({@code <mod>:legacy_worldgen/...}) -> its structure id; assigned once per session (stable ids). */
    private static final Map<ResourceLocation, ResourceLocation> STRUCTURES = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, Stats> STATS = new ConcurrentHashMap<>();
    private static final List<Predicate<BlockState>> NATURAL = new CopyOnWriteArrayList<>();
    private static final Map<Block, Boolean> NATURAL_CACHE = new ConcurrentHashMap<>();
    private static final AtomicInteger MARKS = new AtomicInteger();
    private static final Map<ResourceLocation, AtomicInteger> RECORDED = new ConcurrentHashMap<>();
    private static volatile boolean announced;

    private LegacyGeneratorStructures() {}

    /** {@code structures.locatable}: legacy generator structures are recorded and locatable. */
    public static boolean enabled() {
        return LegacyConfig.structuresLocatable() && LegacyGeneratorStructure.TYPE != null && LegacyMarkerPiece.TYPE != null;
    }

    /** A version bridge's test for natural legacy blocks (its logs, leaves, plants, fluids), which do not make a build a structure. */
    public static void addNaturalBlocks(Predicate<BlockState> test) {
        NATURAL.add(test);
        NATURAL_CACHE.clear();
    }

    private static final class Stats {
        final AtomicInteger calls = new AtomicInteger();
        final AtomicInteger marks = new AtomicInteger();
        final AtomicInteger few = new AtomicInteger();
        volatile boolean off;
    }

    // ------------------------------------------------------------------ generated data

    /** The structure of a generator's feature id, or null (none: not observable, or registered after the data was built). */
    static ResourceLocation structureOf(ResourceLocation feature) {
        return feature == null ? null : STRUCTURES.get(feature);
    }

    /** Writes structure, structure set and biome tag of every observable generator (from {@link LegacyGenerators#contribute}). */
    static void contribute(List<ResourceLocation> features, Map<String, Supplier<byte[]>> out) {
        if (LegacyGeneratorStructure.TYPE == null) return;
        boolean on = LegacyConfig.structuresLocatable();
        List<String> ids = new ArrayList<>();
        Map<ResourceLocation, String> all = new java.util.LinkedHashMap<>();
        synchronized (STRUCTURES) {
            for (ResourceLocation feature : features) {
                ResourceLocation id = STRUCTURES.computeIfAbsent(feature, LegacyGeneratorStructures::newId);
                all.put(id, feature.toString());
                ids.add(id.toString());
            }
        }
        // the structure classes inside the generators, each a structure of its own (LegacyStructureClasses)
        LegacyStructureClasses.contribute(LegacyGeneratorStructures::taken, all::put);
        Map<ResourceLocation, ResourceLocation> buildings = LegacyStructureNames.buildings(all.keySet(), LegacyGeneratorStructures::ofTheGamesOwn);
        all.forEach((id, generator) -> write(id, buildings.get(id), generator, on, out));
        LegacyStructureNames.tags(buildings, LegacyGeneratorStructures::ofTheGamesOwn, out);
        if (on && !ids.isEmpty() && !announced) {
            announced = true;
            LOG.info("{} legacy world generator(s) are locatable structures (recorded where they build): {}", ids.size(), String.join(", ", ids));
        }
    }

    private static ResourceLocation newId(ResourceLocation feature) {
        String ns = feature.getNamespace();
        String base = feature.getPath();
        base = base.substring(base.lastIndexOf('/') + 1);
        String suffix = "";
        var m = java.util.regex.Pattern.compile("^(.*?)(_\\d+)?$").matcher(base);
        if (m.matches()) {
            base = m.group(1);
            suffix = m.group(2) == null ? "" : m.group(2);
        }
        String name = base.replaceAll("(_world)?_gen(erator)?$", "").replaceAll("^world_gen(erator)?_", "");
        if (name.startsWith(ns + "_")) name = name.substring(ns.length() + 1);
        if (name.isEmpty() || name.equals(ns) || name.equals("world") || name.equals("gen") || name.equals("generator")) name = "structures";
        ResourceLocation id = LegacyStructureNames.id(ns, name + suffix, name + suffix, LegacyGeneratorStructures::taken);
        return id != null ? id : LegacyStructureNames.id("legacyconnector", "generator", "generator", LegacyGeneratorStructures::taken);
    }

    /** An id already used by another generator, or by a legacy MapGenStructure made modern (LegacyStructureRegistry). */
    private static boolean taken(ResourceLocation id) {
        return STRUCTURES.containsValue(id) || ofTheGamesOwn(id);
    }

    /** The id of a legacy MapGenStructure made modern: the game starts that one itself. */
    private static boolean ofTheGamesOwn(ResourceLocation id) {
        for (LegacyStructureSource s : LegacyStructureRegistry.sources()) if (id.equals(s.id())) return true;
        return false;
    }

    private static void write(ResourceLocation id, ResourceLocation building, String generator, boolean on, Map<String, Supplier<byte[]>> out) {
        String ns = id.getNamespace(), path = id.getPath();
        ResourceLocation tag = LegacyStructureNames.biomes(building);

        JsonObject structure = new JsonObject();
        structure.addProperty("type", "legacyconnector:legacy_generator_structure");
        structure.addProperty("generator", generator);
        structure.addProperty("biomes", "#" + tag);
        structure.add("spawn_overrides", new JsonObject());
        structure.addProperty("step", "top_layer_modification");
        structure.addProperty("terrain_adaptation", "none");
        put(out, "data/" + ns + "/worldgen/structure/" + path + ".json", structure);

        // every chunk can hold a recorded start; the game itself starts none
        JsonObject set = new JsonObject();
        JsonArray entries = new JsonArray();
        JsonObject entry = new JsonObject();
        entry.addProperty("structure", id.toString());
        entry.addProperty("weight", 1);
        entries.add(entry);
        set.add("structures", entries);
        JsonObject placement = new JsonObject();
        placement.addProperty("type", "legacyconnector:recorded");
        placement.addProperty("salt", Math.floorMod(id.toString().hashCode(), Integer.MAX_VALUE));
        set.add("placement", placement);
        put(out, "data/" + ns + "/worldgen/structure_set/" + path + ".json", set);

        // where the generator may build: the vanilla dimensions (legacy generators check the dimension themselves). Empty when switched
        // off: the structure stays defined (recorded starts load) but is in no dimension's structure sets, so locate skips it.
        JsonObject biomes = new JsonObject();
        JsonArray values = new JsonArray();
        if (on) {
            values.add(optional("#minecraft:is_overworld"));
            values.add(optional("#minecraft:is_nether"));
            values.add(optional("#minecraft:is_end"));
        }
        biomes.add("values", values);
        put(out, "data/" + ns + "/tags/worldgen/biome/" + tag.getPath() + ".json", biomes);
    }

    private static JsonObject optional(String id) {
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        o.addProperty("required", false);
        return o;
    }

    private static void put(Map<String, Supplier<byte[]>> out, String path, JsonObject json) {
        byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
        out.put(path, () -> bytes);
    }

    // ------------------------------------------------------------------ observing one generator run

    /** What one run of a legacy generator in one chunk wrote. */
    public static final class Observation {
        final WorldGenRegion region;
        final ResourceLocation structure;
        final Observation outer;
        /** The structure class building (LegacyStructureClasses), looked up at the first made block; null: the generator's own id. */
        ResourceLocation sub;
        boolean subChecked;
        int builds;
        int made;
        int solid;
        boolean undone;
        /** What it sets, for the structure's file. */
        LegacyStructureFiles.Run file;
        /** The middle of the whole structure when this is one chunk's part of it, else that of what was built. */
        private int[] centre;
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;

        Observation(WorldGenRegion region, ResourceLocation structure, Observation outer) {
            this.region = region;
            this.structure = structure;
            this.outer = outer;
        }

        void centre(int x, int z) {
            centre = new int[] {x, z};
        }

        int middleX() {
            return centre != null ? centre[0] : (minX + maxX) >> 1;
        }

        int middleZ() {
            return centre != null ? centre[1] : (minZ + maxZ) >> 1;
        }

        void record(BlockPos p, BlockState prev, BlockState next) {
            if (!InPlaceStructureGuard.isBuild(prev, next)) return;
            builds++;
            if (!next.isAir() && next.getFluidState().isEmpty()) solid++;
            if (InPlaceStructureGuard.holdsBlockEntity(next) || !next.isAir() && !natural(next)) {
                made++;
                if (!subChecked) {
                    subChecked = true;
                    sub = LegacyStructureClasses.attribute();
                }
            }
            int x = p.getX(), y = p.getY(), z = p.getZ();
            if (x < minX) minX = x;
            if (y < minY) minY = y;
            if (z < minZ) minZ = z;
            if (x > maxX) maxX = x;
            if (y > maxY) maxY = y;
            if (z > maxZ) maxZ = z;
        }
    }

    private static final ThreadLocal<Observation> OBSERVATION = new ThreadLocal<>();

    /**
     * Starts observing a run of the generator whose feature is {@code feature} in the chunk {@code level} decorates; null when there is
     * nothing to record (switched off, no structure, not a generation region, a generator judged no structure generator). Pass the
     * result to {@link #end}.
     */
    public static Observation begin(WorldGenLevel level, ResourceLocation feature) {
        Observation outer = OBSERVATION.get();
        if (!(level instanceof WorldGenRegion region) || !enabled()) return null;
        ResourceLocation id = structureOf(feature);
        if (id == null) return null;
        Stats s = STATS.get(id);
        if (s != null && s.off) return null;
        Observation o = new Observation(region, id, outer);
        OBSERVATION.set(o);
        o.file = LegacyStructureFiles.begin(region, null);
        return o;
    }

    /**
     * A run built a structure: enough blocks that are not natural, or so many solid blocks at once that the thing is a landmark.
     * {@code listed}: a structure class of the mod built it, so in a large build one block that is not natural is enough (a lair of
     * the mod's own ice with a few spawn blocks in it); a tree or boulder with an odd block is smaller.
     */
    static boolean isStructure(int builds, int made, int solid, boolean listed) {
        return builds >= BUILD_MIN && (made >= MADE_MIN || listed && made >= 1 && solid >= LISTED_MIN) || solid >= LANDMARK_MIN;
    }

    /** Ends an observation: records a start where the run built a structure. Never throws. */
    public static void end(Observation o) {
        if (o == null) return;
        if (o.outer == null) OBSERVATION.remove();
        else OBSERVATION.set(o.outer);
        LegacyStructureFiles.end(o.file);
        recordRun(o);
    }

    /** Records what a generator's run built, unless it builds too often to be a structure generator. Never throws. */
    static void recordRun(Observation o) {
        try {
            Stats s = STATS.computeIfAbsent(o.structure, k -> new Stats());
            int calls = s.calls.incrementAndGet();
            if (o.undone || s.off) return;
            boolean structure = isStructure(o.builds, o.made, o.solid, o.sub != null);
            // what the rule for structure classes adds or turns down, so that a world's log says which classes it touches
            if (o.sub != null && o.builds >= BUILD_MIN && o.made < MADE_MIN && o.solid < LANDMARK_MIN) {
                int n = s.few.incrementAndGet();
                if (Integer.bitCount(n) == 1) {
                    LOG.info("Structure class {} built {} solid blocks, {} of them not natural: {} ({} such builds)", o.sub, o.solid, o.made,
                            structure ? "recorded" : "not recorded", n);
                }
            }
            if (!structure) return;
            int marks = s.marks.incrementAndGet();
            if (calls >= SHARE_MIN_CALLS && marks > calls * SHARE_MAX) {
                s.off = true;
                LOG.info("Legacy world generator structure {} built in {} of {} chunks: not a structure generator, no longer recorded", o.structure, marks, calls);
                return;
            }
            mark(o);
        } catch (RuntimeException | LinkageError e) {
            FailureLog.failed(o.structure, e);
        }
    }

    /** Records a building of a mod dimension, whose class says what it is. Never throws. */
    static void recordHere(Observation o) {
        try {
            if (!o.undone) mark(o);
        } catch (RuntimeException | LinkageError e) {
            FailureLog.failed(o.structure, e);
        }
    }

    /** The structure a generator's own builds are recorded as, or null: it has none, or was judged no structure generator. */
    static ResourceLocation recordedAs(ResourceLocation feature) {
        ResourceLocation id = structureOf(feature);
        Stats s = id == null ? null : STATS.get(id);
        return s != null && s.off ? null : id;
    }

    /** What this thread's writes are counted for now, or null. */
    static Observation observed() {
        return OBSERVATION.get();
    }

    /** Counts this thread's writes for {@code o} from now on; null: for nothing. */
    static void observe(Observation o) {
        if (o == null) OBSERVATION.remove();
        else OBSERVATION.set(o);
    }

    /** Pauses the thread's observation (a legacy structure piece placed from inside a generator run is not part of it). */
    public static Observation suspend() {
        Observation o = OBSERVATION.get();
        if (o != null) OBSERVATION.remove();
        return o;
    }

    public static void resume(Observation o) {
        if (o != null) OBSERVATION.set(o);
    }

    /** Whether a write into {@code level} on this thread is observed (the guard then reads the block it replaces). */
    static boolean observing(LevelAccessor level) {
        Observation o = OBSERVATION.get();
        return o != null && o.region == level;
    }

    /** A write the legacy world makes (after the guard allowed it). */
    static void observeWrite(LevelAccessor level, BlockPos pos, BlockState prev, BlockState next) {
        Observation o = OBSERVATION.get();
        if (o != null && o.region == level && next != null && prev != null) o.record(pos, prev, next);
    }

    /**
     * A write the legacy world defers past the region (placed when that chunk generates): part of what the run built. The block it
     * replaces is not known yet; a non-air block counts as built into air.
     */
    public static void observeDeferred(LevelAccessor level, BlockPos pos, BlockState next) {
        Observation o = OBSERVATION.get();
        if (next != null && LegacyStructureFiles.noting(level)) LegacyStructureFiles.wrote(level, pos, Blocks.AIR.defaultBlockState(), next);
        if (o != null && o.region == level && next != null && !next.isAir()) o.record(pos, Blocks.AIR.defaultBlockState(), next);
    }

    /** The guard undid the current call in {@code region}: nothing of it stays, nothing is recorded. */
    static void undone(LevelAccessor region) {
        LegacyStructureFiles.undone(region);
        for (Observation o = OBSERVATION.get(); o != null; o = o.outer) if (o.region == region) o.undone = true;
    }

    /** Natural blocks: what terrain, trees, plants, ores and fluids are made of (they do not make a build a structure). */
    static boolean natural(BlockState s) {
        Block b = s.getBlock();
        Boolean known = NATURAL_CACHE.get(b);
        if (known != null) return known;
        boolean n = computeNatural(s);
        if (NATURAL_CACHE.size() < 100_000) NATURAL_CACHE.put(b, n);
        return n;
    }

    private static boolean computeNatural(BlockState s) {
        if (s.isAir() || !s.getFluidState().isEmpty() && s.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) return true;
        if (s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES) || s.is(BlockTags.FLOWERS) || s.is(BlockTags.SAPLINGS) || s.is(BlockTags.REPLACEABLE)
                || s.is(BlockTags.REPLACEABLE_BY_TREES) || s.is(BlockTags.CROPS) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.BASE_STONE_NETHER)
                || s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.ICE) || s.is(BlockTags.SNOW) || s.is(BlockTags.TERRACOTTA)
                || s.is(BlockTags.CORALS) || s.is(BlockTags.CORAL_BLOCKS) || s.is(BlockTags.CAVE_VINES) || s.is(net.neoforged.neoforge.common.Tags.Blocks.ORES)) {
            return true;
        }
        Block b = s.getBlock();
        if (b instanceof net.minecraft.world.level.block.BushBlock || b instanceof net.minecraft.world.level.block.VineBlock
                || b instanceof net.minecraft.world.level.block.LeavesBlock || b instanceof net.minecraft.world.level.block.GrowingPlantBlock
                || b instanceof net.minecraft.world.level.block.CactusBlock || b instanceof net.minecraft.world.level.block.SugarCaneBlock
                || b instanceof net.minecraft.world.level.block.HugeMushroomBlock || b instanceof net.minecraft.world.level.block.SnowLayerBlock
                || b instanceof net.minecraft.world.level.block.CocoaBlock || b instanceof net.minecraft.world.level.block.BambooStalkBlock) {
            return true;
        }
        if (b == Blocks.GRAVEL || b == Blocks.CLAY || b == Blocks.SANDSTONE || b == Blocks.RED_SANDSTONE || b == Blocks.OBSIDIAN
                || b == Blocks.END_STONE || b == Blocks.BEDROCK || b == Blocks.MAGMA_BLOCK || b == Blocks.GLOWSTONE || b == Blocks.MOSS_BLOCK) {
            return true;
        }
        for (Predicate<BlockState> p : NATURAL) {
            try {
                if (p.test(s)) return true;
            } catch (RuntimeException | LinkageError e) {
                // not decidable: made
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ recording a start

    private static void mark(Observation o) {
        WorldGenRegion region = o.region;
        ServerLevel level = region.getLevel();
        // the structure class that built it, if it has an id, else the generator's own
        ResourceLocation id = o.sub != null ? o.sub : o.structure;
        boolean here = LegacyStructureRegistry.generatesIn(level, id);
        if (ofTheGamesOwn(id) && !LegacyStructureRegistry.runsOldGenerator(level)) return; // the game keeps that start itself
        // the chunks of one legacy start are joined in one file
        LegacyStructureFiles.keep(o.file, id, o.centre == null ? null : level.dimension().location() + " " + o.centre[0] + " " + o.centre[1]);
        if (!here) { // no such set here (a mod dimension, superflat): the chunk keeps no start, the index alone answers /locate
            LegacyStructureIndex.record(level, id, o.middleX(), o.middleZ());
            log(id, o);
            return;
        }
        Structure structure = region.registryAccess().registry(Registries.STRUCTURE).map(r -> r.get(id)).orElse(null);
        if (structure == null) return;
        BoundingBox box = new BoundingBox(o.minX, o.minY, o.minZ, o.maxX, o.maxY, o.maxZ);
        ChunkPos centre = region.getCenter();
        // the start sits in the chunk at the middle of what was built (legacy generators build at +8, often across chunk borders),
        // within the region's writable area
        int cx = clamp(((o.minX + o.maxX) >> 1) >> 4, centre.x - 1, centre.x + 1);
        int cz = clamp(((o.minZ + o.maxZ) >> 1) >> 4, centre.z - 1, centre.z + 1);
        if (!RegionChunks.writable(region, cx, cz)) { // towards the chunk whose step runs, which is beside the centre
            cx = centre.x;
            cz = centre.z;
        }
        ChunkPos at = new ChunkPos(cx, cz);
        ChunkAccess chunk = region.getChunk(cx, cz);
        StructureStart existing = chunk.getStartForStructure(structure);
        if (existing != null && existing.isValid()) return; // already recorded there
        StructureStart start = new StructureStart(structure, at, 0, new PiecesContainer(List.of(new LegacyMarkerPiece(box))));
        StructureMarks.start(chunk, structure, start);
        long packed = at.toLong();
        for (int x = centre.x - 1; x <= centre.x + 1; x++) {
            for (int z = centre.z - 1; z <= centre.z + 1; z++) {
                if (!box.intersects(x << 4, z << 4, (x << 4) + 15, (z << 4) + 15) || !RegionChunks.writable(region, x, z) || !RegionChunks.readable(region, x, z)) continue;
                StructureMarks.reference(region.getChunk(x, z), structure, packed);
            }
        }
        // StructureCheck (what /locate asks) keeps what it read of loaded chunks: refresh this one
        level.onStructureStartsAvailable(chunk);
        LegacyStructureIndex.record(level, id, (o.minX + o.maxX) >> 1, (o.minZ + o.maxZ) >> 1);
        log(id, o);
    }

    private static void log(ResourceLocation id, Observation o) {
        int n = MARKS.incrementAndGet();
        int ofIt = RECORDED.computeIfAbsent(id, k -> new AtomicInteger()).incrementAndGet();
        if (n <= 5 || n % 500 == 0 || Integer.bitCount(ofIt) == 1) {
            LOG.info("Legacy structure {} recorded at {} {} {} ({} blocks; {} recorded so far, {} of this one)", id, (o.minX + o.maxX) >> 1, o.minY,
                    (o.minZ + o.maxZ) >> 1, o.builds, n, ofIt);
        }
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    /** Throttled failure log. */
    private static final class FailureLog {
        private static final Set<ResourceLocation> SEEN = ConcurrentHashMap.newKeySet();

        static void failed(ResourceLocation id, Throwable e) {
            org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("recording legacy structure " + id, null, e);
            if (SEEN.add(id)) LOG.warn("Recording legacy structure {} failed (logged once): {}", id, e.toString());
        }
    }
}
