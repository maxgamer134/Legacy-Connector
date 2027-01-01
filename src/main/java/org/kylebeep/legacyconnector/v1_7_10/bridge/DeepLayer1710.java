package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.cpw.mods.fml.common.IWorldGenerator;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.level.WorldGenLevel;
import org.kylebeep.legacyconnector.core.LegacyConfig;
import org.kylebeep.legacyconnector.core.LegacyModLocks;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The deep layer of 1.7.10 world generators. 1.7.10 worlds ended at y=0; modern ones go down to -64 (deepslate, bedrock).
 * Every legacy {@code IWorldGenerator} runs a second time per chunk with the world shifted ({@link World#mcc$enterDeepPass}),
 * so that legacy y=0 is the dimension's bottom: ores, bedrock ores and underground structures spawn in the deep layer too.
 *
 * <p>Each generator's deep pass is a native placed feature, {@code <modid>:legacy_worldgen_deep/<generator>}, added to every
 * biome by a biome modifier of the same id (step {@code underground_ores}). Its placement is a {@code minecraft:height_range}
 * whose y is where legacy y=0 lands (default: the dimension's bottom); the window it generates into reaches from there up to
 * modern y=0 (the translation buries everything above). A placement at or above y=0 (the Nether, the End) runs nothing.
 * Data packs remove a generator's deep pass (replace its biome modifier with {@code neoforge:none}) or move it (change the
 * height). The config keys {@code deepLayer.enabled} / {@code deepLayer.excludeGenerators} decide which features are generated.
 *
 * <p>Generators that have no deep feature in the loaded data (registered after the data was built) keep running their deep
 * pass from the catch-all decorator ({@link #runUncovered}), and so do mod dimensions, whose chunk generators do not run biome
 * features.
 */
public final class DeepLayer1710 {
    /** One registered legacy generator, with the id of its deep feature. */
    public record Generator(IWorldGenerator generator, int weight, ReentrantLock lock, String id) {
        String className() {
            return org.kylebeep.legacyconnector.core.worldgen.OwnedGenerator.classOf(generator).getName();
        }
    }

    static final long DEEP_SEED = 0x5DEECE66DL;
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/WorldGen");

    private static final List<Generator> GENERATORS = new ArrayList<>();
    private static final Map<String, Generator> BY_ID = new ConcurrentHashMap<>();
    /** Ids of generators whose deep feature is part of the generated data (so the catch-all leaves them out). */
    private static final Set<String> FEATURED = ConcurrentHashMap.newKeySet();
    /**
     * Ids of generators of 1.4.7, 1.5.2 and 1.6.4 mods: they run the split deep layer by default. Those mods' ores sit at legacy y 0-63 (and a
     * world that ended at y=0); the shifted pass puts that band at -64..-1, so nothing generated above y=0 (#327, #328). Split keeps the
     * mod's ore count and spreads the band over -64..63. {@code deepLayer.shiftedMods} still selects the shifted pass for a mod.
     */
    private static final Set<String> NUMERIC_ID_GENERATORS = ConcurrentHashMap.newKeySet();
    private static final Set<String> FAILED =ConcurrentHashMap.newKeySet();
    /**
     * Generators whose deep pass placed a block with a tile entity (a structure: the deep pass keeps ores only and refused it) and never
     * kept an ore there. Their deep pass stops: it only cost time and ran the mod's structure bookkeeping for structures never built.
     */
    private static final Set<String> BUILDS_STRUCTURES = ConcurrentHashMap.newKeySet();
    /**
     * Generators whose deep pass kept an ore: they keep their deep pass even when they also build structures (one callback for both), and only for
     * them the normal pass leaves blocks to it ({@link #shared}).
     */
    private static final Set<String> KEEPS_ORES = ConcurrentHashMap.newKeySet();
    private static final Set<String> UNKNOWN = ConcurrentHashMap.newKeySet();
    /** By class: how many deep runs were stopped at a structure ({@link #structure}), while no ore of the generator was seen. */
    private static final Map<String, Integer> STOPPED = new ConcurrentHashMap<>();
    /** By class: how many deep runs came to their end and left nothing, neither an ore nor a structure. */
    private static final Map<String, Integer> QUIET = new ConcurrentHashMap<>();
    /**
     * So many stopped runs, and as many that came to their end without an ore, settle that a generator builds structures only. A stopped run proves
     * nothing about ores: what it would have placed behind the structure was not seen, and a generator that builds in every chunk is stopped in every one.
     */
    static final int STOPS = 4;
    /** The deep run on this thread that may be stopped, null for none. */
    private static final ThreadLocal<Generator> STOPPABLE = new ThreadLocal<>();
    private static boolean contributing;

    private DeepLayer1710() {}

    /** Called for every {@code GameRegistry.registerWorldGenerator}: gives the generator its deep feature id. */
    public static synchronized Generator register(IWorldGenerator generator, int weight, ReentrantLock lock) {
        // FML keeps its generators in a set: registering one again adds nothing (ChromatiCraft registers DataTowerGenerator twice)
        for (Generator known : GENERATORS) if (known.generator == generator) return known;
        String id = uniqueId(namespace() + ":legacy_worldgen_deep/" + path(generator.getClass().getName()));
        Generator g = new Generator(generator, weight, lock, id);
        try {
            var active = org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710.active();
            String v = active == null ? null : active.record().version;
            if ("1.4.7".equals(v) || "1.5.2".equals(v) || "1.6.4".equals(v)) NUMERIC_ID_GENERATORS.add(id);
        } catch (RuntimeException | LinkageError ignored) {
            // no active mod: not an old-version generator
        }
        GENERATORS.add(g);
        BY_ID.put(id, g);
        if (!contributing) {
            contributing = true;
            GeneratedPack.addContributor(DeepLayer1710::contribute);
        }
        return g;
    }

    /** The registered generators (in registration order), for a per-generator registration of the normal pass. */
    public static synchronized List<Generator> generators() {
        return List.copyOf(GENERATORS);
    }

    /** The deep feature id of a generator, or null when it is not registered. */
    public static synchronized String featureId(IWorldGenerator generator) {
        for (Generator g : GENERATORS) if (g.generator == generator) return g.id;
        return null;
    }

    /** The deep layer mode of a generator (config): its mod id is the namespace of its feature id. */
    public static LegacyConfig.DeepMode mode(Generator g) {
        return LegacyConfig.deepLayerMode(g.id.substring(0, g.id.indexOf(':')), g.className(), NUMERIC_ID_GENERATORS.contains(g.id));
    }

    /** Whether the generator's ores move down as one piece (one shifted pass) instead of being spread over several heights. */
    static boolean unspread(Generator g) {
        return LegacyConfig.deepUnspread(g.id.substring(0, g.id.indexOf(':')), g.className());
    }

    /** As above for a registered legacy generator (decided by class when unknown). */
    static boolean unspread(IWorldGenerator generator) {
        synchronized (DeepLayer1710.class) {
            for (Generator g : GENERATORS) if (g.generator == generator) return unspread(g);
        }
        return LegacyConfig.deepUnspread(null, org.kylebeep.legacyconnector.core.worldgen.OwnedGenerator.classOf(generator).getName());
    }

    /** The mode for a registered legacy generator (decided by class when unknown). */
    public static LegacyConfig.DeepMode mode(IWorldGenerator generator) {
        synchronized (DeepLayer1710.class) {
            for (Generator g : GENERATORS) if (g.generator == generator) return mode(g);
        }
        return LegacyConfig.deepLayerMode(null, org.kylebeep.legacyconnector.core.worldgen.OwnedGenerator.classOf(generator).getName());
    }

    /** Whether the generator's deep pass runs at all (config; never one that would use up the generator's one-time flags). */
    public static boolean allowed(Generator g) {
        return LegacyConfig.deepLayerEnabled() && LegacyConfig.deepLayerAllows(g.className()) && mode(g) != LegacyConfig.DeepMode.ONE
                && !org.kylebeep.legacyconnector.core.worldgen.OneTimeFlags.has(org.kylebeep.legacyconnector.core.worldgen.OwnedGenerator.classOf(g.generator));
    }

    /** Whether the generator's deep pass still runs: the config allows it and it did not turn out to build structures only. */
    static boolean runs(Generator g) {
        return allowed(g) && !BUILDS_STRUCTURES.contains(g.className());
    }

    /**
     * How the normal pass of a generator shares its ores with the deep pass, OFF when it places everything itself. It leaves blocks to a deep pass only
     * when that pass runs and is known to keep ores: it went on refusing them for a deep pass that had stopped, and the walls of a structure set into
     * stone were placed by neither. Each chunk's deep passes run before its normal pass (underground_ores, top_layer_modification), so an ore generator
     * is known in the first chunk it has ores for, after every start.
     */
    static LegacyConfig.DeepMode shared(IWorldGenerator generator, int minY) {
        if (minY >= 0) return LegacyConfig.DeepMode.OFF;
        Generator g = null;
        synchronized (DeepLayer1710.class) {
            for (Generator known : GENERATORS) if (known.generator == generator) g = known;
        }
        return g != null && runs(g) && KEEPS_ORES.contains(g.className()) ? mode(g) : LegacyConfig.DeepMode.OFF;
    }

    /**
     * What one deep run says about its generator. {@code keptOre}: null = it kept nothing, true = a tagged ore, false = only blocks without the tag.
     * {@code structure}: it placed a block with a tile entity (refused). Untagged blocks of such a run may be the structure's walls: they prove nothing.
     *
     * @return true when the generator's deep pass stops now
     */
    static boolean learn(String className, Boolean keptOre, boolean structure) {
        if (keptOre != null && (keptOre || !structure)) KEEPS_ORES.add(className);
        if (keptOre == null && !structure && !KEEPS_ORES.contains(className)) QUIET.merge(className, 1, Integer::sum);
        return structure && keptOre == null && !KEEPS_ORES.contains(className) && BUILDS_STRUCTURES.add(className);
    }

    /** As {@link #learn} for a run that was stopped at a structure: what it would have placed after it was not seen. */
    static boolean learnStopped(String className, Boolean keptOre) {
        if (keptOre != null && keptOre) KEEPS_ORES.add(className);
        return STOPPED.merge(className, 1, Integer::sum) >= STOPS && QUIET.getOrDefault(className, 0) >= STOPS && learn(className, null, true);
    }

    /**
     * A deep run placed a block with a tile entity that is no ore, which the deep pass refuses: a structure, built by the normal pass at its own height.
     * The run ends here ({@link org.kylebeep.legacyconnector.core.worldgen.StoppedRun}), before the mod notes the structure down at this height; the run of
     * a generator known to place ores goes on for them, from its first chunk on when its code names the game's class for veins.
     */
    public static void structure() {
        Generator g = STOPPABLE.get();
        if (g == null || KEEPS_ORES.contains(g.className()) || veins(g)) return;
        STOPPABLE.remove(); // once: a mod may catch it
        throw new org.kylebeep.legacyconnector.core.worldgen.StoppedRun(g);
    }

    private static boolean veins(Generator g) {
        return org.kylebeep.legacyconnector.core.worldgen.StoppedRun.placesVeins(g.generator);
    }

    // ------------------------------------------------------------------ data

    /** Configured feature, placed feature and biome modifier per generator whose deep pass the config allows. */
    static void contribute(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.SERVER_DATA) return;
        for (Generator g : generators()) {
            if (!allowed(g)) {
                FEATURED.remove(g.id);
                continue;
            }
            int colon = g.id.indexOf(':');
            String ns = g.id.substring(0, colon);
            String path = g.id.substring(colon + 1);
            put(out, "data/" + ns + "/worldgen/configured_feature/" + path + ".json",
                    "{\"type\":\"legacyconnector:legacy_worldgen_deep\",\"config\":{\"generator\":\"" + g.id + "\"}}");
            // legacy y=0 at the dimension's bottom (and, in shifted mode, at the evenly spaced heights above it, see OreSpread)
            int passes = mode(g) == LegacyConfig.DeepMode.SHIFTED ? org.kylebeep.legacyconnector.core.worldgen.OreSpread.featureCount(unspread(g)) : 1;
            StringBuilder ids = new StringBuilder();
            for (int k = 0; k < passes; k++) {
                String pid = k == 0 ? g.id : g.id + "_s" + k;
                put(out, "data/" + ns + "/worldgen/placed_feature/" + pid.substring(colon + 1) + ".json",
                        "{\"feature\":\"" + g.id + "\",\"placement\":[{\"type\":\"minecraft:height_range\",\"height\":{\"above_bottom\":" + k * org.kylebeep.legacyconnector.core.worldgen.OreSpread.step() + "}}]}");
                if (k > 0) ids.append(',');
                ids.append('"').append(pid).append('"');
            }
            put(out, "data/" + ns + "/neoforge/biome_modifier/" + path + ".json",
                    "{\"type\":\"neoforge:add_features\",\"biomes\":{\"type\":\"neoforge:any\"},\"features\":[" + ids + "],\"step\":\"underground_ores\"}");
            FEATURED.add(g.id);
        }
    }

    private static void put(Map<String, Supplier<byte[]>> out, String path, String json) {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        out.put(path, () -> bytes);
    }

    // ------------------------------------------------------------------ running

    /** Runs the deep pass of the generator {@code id} in one chunk, legacy y=0 at {@code bottomY} (the feature's placed y). */
    static boolean place(WorldGenLevel level, String id, int chunkX, int chunkZ, int bottomY) {
        Generator g = BY_ID.get(id);
        if (g == null) {
            if (UNKNOWN.add(id)) LOG.warn("Deep layer feature for {} has no registered legacy world generator (stale data?): skipped", id);
            return false;
        }
        int shift = Math.max(bottomY, level.getMinBuildHeight());
        if (shift >= 0 || !runs(g)) return false;
        World world = World.mcc$wrap(level);
        Random random = new Random();
        long chunkSeed = chunkSeed(org.kylebeep.legacyconnector.core.worldgen.DimensionSeed.of(level, world::getSeed), chunkX, chunkZ);
        if (mode(g) == LegacyConfig.DeepMode.SHIFTED) World.mcc$enterShiftedPass(shift);
        else World.mcc$enterDeepPass(shift);
        try {
            org.kylebeep.legacyconnector.core.worldgen.OreSpread.running(unspread(g), () -> run(g, random, chunkSeed, level, chunkX, chunkZ, world));
        } finally {
            World.mcc$leaveDeepPass();
        }
        return true;
    }

    /**
     * The catch-all deep pass: generators without a deep feature in the loaded data (all of them in a mod dimension),
     * legacy y=0 at the dimension's bottom.
     */
    static void runUncovered(WorldGenLevel level, World world, int chunkX, int chunkZ, long chunkSeed, boolean modDimension) {
        int bottom = level.getMinBuildHeight();
        if (bottom >= 0 || !LegacyConfig.deepLayerEnabled()) return;
        List<Generator> gens = generators();
        Random random = new Random();
        for (Generator g : gens) {
            if (!modDimension && FEATURED.contains(g.id) || !runs(g)) continue;
            // a mod dimension's world is not a generation region: its shifted pass cannot tell ores from other writes, so it stays split
            boolean shifted = !modDimension && mode(g) == LegacyConfig.DeepMode.SHIFTED;
            boolean unspread = unspread(g);
            int passes = shifted && !unspread ? org.kylebeep.legacyconnector.core.worldgen.OreSpread.deepPasses(bottom) : 1;
            for (int k = 0; k < passes; k++) {
                int shift = bottom + (shifted ? k * org.kylebeep.legacyconnector.core.worldgen.OreSpread.step() : 0);
                if (shifted) World.mcc$enterShiftedPass(shift);
                else World.mcc$enterDeepPass(shift);
                try {
                    org.kylebeep.legacyconnector.core.worldgen.OreSpread.running(unspread, () -> run(g, random, chunkSeed, level, chunkX, chunkZ, world));
                } finally {
                    World.mcc$leaveDeepPass();
                }
            }
        }
    }

    /** One generator's deep pass with the seeding the catch-all used (FML's chunk seed ^ {@link #DEEP_SEED}). */
    private static void run(Generator g, Random random, long chunkSeed, WorldGenLevel level, int chunkX, int chunkZ, World world) {
        // the shifted pass is the mod's own run (its seed), moved down; the split pass is a second, independent run
        long own = WorldGenBridge.seed(chunkSeed, g.generator);
        random.setSeed(World.mcc$inShiftedPass() ? own : own ^ DEEP_SEED);
        World.mcc$takeDeepStructure();
        World.mcc$takeDeepKept();
        boolean stopped = false;
        STOPPABLE.set(g);
        try {
            // in the line of the normal pass: the chunk nearest a player first, a picture of far land last
            LegacyModLocks.generation(g.lock, level.getLevel(), chunkX, chunkZ, () -> org.kylebeep.legacyconnector.core.worldgen.StoppedRun.generating(g.generator,
                    () -> world.mcc$reading(() -> world.mcc$building(g.className(), () -> g.generator.generate(random, chunkX, chunkZ, world, WorldGenBridge.providerFor(world), world.getChunkProvider())))));
        } catch (org.kylebeep.legacyconnector.core.worldgen.StoppedRun stop) {
            if (!stop.ends(g)) throw stop;
            stopped = true;
        } catch (RuntimeException | LinkageError ex) {
            if (FAILED.add(g.className())) {
                org.kylebeep.legacyconnector.core.SafeLog.warn(LOG, "Legacy world generator {} failed in the deep layer (it keeps running above y=0): {}", g.className(), ex.toString());
            }
        } finally {
            STOPPABLE.remove();
            Boolean kept = World.mcc$takeDeepKept();
            boolean structure = World.mcc$takeDeepStructure();
            // one with veins that had none in this chunk is no builder of structures only
            boolean builder = stopped ? learnStopped(g.className(), kept) : (kept != null || !structure || !veins(g)) && learn(g.className(), kept, structure);
            if (builder) {
                LOG.info("Legacy world generator {} builds structures with tile entities: its deep layer pass stops (the deep layer keeps ores only)", g.className());
            }
        }
    }

    /** FML's per-chunk seed ({@code GameRegistry.generateWorld}). */
    static long chunkSeed(long worldSeed, int chunkX, int chunkZ) {
        Random fmlRandom = new Random(worldSeed);
        long xSeed = fmlRandom.nextLong() >> 2 + 1L;
        long zSeed = fmlRandom.nextLong() >> 2 + 1L;
        return (xSeed * chunkX + zSeed * chunkZ) ^ worldSeed;
    }

    // ------------------------------------------------------------------ ids

    private static String namespace() {
        String modId = null;
        try {
            var active = org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710.active();
            if (active != null) modId = active.getModId();
        } catch (RuntimeException | LinkageError ignored) {
            // no active mod: the layer's own namespace
        }
        String ns = modId == null ? "" : sanitize(modId, false);
        return ns.isEmpty() ? "legacyconnector" : ns;
    }

    private static String path(String className) {
        String p = sanitize(className, true);
        return p.isEmpty() ? "generator" : p;
    }

    private static String sanitize(String s, boolean path) {
        StringBuilder b = new StringBuilder(s.length());
        for (char c : s.toLowerCase(Locale.ROOT).toCharArray()) {
            boolean ok = c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_' || c == '-' || c == '.';
            b.append(ok ? c : '_');
        }
        return b.toString();
    }

    /** A second instance of the same generator class (or a case clash) gets a numbered id. */
    private static String uniqueId(String id) {
        if (!BY_ID.containsKey(id)) return id;
        for (int i = 2; ; i++) if (!BY_ID.containsKey(id + "_" + i)) return id + "_" + i;
    }
}
