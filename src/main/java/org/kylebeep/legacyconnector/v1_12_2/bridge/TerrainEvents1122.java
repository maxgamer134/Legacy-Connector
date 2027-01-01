package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Biomes;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.biome.Biome;
import legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeForest;
import legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeJungle;
import legacyconnector.v1_12_2.net.minecraft.world.biome.BiomePlains;
import legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeSavanna;
import legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeTaiga;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.ChunkPrimer;
import legacyconnector.v1_12_2.net.minecraft.world.gen.IChunkGenerator;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.ChunkGeneratorEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.DecorateBiomeEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.OreGenEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.PopulateChunkEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.TerrainGen;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraft.world.level.WorldGenLevel;
import org.kylebeep.legacyconnector.core.worldgen.DeniedKinds;

/**
 * The terrain events 1.12.2 posted while it populated a chunk, before the mods' world generators ran: populate Pre, the biome
 * decorator's decorate Pre, ore Pre and Post (around vanilla's ores), one Decorate per kind of decoration (terrain bus), decorate Post,
 * populate Post. The modern generator makes the vanilla features, so only the events go out; mods generate from them (ores on ore Post,
 * flowers on Decorate FLOWERS, structures on populate Post). A DENY result takes the modern feature of that kind away ({@link DeniedKinds}), and a chunk's animals
 * ({@link org.kylebeep.legacyconnector.core.worldgen.RefusedAnimals}). Nothing is built when no
 * handler listens.
 */
public final class TerrainEvents1122 {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/WorldGen");

    private TerrainEvents1122() {}

    /**
     * Runs a legacy chunk event post with each handler under its mod's lock, the one that mod's world generators hold: 1.12.2/1.7.10 posted
     * chunk load/unload/populate events and ran generators on the one server thread, so mods keep plain (unsynchronised) sets and fields
     * shared between them, while here generation runs on the worldgen thread.
     */
    public static void exclusive(Runnable post) {
        org.kylebeep.legacyconnector.core.event.ReflectiveEventBus.withModLocks(post);
    }

    public static boolean wanted() {
        var bus = MinecraftForge.EVENT_BUS;
        var ores = MinecraftForge.ORE_GEN_BUS;
        return bus.mcc$hasListeners(PopulateChunkEvent.Pre.class) || bus.mcc$hasListeners(PopulateChunkEvent.Post.class)
                || bus.mcc$hasListeners(PopulateChunkEvent.class) || bus.mcc$hasListeners(DecorateBiomeEvent.Pre.class)
                || bus.mcc$hasListeners(DecorateBiomeEvent.Post.class) || bus.mcc$hasListeners(DecorateBiomeEvent.class)
                || MinecraftForge.TERRAIN_GEN_BUS.mcc$hasListeners(DecorateBiomeEvent.Decorate.class)
                || MinecraftForge.TERRAIN_GEN_BUS.mcc$hasListeners(DecorateBiomeEvent.class)
                || MinecraftForge.TERRAIN_GEN_BUS.mcc$hasListeners(PopulateChunkEvent.Populate.class)
                || MinecraftForge.TERRAIN_GEN_BUS.mcc$hasListeners(PopulateChunkEvent.class)
                || ores.mcc$hasListeners(OreGenEvent.Pre.class) || ores.mcc$hasListeners(OreGenEvent.Post.class) || ores.mcc$hasListeners(OreGenEvent.class);
    }

    /**
     * Posts the population events of a chunk, with vanilla's populate seed. A failing handler is logged (throttled).
     *
     * @param decorate false in a chunk of a mod biome, whose own decorator posts the decoration and ore events
     */
    public static void populate(World world, long seed, int chunkX, int chunkZ, IChunkGenerator generator, boolean decorate) {
        if (!wanted()) return;
        Random rand = populateRandom(seed, chunkX, chunkZ);
        BlockPos corner = new BlockPos(chunkX << 4, 0, chunkZ << 4);
        var level = world.mcc$levelObject();
        boolean end = level != null && level.dimension() == net.minecraft.world.level.Level.END;
        boolean nether = level != null && level.dimension() == net.minecraft.world.level.Level.NETHER;
        exclusive(() -> {
            try {
                if (nether) {
                    nether(world, rand, chunkX, chunkZ, generator);
                    return;
                }
                if (end) {
                    end(world, rand, chunkX, chunkZ, generator, decorate);
                    return;
                }
                if (world.mcc$access() instanceof WorldGenLevel g && org.kylebeep.legacyconnector.core.worldgen.FlatWorldGenerators.undecorated(g)) {
                    // ChunkGeneratorFlat.populate posted these two; the rest came from the biome's decorator, which does not run
                    MinecraftForge.EVENT_BUS.post(new PopulateChunkEvent.Pre(generator, world, rand, chunkX, chunkZ, false));
                    MinecraftForge.EVENT_BUS.post(new PopulateChunkEvent.Post(generator, world, rand, chunkX, chunkZ, false));
                    return;
                }
                overworld(world, rand, chunkX, chunkZ, generator, world.getBiome(corner.add(16, 0, 16)), decorate,
                        event -> world.mcc$access() instanceof WorldGenLevel g && DeniedKinds.asked(KINDS, g, chunkX, chunkZ, event));
            } catch (RuntimeException | LinkageError e) {
                org.kylebeep.legacyconnector.core.worldgen.GenerationFailures.report(LOG, "1.12.2 terrain event handler", null, "chunk " + chunkX + "," + chunkZ, e);
            }
        });
    }

    /** Vanilla's populate seed. */
    private static Random populateRandom(long seed, int chunkX, int chunkZ) {
        Random rand = new Random(seed);
        long a = rand.nextLong() / 2L * 2L + 1L;
        long b = rand.nextLong() / 2L * 2L + 1L;
        rand.setSeed(chunkX * a + chunkZ * b ^ seed);
        return rand;
    }

    /** The kinds a mod can deny, asked when their modern feature is about to be placed. */
    static final DeniedKinds.Source KINDS = new DeniedKinds.Source() {
        @Override
        public boolean listens() {
            return populating() || decorating();
        }

        private boolean populating() {
            return MinecraftForge.TERRAIN_GEN_BUS.mcc$hasListeners(PopulateChunkEvent.Populate.class)
                    || MinecraftForge.TERRAIN_GEN_BUS.mcc$hasListeners(PopulateChunkEvent.class);
        }

        private boolean decorating() {
            return MinecraftForge.TERRAIN_GEN_BUS.mcc$hasListeners(DecorateBiomeEvent.Decorate.class)
                    || MinecraftForge.TERRAIN_GEN_BUS.mcc$hasListeners(DecorateBiomeEvent.class);
        }

        @Override
        public Object event(WorldGenLevel level, int chunkX, int chunkZ, DeniedKinds.Kind kind) {
            Object populate = switch (kind) {
                case DUNGEON -> PopulateChunkEvent.Populate.EventType.DUNGEON;
                case ICE -> PopulateChunkEvent.Populate.EventType.ICE;
                case LAVA_LAKE -> PopulateChunkEvent.Populate.EventType.LAVA;
                default -> null;
            };
            if (populate != null) return populating() ? populate : null;
            // the decorator of a legacy biome asks for its own kinds
            if (!decorating() || LegacyBiomes1122.isLegacyChunk(level, chunkX, chunkZ)) return null;
            return switch (kind) {
                case SPRING_WATER -> DecorateBiomeEvent.Decorate.EventType.LAKE_WATER;
                case SPRING_LAVA -> DecorateBiomeEvent.Decorate.EventType.LAKE_LAVA;
                case ROCK -> DecorateBiomeEvent.Decorate.EventType.ROCK;
                case ICE_SPIKES -> DecorateBiomeEvent.Decorate.EventType.ICE;
                case DESERT_WELL -> DecorateBiomeEvent.Decorate.EventType.DESERT_WELL;
                case FOSSIL -> DecorateBiomeEvent.Decorate.EventType.FOSSIL;
                case GRAVEL -> DecorateBiomeEvent.Decorate.EventType.SAND_PASS2;
                case SAND -> DecorateBiomeEvent.Decorate.EventType.SAND;
                case CLAY -> DecorateBiomeEvent.Decorate.EventType.CLAY;
                case TREE -> DecorateBiomeEvent.Decorate.EventType.TREE;
                case BIG_SHROOM -> DecorateBiomeEvent.Decorate.EventType.BIG_SHROOM;
                case FLOWERS -> DecorateBiomeEvent.Decorate.EventType.FLOWERS;
                case GRASS -> DecorateBiomeEvent.Decorate.EventType.GRASS;
                case DEAD_BUSH -> DecorateBiomeEvent.Decorate.EventType.DEAD_BUSH;
                case LILYPAD -> DecorateBiomeEvent.Decorate.EventType.LILYPAD;
                case SHROOM -> DecorateBiomeEvent.Decorate.EventType.SHROOM;
                case REED -> DecorateBiomeEvent.Decorate.EventType.REED;
                case PUMPKIN -> DecorateBiomeEvent.Decorate.EventType.PUMPKIN;
                case CACTUS -> DecorateBiomeEvent.Decorate.EventType.CACTUS;
                case DUNGEON, ICE, LAVA_LAKE -> null;
            };
        }

        @Override
        public boolean denies(WorldGenLevel level, int chunkX, int chunkZ, Object event) {
            boolean[] denied = new boolean[1];
            try (var step = WorldBridge1122.generation(level)) {
                World world = step.world();
                try {
                    WorldEvents1122.earlyLoad(level, chunkX, chunkZ); // handlers saw a loaded chunk (once per chunk, whoever comes first)
                } catch (RuntimeException | LinkageError e) { // the kind still goes out, as in the population pass
                    org.kylebeep.legacyconnector.core.worldgen.GenerationFailures.report(LOG, "1.12.2 chunk load events", null,
                            "chunk " + chunkX + "," + chunkZ, e);
                }
                legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk.mcc$beginPopulating(chunkX, chunkZ);
                try {
                    Random rand = populateRandom(org.kylebeep.legacyconnector.core.worldgen.DimensionSeed.of(level, world::getSeed), chunkX, chunkZ);
                    // decoration kinds each draw their own numbers: handlers that build something would put all of it at one spot otherwise
                    if (event instanceof DecorateBiomeEvent.Decorate.EventType type) rand.setSeed(rand.nextLong() + type.ordinal() * 0x9E3779B97F4A7C15L);
                    exclusive(() -> denied[0] = event instanceof PopulateChunkEvent.Populate.EventType populate
                            ? !TerrainGen.populate(GeneratorProviders1122.forWorld(world, null), world, rand, chunkX, chunkZ, false, populate)
                            : !TerrainGen.decorate(world, rand, new ChunkPos(chunkX, chunkZ), (DecorateBiomeEvent.Decorate.EventType) event));
                } finally {
                    legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk.mcc$endPopulating();
                }
            }
            return denied[0];
        }
    };

    private static final DecorateBiomeEvent.Decorate.EventType[] DECORATIONS = {
        DecorateBiomeEvent.Decorate.EventType.SAND, DecorateBiomeEvent.Decorate.EventType.CLAY, DecorateBiomeEvent.Decorate.EventType.SAND_PASS2,
        DecorateBiomeEvent.Decorate.EventType.TREE, DecorateBiomeEvent.Decorate.EventType.BIG_SHROOM, DecorateBiomeEvent.Decorate.EventType.FLOWERS,
        DecorateBiomeEvent.Decorate.EventType.GRASS, DecorateBiomeEvent.Decorate.EventType.DEAD_BUSH, DecorateBiomeEvent.Decorate.EventType.LILYPAD,
        DecorateBiomeEvent.Decorate.EventType.SHROOM, DecorateBiomeEvent.Decorate.EventType.REED, DecorateBiomeEvent.Decorate.EventType.PUMPKIN,
        DecorateBiomeEvent.Decorate.EventType.CACTUS, DecorateBiomeEvent.Decorate.EventType.LAKE_WATER, DecorateBiomeEvent.Decorate.EventType.LAKE_LAVA};

    /**
     * What {@code ChunkGeneratorOverworld.populate} and the biome decorator it runs posted, with 1.12.2's default generator settings: a water lake was
     * asked for in one of four chunks and never in a desert, a lava lake in one of eight. The decorator gave no placement position. Ice spikes, rocks,
     * wells and fossils were asked for in their own biomes only; a kind in {@code asked} already went out with its modern feature.
     * The kinds a biome's own class asked for once more ({@link #before}, {@link #roof}, a jungle's melon and vines) went out besides the decorator's.
     */
    static void overworld(World world, Random rand, int chunkX, int chunkZ, IChunkGenerator generator, Biome biome, boolean decorate,
            java.util.function.Predicate<Object> asked) {
        MinecraftForge.EVENT_BUS.post(new PopulateChunkEvent.Pre(generator, world, rand, chunkX, chunkZ, false));
        if (biome != Biomes.DESERT && biome != Biomes.DESERT_HILLS && rand.nextInt(4) == 0) {
            TerrainGen.populate(generator, world, rand, chunkX, chunkZ, false, PopulateChunkEvent.Populate.EventType.LAKE);
        }
        if (rand.nextInt(8) == 0 && !asked.test(PopulateChunkEvent.Populate.EventType.LAVA)) TerrainGen.populate(generator, world, rand, chunkX, chunkZ, false, PopulateChunkEvent.Populate.EventType.LAVA);
        if (!asked.test(PopulateChunkEvent.Populate.EventType.DUNGEON)) TerrainGen.populate(generator, world, rand, chunkX, chunkZ, false, PopulateChunkEvent.Populate.EventType.DUNGEON);
        if (decorate) decoration(world, rand, chunkX, chunkZ, biome, asked);
        if (!TerrainGen.populate(generator, world, rand, chunkX, chunkZ, false, PopulateChunkEvent.Populate.EventType.ANIMALS))
            org.kylebeep.legacyconnector.core.worldgen.RefusedAnimals.refuse(world.mcc$access(), chunkX, chunkZ);
        if (!asked.test(PopulateChunkEvent.Populate.EventType.ICE)) TerrainGen.populate(generator, world, rand, chunkX, chunkZ, false, PopulateChunkEvent.Populate.EventType.ICE);
        MinecraftForge.EVENT_BUS.post(new PopulateChunkEvent.Post(generator, world, rand, chunkX, chunkZ, false));
    }

    /** What the biome's {@code decorate} posted. */
    private static void decoration(World world, Random rand, int chunkX, int chunkZ, Biome biome,
            java.util.function.Predicate<Object> asked) {
        ChunkPos chunk = new ChunkPos(chunkX, chunkZ);
        BlockPos corner = chunk.getBlock(0, 0, 0);
        if (biome == Biomes.MUTATED_ICE_FLATS) decorate(world, rand, chunk, DecorateBiomeEvent.Decorate.EventType.ICE, asked);
        if (biome == Biomes.REDWOOD_TAIGA || biome == Biomes.REDWOOD_TAIGA_HILLS || biome == Biomes.MUTATED_REDWOOD_TAIGA
                || biome == Biomes.MUTATED_REDWOOD_TAIGA_HILLS) decorate(world, rand, chunk, DecorateBiomeEvent.Decorate.EventType.ROCK, asked);
        if (biome == Biomes.ROOFED_FOREST || biome == Biomes.MUTATED_ROOFED_FOREST) roof(world, rand, chunk);
        for (var type : before(biome, corner)) TerrainGen.decorate(world, rand, chunk, type);
        MinecraftForge.EVENT_BUS.post(new DecorateBiomeEvent.Pre(world, rand, chunk));
        ores(world, rand, chunkX, chunkZ);
        for (var type : DECORATIONS) decorate(world, rand, chunk, type, asked);
        MinecraftForge.EVENT_BUS.post(new DecorateBiomeEvent.Post(world, rand, chunk));
        // the emeralds and silverfish of the hills had an ore Pre and Post of their own: a mod that makes ore there had two tries
        if (biome instanceof legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeHills) ores(world, rand, chunkX, chunkZ);
        if (biome instanceof BiomeJungle) { // its melon and its vines
            int x = rand.nextInt(16) + 8, z = rand.nextInt(16) + 8;
            BlockPos at = corner.add(x, rand.nextInt(Math.max(1, world.getHeight(corner.add(x, 0, z)).getY() * 2)), z);
            TerrainGen.decorate(world, rand, chunk, at, DecorateBiomeEvent.Decorate.EventType.PUMPKIN);
            TerrainGen.decorate(world, rand, chunk, DecorateBiomeEvent.Decorate.EventType.GRASS);
        }
        boolean desert = biome == Biomes.DESERT || biome == Biomes.DESERT_HILLS || biome == Biomes.MUTATED_DESERT;
        if (desert) decorate(world, rand, chunk, DecorateBiomeEvent.Decorate.EventType.DESERT_WELL, asked);
        if (desert || biome == Biomes.SWAMPLAND || biome == Biomes.MUTATED_SWAMPLAND) {
            decorate(world, rand, chunk, DecorateBiomeEvent.Decorate.EventType.FOSSIL, asked);
        }
    }

    /** The questions a biome's class asked for its tall plants before its decorator asked for the same kinds again: mods that build on them had two tries there. */
    private static java.util.List<DecorateBiomeEvent.Decorate.EventType> before(Biome biome, BlockPos corner) {
        var flowers = DecorateBiomeEvent.Decorate.EventType.FLOWERS;
        var grass = DecorateBiomeEvent.Decorate.EventType.GRASS;
        if (biome instanceof BiomeForest || biome instanceof BiomeTaiga) return java.util.List.of(flowers);
        if (biome instanceof BiomeSavanna) return java.util.List.of(grass);
        if (!(biome instanceof BiomePlains)) return java.util.List.of();
        boolean sunflowers = biome == Biomes.MUTATED_PLAINS;
        if (BiomePlains.mcc$tulips(corner)) return sunflowers ? java.util.List.of(flowers) : java.util.List.of();
        return sunflowers ? java.util.List.of(grass, flowers) : java.util.List.of(grass);
    }

    /**
     * The roof of the roofed forest ({@code BiomeForest.addMushrooms}), before its decorator: for each of the chunk's sixteen squares a tree was asked for, one
     * time in twenty a big mushroom and the tree only when that was denied. A mod that plants its own trees when asked got sixteen more tries here than elsewhere.
     * The old roof grew between the questions, so few of the later ones found free ground. Here they go out when the modern roof stands: asked before it, every one
     * finds ground, and Forestry got three times the trees of the original.
     */
    private static void roof(World world, Random rand, ChunkPos chunk) {
        BlockPos corner = chunk.getBlock(0, 0, 0);
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 4; j++) {
                int x = i * 4 + 9 + rand.nextInt(3), z = j * 4 + 9 + rand.nextInt(3);
                BlockPos at = world.getHeight(corner.add(x, 0, z));
                if (rand.nextInt(20) == 0 && TerrainGen.decorate(world, rand, chunk, at, DecorateBiomeEvent.Decorate.EventType.BIG_SHROOM)) continue;
                TerrainGen.decorate(world, rand, chunk, at, DecorateBiomeEvent.Decorate.EventType.TREE);
            }
        }
    }

    private static void decorate(World world, Random rand, ChunkPos chunk, DecorateBiomeEvent.Decorate.EventType type,
            java.util.function.Predicate<Object> asked) {
        if (!asked.test(type)) TerrainGen.decorate(world, rand, chunk, type);
    }

    /**
     * The End: populate around the ores. Its own decorator (BiomeEndDecorator) made ores and spikes only and posted no decorate event: a handler that
     * decorates without asking for the dimension built its content into the void there (#307).
     * The decorator of a mod's biome posts the ore events itself ({@code ores} false).
     */
    static void end(World world, Random rand, int chunkX, int chunkZ, IChunkGenerator generator, boolean ores) {
        MinecraftForge.EVENT_BUS.post(new PopulateChunkEvent.Pre(generator, world, rand, chunkX, chunkZ, false));
        if (ores) ores(world, rand, chunkX, chunkZ);
        MinecraftForge.EVENT_BUS.post(new PopulateChunkEvent.Post(generator, world, rand, chunkX, chunkZ, false));
    }

    private static void ores(World world, Random rand, int chunkX, int chunkZ) {
        BlockPos corner = new BlockPos(chunkX << 4, 0, chunkZ << 4);
        MinecraftForge.ORE_GEN_BUS.post(new OreGenEvent.Pre(world, rand, corner));
        MinecraftForge.ORE_GEN_BUS.post(new OreGenEvent.Post(world, rand, corner));
    }

    /**
     * What Forge 1.12.2's {@code ChunkGeneratorHell.populate} posted: populate Post before the decoration, only the kinds it makes itself, and no ore
     * Pre and Post (the Nether's biome decorator did nothing). The quartz event goes out with the modern feature ({@link VanillaOreGate1122}).
     */
    static void nether(World world, Random rand, int chunkX, int chunkZ, IChunkGenerator generator) {
        ChunkPos chunk = new ChunkPos(chunkX, chunkZ);
        MinecraftForge.EVENT_BUS.post(new PopulateChunkEvent.Pre(generator, world, rand, chunkX, chunkZ, false));
        TerrainGen.populate(generator, world, rand, chunkX, chunkZ, false, PopulateChunkEvent.Populate.EventType.NETHER_LAVA);
        TerrainGen.populate(generator, world, rand, chunkX, chunkZ, false, PopulateChunkEvent.Populate.EventType.FIRE);
        TerrainGen.populate(generator, world, rand, chunkX, chunkZ, false, PopulateChunkEvent.Populate.EventType.GLOWSTONE);
        MinecraftForge.EVENT_BUS.post(new PopulateChunkEvent.Post(generator, world, rand, chunkX, chunkZ, false));
        MinecraftForge.EVENT_BUS.post(new DecorateBiomeEvent.Pre(world, rand, chunk));
        TerrainGen.decorate(world, rand, chunk, DecorateBiomeEvent.Decorate.EventType.SHROOM);
        TerrainGen.populate(generator, world, rand, chunkX, chunkZ, false, PopulateChunkEvent.Populate.EventType.NETHER_MAGMA);
        TerrainGen.populate(generator, world, rand, chunkX, chunkZ, false, PopulateChunkEvent.Populate.EventType.NETHER_LAVA2);
        MinecraftForge.EVENT_BUS.post(new DecorateBiomeEvent.Post(world, rand, chunk));
    }

    /**
     * {@code ChunkGeneratorEvent.ReplaceBiomeBlocks} for a chunk of a vanilla dimension: 1.12.2's three generators posted it with the bare terrain (stone,
     * water, air) in a primer, before the biomes' surface; handlers replace blocks there or build structure pieces. The chunk's blocks from 0 up are
     * handed over and those a handler changed are written back; the modern surface then covers the stone that is left. Returns whether a handler
     * denied the surface. A mod dimension's own generator posts its event itself. Nothing is built when no handler listens.
     */
    public static boolean surface(net.minecraft.server.level.WorldGenRegion region, net.minecraft.world.level.chunk.ChunkAccess chunk) {
        if (chunk.isUpgrading()) return false; // land of the old game: its surface was made there, and what is built on it is no terrain
        var dimension = region.getLevel().dimension();
        if (dimension != net.minecraft.world.level.Level.OVERWORLD && dimension != net.minecraft.world.level.Level.NETHER
                && dimension != net.minecraft.world.level.Level.END
                || !MinecraftForge.EVENT_BUS.mcc$hasListeners(ChunkGeneratorEvent.ReplaceBiomeBlocks.class)
                && !MinecraftForge.EVENT_BUS.mcc$hasListeners(ChunkGeneratorEvent.class)) return false;
        int cx = chunk.getPos().x, cz = chunk.getPos().z;
        boolean[] denied = new boolean[1];
        try (var step = WorldBridge1122.generation(region)) {
            World world = step.world();
            exclusive(() -> denied[0] = postSurface(world, chunk, cx, cz, GeneratorProviders1122.forWorld(world, null)));
        } catch (RuntimeException | LinkageError e) {
            org.kylebeep.legacyconnector.core.worldgen.GenerationFailures.report(LOG, "1.12.2 surface event handler", null,
                    dimension.location() + " chunk " + cx + "," + cz, e);
        }
        return denied[0];
    }

    /** The surface event over a chunk that is in no level yet (OldLand); the old code reads biomes and the seed, there are no blocks to read. */
    public static final org.kylebeep.legacyconnector.core.worldgen.OldLand.Shaper LAND = new org.kylebeep.legacyconnector.core.worldgen.OldLand.Shaper() {
        @Override
        public boolean wanted(net.minecraft.server.level.ServerLevel level) {
            var dimension = level.dimension();
            return (dimension == net.minecraft.world.level.Level.OVERWORLD || dimension == net.minecraft.world.level.Level.NETHER
                    || dimension == net.minecraft.world.level.Level.END)
                    && (MinecraftForge.EVENT_BUS.mcc$hasListeners(ChunkGeneratorEvent.ReplaceBiomeBlocks.class)
                    || MinecraftForge.EVENT_BUS.mcc$hasListeners(ChunkGeneratorEvent.class));
        }

        @Override
        public void shape(net.minecraft.server.level.ServerLevel level, net.minecraft.world.level.chunk.ChunkAccess chunk) {
            World world = WorldBridge1122.wrap(level);
            exclusive(() -> postSurface(world, chunk, chunk.getPos().x, chunk.getPos().z, GeneratorProviders1122.forWorld(world, null)));
        }
    };

    static boolean postSurface(World world, net.minecraft.world.level.chunk.ChunkAccess chunk, int cx, int cz, IChunkGenerator generator) {
        var primer = new ChunkPrimer();
        var before = new IBlockState[65536];
        int from = Math.max(0, chunk.getMinBuildHeight()), to = Math.min(256, chunk.getMaxBuildHeight());
        for (int y0 = from; y0 < to; y0 += 16) {
            var section = chunk.getSection(chunk.getSectionIndex(y0));
            if (section.hasOnlyAir()) continue;
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    for (int y = y0; y < y0 + 16; y++) {
                        var state = section.getBlockState(x, y & 15, z);
                        if (!state.isAir()) primer.setBlockState(x, y, z, StatesBridge1122.toLegacy(state));
                    }
                }
            }
        }
        // read back, not kept from above: what the primer answers for a position nobody touched
        for (int i = 0; i < before.length; i++) before[i] = primer.getBlockState(i >> 12, i & 255, i >> 8 & 15);
        var event = new ChunkGeneratorEvent.ReplaceBiomeBlocks(generator, cx, cz, primer, world);
        MinecraftForge.EVENT_BUS.post(event);
        var pos = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int i = 0; i < before.length; i++) {
            int x = i >> 12, y = i & 255, z = i >> 8 & 15;
            if (y < from || y >= to) continue;
            IBlockState now = primer.getBlockState(x, y, z);
            if (now == before[i]) continue; // also keeps modern blocks 1.12.2 has only a stand-in for
            if (now.getBlock() == legacyconnector.v1_12_2.net.minecraft.init.Blocks.BEDROCK
                    && org.kylebeep.legacyconnector.core.worldgen.WorldFloor.oldFloor(y, chunk.getMinBuildHeight())) continue;
            chunk.setBlockState(pos.set((cx << 4) + x, y, (cz << 4) + z), StatesBridge1122.toModern(now), false);
        }
        return event.getResult() == Event.Result.DENY;
    }
}
