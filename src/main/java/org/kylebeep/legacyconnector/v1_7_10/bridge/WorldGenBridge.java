package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_7_10.cpw.mods.fml.common.IWorldGenerator;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.level.WorldGenLevel;
import org.kylebeep.legacyconnector.core.worldgen.LegacyWorldGenFeature;

/**
 * Runs 1.7.10 IWorldGenerators with the exact per-chunk seeding FML used, so generation is reproducible. In ordinary dimensions each
 * generator is a placed feature of its own ({@link org.kylebeep.legacyconnector.core.worldgen.LegacyGenerators}, which calls
 * {@link #generateOne}); the catch-all feature posts the populate terrain events and runs only the generators without a feature of
 * their own. Mod dimensions with a legacy chunk provider run them all from {@link #decorateModDimension}.
 */
public final class WorldGenBridge {
    private record Entry(IWorldGenerator generator, int weight, java.util.concurrent.locks.ReentrantLock lock, String modId) {}

    private static final List<Entry> GENERATORS = new ArrayList<>();
    private static boolean hooked;

    private WorldGenBridge() {}

    /**
     * FML's {@code registerWorldGenerator}: its generators are a set with a weight map, so registering a generator again only changes
     * its weight. Listing it twice ran it twice per chunk and put its placed feature twice into every biome's feature list, which is a
     * feature order cycle: vanilla's feature indexer fails (Biolith falls back to its slow resilient indexer for every dimension; in All
     * the Mods 10 with ChromatiCraft, which registers DataTowerGenerator twice, 858 of its 1412 dropped edges and most of the 18 s it
     * spent before the levels were created).
     */
    public static synchronized void register(IWorldGenerator generator, int weight) {
        for (int i = 0; i < GENERATORS.size(); i++) {
            Entry known = GENERATORS.get(i);
            if (known.generator != generator) continue;
            if (known.weight != weight) {
                GENERATORS.set(i, new Entry(generator, weight, known.lock, known.modId));
                GENERATORS.sort(Comparator.comparingInt(Entry::weight));
                lines = null;
            }
            return;
        }
        GENERATORS.add(new Entry(generator, weight, org.kylebeep.legacyconnector.core.LegacyModLocks.of(generator), modIdOf(generator)));
        DeepLayer1710.register(generator, weight, org.kylebeep.legacyconnector.core.LegacyModLocks.of(generator)); // deep layer feature
        GENERATORS.sort(Comparator.comparingInt(Entry::weight));
        lines = null;
        hook();
    }

    /** Runs per chunk from now on (also with no generators: the terrain events still go out). */
    static synchronized void hook() {
        if (!hooked) {
            hooked = true;
            LegacyWorldGenFeature.addDecorator((level, chunkX, chunkZ, seed) -> decorate(level, chunkX, chunkZ, DUMMY, false));
            org.kylebeep.legacyconnector.core.worldgen.DeniedKinds.addSource(TerrainEvents1710.KINDS);
            // the 1.7.10 world reports every write to InPlaceStructureGuard: what the generators build becomes locatable
            org.kylebeep.legacyconnector.core.worldgen.LegacyGenerators.addObservableSource(WorldGenBridge::features);
            // the structure classes inside those generators are structures of their own (/locate tells them apart, /place builds them)
            StructureClasses1710.register();
            org.kylebeep.legacyconnector.core.worldgen.LegacyGeneratorStructures.addNaturalBlocks(WorldGenBridge::naturalLegacyBlock);
        }
    }

    /**
     * Legacy blocks that terrain, trees and plants are made of (they do not make a generator's build a structure): logs, leaves,
     * plants, vines, fluids, and the natural materials (ground, sand, snow, ice, gourds, cacti, coral).
     */
    private static boolean naturalLegacyBlock(net.minecraft.world.level.block.state.BlockState state) {
        if (!(state.getBlock() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter a)) return false;
        if (!(a.legacy() instanceof legacyconnector.v1_7_10.net.minecraft.block.Block b)) return false;
        if (b instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockLog || b instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockLeavesBase
                || b instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockBush || b instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockVine
                || b instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockLiquid || b instanceof legacyconnector.v1_7_10.net.minecraftforge.fluids.IFluidBlock
                || b instanceof legacyconnector.v1_7_10.net.minecraftforge.common.IPlantable) {
            return true;
        }
        legacyconnector.v1_7_10.net.minecraft.block.material.Material m = b.getMaterial();
        return m == legacyconnector.v1_7_10.net.minecraft.block.material.Material.leaves || m == legacyconnector.v1_7_10.net.minecraft.block.material.Material.plants
                || m == legacyconnector.v1_7_10.net.minecraft.block.material.Material.vine || m == legacyconnector.v1_7_10.net.minecraft.block.material.Material.grass
                || m == legacyconnector.v1_7_10.net.minecraft.block.material.Material.ground || m == legacyconnector.v1_7_10.net.minecraft.block.material.Material.sand
                || m == legacyconnector.v1_7_10.net.minecraft.block.material.Material.snow || m == legacyconnector.v1_7_10.net.minecraft.block.material.Material.ice
                || m == legacyconnector.v1_7_10.net.minecraft.block.material.Material.packedIce || m == legacyconnector.v1_7_10.net.minecraft.block.material.Material.gourd
                || m == legacyconnector.v1_7_10.net.minecraft.block.material.Material.cactus || m == legacyconnector.v1_7_10.net.minecraft.block.material.Material.coral
                || m == legacyconnector.v1_7_10.net.minecraft.block.material.Material.water || m == legacyconnector.v1_7_10.net.minecraft.block.material.Material.lava;
    }

    /** The generators in FML's order (weight, then registration: the sort is stable), each run as a feature of its own. */
    private static List<org.kylebeep.legacyconnector.core.worldgen.LegacyGenerators.Generator> features() {
        List<org.kylebeep.legacyconnector.core.worldgen.LegacyGenerators.Generator> out = new ArrayList<>();
        synchronized (WorldGenBridge.class) {
            for (Entry e : GENERATORS) {
                out.add(new org.kylebeep.legacyconnector.core.worldgen.LegacyGenerators.Generator(e.generator, e.modId,
                        (level, chunkX, chunkZ) -> generateOne(level, chunkX, chunkZ, e)));
            }
        }
        return out;
    }

    /**
     * Runs one generator for one chunk of an ordinary dimension, as {@link #decorate} would: FML's chunk seed and the mod's lock. Its
     * deep-layer pass is a placed feature of its own ({@link DeepLayer1710}). Throws what the generator throws (the feature logs it).
     */
    private static void generateOne(WorldGenLevel level, int chunkX, int chunkZ, Entry e) {
        World world = World.mcc$wrap(level);
        long chunkSeed = chunkSeed(org.kylebeep.legacyconnector.core.worldgen.DimensionSeed.of(level, world::getSeed), chunkX, chunkZ);
        Random fmlRandom = new Random(seed(chunkSeed, e.generator));
        // ---- InPlaceStructureGuard: a call that builds into a modern structure is undone (see the class)
        World.mcc$setOreMode(oreMode(level, e));
        try {
            org.kylebeep.legacyconnector.core.worldgen.OreSpread.running(DeepLayer1710.unspread(e.generator), () ->
                    org.kylebeep.legacyconnector.core.worldgen.InPlaceStructureGuard.run(level, e.generator,
                    () -> org.kylebeep.legacyconnector.core.LegacyModLocks.generation(e.lock, level.getLevel(), chunkX, chunkZ,
                            () -> org.kylebeep.legacyconnector.core.worldgen.InPlaceStructureGuard.generating(e.generator, () -> world.mcc$reading(() -> world.mcc$building(org.kylebeep.legacyconnector.core.worldgen.OwnedGenerator.classOf(e.generator).getName(), once(level, e, world, () -> e.generator.generate(fmlRandom, chunkX, chunkZ, world, GeneratorProviders1710.forLevel(level, DUMMY), world.getChunkProvider()))))))));
        } finally {
            World.mcc$setOreSplit(false);
        }
    }

    /** Whether the generator's deep layer runs here, so its ores in legacy y 0-63 are shared with it (World.mcc$splitDrops). */
    /** 0: the generator has no deep layer here (or it does not run, or is not known to keep ores), 1: split by cell, 2: shifted (its ores come from the shifted pass, the normal pass refuses them). */
    private static int oreMode(WorldGenLevel level, Entry e) {
        if (org.kylebeep.legacyconnector.core.worldgen.LegacyGenerators.noDeepPass()) return 0;
        return switch (DeepLayer1710.shared(e.generator, level.getMinBuildHeight())) {
            case OFF -> 0;
            case SPLIT -> 1;
            case SHIFTED -> 2;
            case ONE -> 0;
        };
    }

    /** The generator's only call for the chunk, whose veins move by themselves ({@link org.kylebeep.legacyconnector.core.worldgen.OneCall}), where the setting asks for it. */
    private static Runnable once(WorldGenLevel level, Entry e, World world, Runnable generate) {
        boolean one = level.getMinBuildHeight() < 0 && !org.kylebeep.legacyconnector.core.worldgen.LegacyGenerators.noDeepPass()
                && DeepLayer1710.mode(e.generator) == org.kylebeep.legacyconnector.core.LegacyConfig.DeepMode.ONE;
        return one ? () -> world.mcc$oneCall(org.kylebeep.legacyconnector.core.worldgen.OwnedGenerator.classOf(e.generator).getName(), generate) : generate;
    }

    /** The place of each generator of a mod for 1.5.2 or older among those, for all but the first; null: to be counted again. */
    private static volatile java.util.Map<IWorldGenerator, Integer> lines;

    /**
     * The seed a generator starts a chunk with. From 1.6.4 on FML set the chunk's seed again before each generator. Up to 1.5.2 (and in ModLoader) it set it
     * once: the first generator drew the same numbers as here, and every other one went on where the one before it had stopped. Started alike, the
     * ores of two mods, or two ores of one mod, come to lie in the same places, where the second finds no stone left. Where the one before stopped is
     * not known here (each runs in a step of its own), so each further one gets a line of numbers of its own.
     */
    static long seed(long chunkSeed, IWorldGenerator generator) {
        var known = lines;
        if (known == null) {
            synchronized (WorldGenBridge.class) {
                known = new java.util.IdentityHashMap<>();
                int old = 0;
                for (Entry e : GENERATORS) {
                    if (!legacyconnector.v1_6_4.net.minecraft.util.Ids.before16(org.kylebeep.legacyconnector.core.worldgen.OwnedGenerator.classOf(e.generator))) continue;
                    if (old > 0) known.put(e.generator, old);
                    old++;
                }
                lines = known;
            }
        }
        Integer line = known.get(generator);
        return line == null ? chunkSeed : new Random(chunkSeed + line * 0x9E3779B97F4A7C15L).nextLong();
    }

    /** FML's per-chunk seed ({@code GameRegistry.generateWorld}); what a generator starts from: {@link #seed}. */
    private static long chunkSeed(long worldSeed, int chunkX, int chunkZ) {
        Random fmlRandom = new Random(worldSeed);
        long xSeed = fmlRandom.nextLong() >> 2 + 1L;
        long zSeed = fmlRandom.nextLong() >> 2 + 1L;
        return (xSeed * chunkX + zSeed * chunkZ) ^ worldSeed;
    }

    /** The legacy mod that registered a generator (the active mod), else the mod whose jar (module) the generator's class is in. */
    private static String modIdOf(IWorldGenerator generator) {
        try {
            var loader = legacyconnector.v1_7_10.cpw.mods.fml.common.Loader.instance();
            var active = loader.activeModContainer();
            if (active != null && active.getModId() != null) return active.getModId();
            Class<?> type = generator.getClass();
            for (var c : loader.getActiveModList()) {
                Object mod = c.getMod();
                if (mod == null) continue;
                Class<?> modType = mod.getClass();
                if (type.getModule().isNamed() ? modType.getModule() == type.getModule() : modType.getClassLoader() == type.getClassLoader()) return c.getModId();
            }
        } catch (RuntimeException | LinkageError ignored) {
            // no id: the feature gets the layer's namespace
        }
        return null;
    }

    /**
     * Runs the generators in a chunk of a mod dimension. 1.7.10 ran them from {@code Chunk.populateChunk} right after the
     * dimension's own {@code IChunkProvider.populate}, in every dimension (generators check the dimension id themselves:
     * Thaumcraft builds the Outer Lands maze this way); the modern biome feature that runs them elsewhere is not part of a
     * mod dimension's decoration, so its chunk generator calls this. A failing generator is logged (throttled) and skipped.
     */
    public static void decorateModDimension(WorldGenLevel level, int chunkX, int chunkZ, IChunkProvider chunkGenerator) {
        decorate(level, chunkX, chunkZ, chunkGenerator == null ? DUMMY : chunkGenerator, true);
    }

    private static void decorate(WorldGenLevel level, int chunkX, int chunkZ, IChunkProvider chunkGenerator, boolean modDimension) {
        List<Entry> gens;
        synchronized (WorldGenBridge.class) {
            gens = List.copyOf(GENERATORS);
        }
        // in ordinary dimensions the generators with a placed feature of their own run from it (after this one, in legacy order)
        if (!modDimension) gens = gens.stream().filter(e -> !org.kylebeep.legacyconnector.core.worldgen.LegacyGenerators.covered(level, e.generator)).toList();
        World world = World.mcc$wrap(level);
        try {
            EventBridge1710.earlyLoad(level, chunkX, chunkZ);
        } catch (RuntimeException | LinkageError ex) {
            org.kylebeep.legacyconnector.core.worldgen.GenerationFailures.report(LOG, "1.7.10 chunk load events", null, "chunk " + chunkX + "," + chunkZ, ex);
        }
        Random fmlRandom = new Random();
        long chunkSeed = chunkSeed(org.kylebeep.legacyconnector.core.worldgen.DimensionSeed.of(level, world::getSeed), chunkX, chunkZ);
        // FML's generateWorld passed the world's own chunk provider (ChunkProviderServer) as the last argument: generators call
        // chunkExists/loadChunk on it and dereference the chunk (Mystcraft's MystWorldGenerator profiles the neighbours this way)
        IChunkProvider chunkProvider = world.getChunkProvider();
        // a chunk the old game populated gets the deep layer only
        boolean old = !modDimension && org.kylebeep.legacyconnector.core.worldgen.RegionChunks.populatedBefore(level);
        if (old) gens = List.of();
        // the chunk provider's populate came first in 1.7.10, with its terrain events; their provider was the world's own
        // (ChunkProviderServer handed itself down), which handlers ask for the chunk
        // (1.7.10's ChunkProviderFlat.populate posted none, only the biome's decorator did where the world decorates)
        if (!modDimension && !old && !org.kylebeep.legacyconnector.core.worldgen.FlatWorldGenerators.undecorated(level))
            org.kylebeep.legacyconnector.core.worldgen.InPlaceStructureGuard.run(level, "populate events",
                () -> TerrainEvents1710.populate(level, world, chunkX, chunkZ, chunkProvider));
        // 1.7.10 decorated one chunk at a time on the server thread, and generators keep their state in plain fields and
        // HashMaps (CustomOreGen's per-world caches and geometry buffers): a mod's generators run on one thread at a time.
        IChunkProvider ordinary = modDimension ? chunkGenerator : GeneratorProviders1710.forLevel(level, DUMMY);
        for (Entry e : gens) {
            fmlRandom.setSeed(seed(chunkSeed, e.generator));
            IChunkProvider provider = modDimension ? chunkGenerator : ordinary;
            var audit = org.kylebeep.legacyconnector.core.worldgen.GenAudit.begin(e.modId(), e.generator, org.kylebeep.legacyconnector.core.worldgen.GenAudit.dimensionOf(level));
            try {
                Runnable call = () -> org.kylebeep.legacyconnector.core.LegacyModLocks.generation(e.lock, level.getLevel(), chunkX, chunkZ,
                        () -> org.kylebeep.legacyconnector.core.worldgen.InPlaceStructureGuard.generating(e.generator, () -> world.mcc$reading(() -> world.mcc$building(org.kylebeep.legacyconnector.core.worldgen.OwnedGenerator.classOf(e.generator).getName(), modDimension ? () -> e.generator.generate(fmlRandom, chunkX, chunkZ, world, provider, chunkProvider)
                                : once(level, e, world, () -> e.generator.generate(fmlRandom, chunkX, chunkZ, world, provider, chunkProvider))))));
                if (modDimension) {
                    var buildings = org.kylebeep.legacyconnector.core.worldgen.LegacyDimensionStructures.begin(level, e.generator); // for /locate
                    try {
                        call.run();
                    } finally {
                        org.kylebeep.legacyconnector.core.worldgen.LegacyDimensionStructures.end(buildings);
                    }
                } else {
                    World.mcc$setOreMode(oreMode(level, e));
                    try {
                        // its deep pass (DeepLayer1710.runUncovered) is told the same
                        org.kylebeep.legacyconnector.core.worldgen.OreSpread.running(DeepLayer1710.unspread(e.generator), () ->
                                org.kylebeep.legacyconnector.core.worldgen.InPlaceStructureGuard.run(level, e.generator, call)); // InPlaceStructureGuard
                    } finally {
                        World.mcc$setOreSplit(false);
                    }
                }
            } catch (RuntimeException | LinkageError ex) {
                org.kylebeep.legacyconnector.core.worldgen.GenerationFailures.report(LOG, "1.7.10 world generator", e.generator,
                        "chunk " + chunkX + "," + chunkZ + " of " + level.getLevel().dimension().location(), ex);
            } finally {
                org.kylebeep.legacyconnector.core.worldgen.GenAudit.end(audit);
            }
        }
        // ---- deep layer (DeepLayer1710): each generator's deep pass is a placed feature of its own; this runs the rest
        DeepLayer1710.runUncovered(level, world, chunkX, chunkZ, chunkSeed, modDimension);
    }

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/WorldGen");

    private static final IChunkProvider DUMMY = new IChunkProvider() {
        @Override
        public boolean chunkExists(int x, int z) {
            return true;
        }

        @Override
        public String makeString() {
            return "LegacyConnectorChunkProvider";
        }

        @Override
        public int getLoadedChunkCount() {
            return 0;
        }
    };

    /** The placeholder chunk provider legacy generators get (deep layer, DeepLayer1710). */
    static IChunkProvider dummyProvider() {
        return DUMMY;
    }

    /** The generator argument of a legacy generator run in {@code world} (see {@link GeneratorProviders1710}). */
    static IChunkProvider providerFor(World world) {
        return world != null && world.mcc$level() instanceof WorldGenLevel level ? GeneratorProviders1710.forLevel(level, DUMMY) : DUMMY;
    }

    static List<IWorldGenerator> generators() {
        List<IWorldGenerator> out = new ArrayList<>();
        for (Entry e : GENERATORS) out.add(e.generator);
        return out;
    }
}
