package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.ChunkProviderEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.ChunkProviderEvent.ReplaceBiomeBlocks;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.DecorateBiomeEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.OreGenEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.PopulateChunkEvent;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.TerrainGen;
import net.minecraft.world.level.WorldGenLevel;
import org.kylebeep.legacyconnector.core.worldgen.DeniedKinds;
import org.kylebeep.legacyconnector.core.worldgen.DimensionSeed;
import org.kylebeep.legacyconnector.core.worldgen.EventOrder;
import org.kylebeep.legacyconnector.core.worldgen.EventOrder.Step;

/**
 * The terrain events 1.7.10 posted while it populated a chunk of the overworld, the Nether and the End: populate Pre, the
 * biome decorator's decorate Pre, ore Pre and Post (around vanilla's ores), decorate Post, populate Post. The modern
 * generator makes the vanilla features, so only the events are posted; mods generate from them (BuildCraft's oil and
 * NetherOres from populate, Railcraft's and Fisk's ores from ore Post). Chunks of legacy biomes get the decorate and ore
 * events from their own legacy decorator instead, and mod dimensions from their own chunk provider. The Nether's order is its own ({@link #nether}).
 * An event a modern feature asks for goes out before that feature, with those that stood before it ({@link EventOrder}).
 */
public final class TerrainEvents1710 {

    /** Key of the generation turn (the arriving player's chunks first): GenerationTurns.turn. */
    private static final Object LOCK = new Object();

    private TerrainEvents1710() {}

    /**
     * Runs a legacy chunk event post with each handler under its mod's lock, the one that mod's world generators hold: 1.12.2/1.7.10 posted
     * chunk load/unload/populate events and ran generators on the one server thread, so mods keep plain (unsynchronised) sets and fields
     * shared between them, while here generation runs on the worldgen thread.
     */
    static void exclusive(Runnable post) {
        org.kylebeep.legacyconnector.core.event.ReflectiveEventBus.withModLocks(post);
    }

    static void populate(WorldGenLevel level, World world, int chunkX, int chunkZ, IChunkProvider provider) {
        if (!wanted()) return;
        EventOrder order = DeniedKinds.order(KINDS, level, chunkX, chunkZ);
        Random rand = order.random(() -> populateRandom(DimensionSeed.of(level, world::getSeed), chunkX, chunkZ));
        boolean ores = !LegacyBiomes.isLegacyChunk(level, chunkX, chunkZ);
        boolean nether = level.getLevel().dimension() == net.minecraft.world.level.Level.NETHER;
        int x = chunkX << 4, z = chunkZ << 4;
        // the arriving player's chunks first: every populated chunk of every vanilla dimension queues here
        try (var turn = org.kylebeep.legacyconnector.core.worldgen.GenerationTurns.turn(LOCK, level.getLevel(), chunkX, chunkZ)) {
            if (nether) {
                exclusive(() -> world.mcc$reading(() -> nether(provider, world, rand, chunkX, chunkZ, ores, order)));
                return;
            }
            if (level.getLevel().dimension() == net.minecraft.world.level.Level.END) {
                exclusive(() -> world.mcc$reading(() -> end(provider, world, rand, chunkX, chunkZ, ores, order)));
                return;
            }
            exclusive(() -> world.mcc$reading(() -> {
                BiomeGenBase biome = world.getBiomeGenForCoords(x + 16, z + 16);
                overworld(provider, world, rand, chunkX, chunkZ, ores, biome == BiomeGenBase.desert || biome == BiomeGenBase.desertHills, order);
            }));
        }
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
            return populating() || decorating() || MinecraftForge.ORE_GEN_BUS.mcc$hasListeners(OreGenEvent.GenerateMinable.class);
        }

        @Override
        public String id() {
            return "1.7.10";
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
            var dimension = level.getLevel() == null ? null : level.getLevel().dimension();
            if (dimension == net.minecraft.world.level.Level.END) return null;
            if (dimension == net.minecraft.world.level.Level.NETHER) {
                return switch (kind) {
                    case NETHER_LAVA -> populating() ? PopulateChunkEvent.Populate.EventType.NETHER_LAVA : null;
                    case FIRE -> populating() ? PopulateChunkEvent.Populate.EventType.FIRE : null;
                    case GLOWSTONE -> populating() ? PopulateChunkEvent.Populate.EventType.GLOWSTONE : null;
                    case SHROOM -> decorating() && !LegacyBiomes.isLegacyChunk(level, chunkX, chunkZ) ? DecorateBiomeEvent.Decorate.EventType.SHROOM : null;
                    default -> null; // the lava inside the rock was made without a question, magma is younger
                };
            }
            Object populate = switch (kind) {
                case DUNGEON -> PopulateChunkEvent.Populate.EventType.DUNGEON;
                case ICE -> PopulateChunkEvent.Populate.EventType.ICE;
                case LAVA_LAKE -> PopulateChunkEvent.Populate.EventType.LAVA;
                default -> null;
            };
            if (populate != null) return populating() ? populate : null;
            // the decorator of a legacy biome asks for its own kinds
            if (!decorating() || LegacyBiomes.isLegacyChunk(level, chunkX, chunkZ)) return null;
            return switch (kind) {
                case SPRING_WATER, SPRING_LAVA -> DecorateBiomeEvent.Decorate.EventType.LAKE; // 1.7.10 asked once for both
                case ROCK, ICE_SPIKES, DESERT_WELL, FOSSIL -> null;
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
                case DUNGEON, ICE, LAVA_LAKE, NETHER_LAVA, FIRE, GLOWSTONE, NETHER_MAGMA, NETHER_LAVA2 -> null;
            };
        }

        @Override
        public boolean denies(WorldGenLevel level, int chunkX, int chunkZ, Object event) {
            boolean[] denied = new boolean[1];
            World world = World.mcc$wrap(level);
            Random rand = populateRandom(DimensionSeed.of(level, world::getSeed), chunkX, chunkZ);
            // decoration kinds each draw their own numbers: handlers that build something would put all of it at one spot otherwise
            if (event instanceof DecorateBiomeEvent.Decorate.EventType type) rand.setSeed(rand.nextLong() + type.ordinal() * 0x9E3779B97F4A7C15L);
            populating(level, chunkX, chunkZ, () -> denied[0] = event instanceof PopulateChunkEvent.Populate.EventType populate
                    ? !TerrainGen.populate(world.getChunkProvider(), world, rand, chunkX, chunkZ, false, populate)
                    : event instanceof DecorateBiomeEvent.Decorate.EventType type ? !TerrainGen.decorate(world, rand, chunkX << 4, chunkZ << 4, type)
                    : !ore(world, rand, chunkX << 4, chunkZ << 4, (OreGenEvent.GenerateMinable.EventType) event));
            return denied[0];
        }

        @Override
        public void before(WorldGenLevel level, int chunkX, int chunkZ, Object event, EventOrder order) {
            var dimension = level.getLevel().dimension();
            boolean nether = dimension == net.minecraft.world.level.Level.NETHER;
            var early = order.early(leading(event, nether));
            boolean decorate = !LegacyBiomes.isLegacyChunk(level, chunkX, chunkZ);
            World world = World.mcc$wrap(level);
            Random rand = order.random(() -> populateRandom(DimensionSeed.of(level, world::getSeed), chunkX, chunkZ));
            IChunkProvider provider = world.getChunkProvider();
            populating(level, chunkX, chunkZ, () -> world.mcc$reading(() -> {
                if (nether) {
                    nether(provider, world, rand, chunkX, chunkZ, decorate, early);
                } else if (dimension == net.minecraft.world.level.Level.END) {
                    end(provider, world, rand, chunkX, chunkZ, decorate, early);
                } else {
                    BiomeGenBase biome = world.getBiomeGenForCoords((chunkX << 4) + 16, (chunkZ << 4) + 16);
                    overworld(provider, world, rand, chunkX, chunkZ, decorate, biome == BiomeGenBase.desert || biome == BiomeGenBase.desertHills, early);
                }
            }));
        }

        private void populating(WorldGenLevel level, int chunkX, int chunkZ, Runnable events) {
            try {
                EventBridge1710.earlyLoad(level, chunkX, chunkZ); // handlers saw a loaded chunk (once per chunk, whoever comes first)
            } catch (RuntimeException | LinkageError e) { // the kind still goes out, as in the population pass
                org.kylebeep.legacyconnector.core.worldgen.GenerationFailures.report(org.slf4j.LoggerFactory.getLogger("LegacyConnector/WorldGen"), "1.7.10 chunk load events", null,
                        "chunk " + chunkX + "," + chunkZ, e);
            }
            org.kylebeep.legacyconnector.core.worldgen.InPlaceStructureGuard.run(level, "populate events", () -> {
                try (var turn = org.kylebeep.legacyconnector.core.worldgen.GenerationTurns.turn(LOCK, level.getLevel(), chunkX, chunkZ)) {
                    exclusive(events);
                }
            });
        }
    };

    /** {@code BiomeDecorator.generateOres}. */
    private static final java.util.List<OreGenEvent.GenerateMinable.EventType> ORES = java.util.List.of(
            OreGenEvent.GenerateMinable.EventType.DIRT, OreGenEvent.GenerateMinable.EventType.GRAVEL, OreGenEvent.GenerateMinable.EventType.COAL,
            OreGenEvent.GenerateMinable.EventType.IRON, OreGenEvent.GenerateMinable.EventType.GOLD, OreGenEvent.GenerateMinable.EventType.REDSTONE,
            OreGenEvent.GenerateMinable.EventType.DIAMOND, OreGenEvent.GenerateMinable.EventType.LAPIS);

    /** {@code ChunkProviderHell.populate}, up to its last question. */
    private static final java.util.List<Object> NETHER = java.util.List.of(Step.PRE, PopulateChunkEvent.Populate.EventType.NETHER_LAVA,
            PopulateChunkEvent.Populate.EventType.FIRE, PopulateChunkEvent.Populate.EventType.GLOWSTONE, Step.DECORATE_PRE,
            DecorateBiomeEvent.Decorate.EventType.SHROOM, OreGenEvent.GenerateMinable.EventType.QUARTZ);

    /**
     * What goes out before a question that comes with its feature. In the Nether all that stood before it. In the overworld and the End the population's
     * beginning and the ores; one decoration kind does not bring the others, whose handlers plant on the finished ground.
     */
    static java.util.function.Predicate<Object> leading(Object event, boolean nether) {
        if (nether) {
            int at = NETHER.indexOf(event);
            return step -> NETHER.indexOf(step) >= 0 && NETHER.indexOf(step) <= at;
        }
        var lava = PopulateChunkEvent.Populate.EventType.LAVA;
        var dungeon = PopulateChunkEvent.Populate.EventType.DUNGEON;
        java.util.List<Object> steps = new java.util.ArrayList<>(java.util.List.of(Step.PRE, Step.LAKE));
        if (event == lava) return steps::contains;
        steps.add(lava);
        if (event == dungeon) return steps::contains;
        steps.addAll(java.util.List.of(dungeon, Step.DECORATE_PRE, Step.ORE_PRE));
        int ore = ORES.indexOf(event);
        steps.addAll(ore < 0 ? ORES : ORES.subList(0, ore + 1));
        if (!(event instanceof OreGenEvent.GenerateMinable.EventType)) steps.add(Step.ORE_POST);
        return steps::contains;
    }

    private static boolean ore(World world, Random rand, int x, int z, OreGenEvent.GenerateMinable.EventType type) {
        return TerrainGen.generateOre(world, rand, VanillaOreGate.generator(type), x, z, type);
    }

    private static void populate(World world, Random rand, int chunkX, int chunkZ, IChunkProvider provider, PopulateChunkEvent.Populate.EventType type,
            EventOrder order) {
        order.ask(type, () -> TerrainGen.populate(provider, world, rand, chunkX, chunkZ, false, type));
    }

    private static final DecorateBiomeEvent.Decorate.EventType[] DECORATIONS = {
        DecorateBiomeEvent.Decorate.EventType.SAND, DecorateBiomeEvent.Decorate.EventType.CLAY, DecorateBiomeEvent.Decorate.EventType.SAND_PASS2,
        DecorateBiomeEvent.Decorate.EventType.TREE, DecorateBiomeEvent.Decorate.EventType.BIG_SHROOM, DecorateBiomeEvent.Decorate.EventType.FLOWERS,
        DecorateBiomeEvent.Decorate.EventType.GRASS, DecorateBiomeEvent.Decorate.EventType.DEAD_BUSH, DecorateBiomeEvent.Decorate.EventType.LILYPAD,
        DecorateBiomeEvent.Decorate.EventType.SHROOM, DecorateBiomeEvent.Decorate.EventType.REED, DecorateBiomeEvent.Decorate.EventType.PUMPKIN,
        DecorateBiomeEvent.Decorate.EventType.CACTUS, DecorateBiomeEvent.Decorate.EventType.LAKE};

    /**
     * What {@code ChunkProviderGenerate.populate} and the biome decorator it runs posted. Mods generate from the kinds (Botania's flowers on FLOWERS,
     * Actually Additions' wild plants); a lake was asked for in one of four chunks, and never in a desert.
     *
     * @param decorate false in a chunk of a legacy biome, whose own decorator posts the decoration and ore events
     * @param order knows what already went out for this chunk, with a modern feature
     */
    static void overworld(IChunkProvider provider, World world, Random rand, int chunkX, int chunkZ, boolean decorate, boolean desert,
            EventOrder order) {
        int x = chunkX << 4, z = chunkZ << 4;
        if (order.due(Step.PRE)) MinecraftForge.EVENT_BUS.post(new PopulateChunkEvent.Pre(provider, world, rand, chunkX, chunkZ, false));
        if (order.due(Step.LAKE) && !desert && rand.nextInt(4) == 0) TerrainGen.populate(provider, world, rand, chunkX, chunkZ, false, PopulateChunkEvent.Populate.EventType.LAKE);
        populate(world, rand, chunkX, chunkZ, provider, PopulateChunkEvent.Populate.EventType.LAVA, order);
        populate(world, rand, chunkX, chunkZ, provider, PopulateChunkEvent.Populate.EventType.DUNGEON, order);
        if (decorate) {
            decoration(world, rand, x, z, order);
        }
        if (!order.whole()) return;
        if (!TerrainGen.populate(provider, world, rand, chunkX, chunkZ, false, PopulateChunkEvent.Populate.EventType.ANIMALS))
            org.kylebeep.legacyconnector.core.worldgen.RefusedAnimals.refuse(world.mcc$access(), chunkX, chunkZ);
        populate(world, rand, chunkX, chunkZ, provider, PopulateChunkEvent.Populate.EventType.ICE, order);
        MinecraftForge.EVENT_BUS.post(new PopulateChunkEvent.Post(provider, world, rand, chunkX, chunkZ, false));
    }

    /**
     * The End: populate around the ores. Its own decorator (BiomeEndDecorator) made ores and spikes only and posted no decorate event: a handler that
     * decorates without asking for the dimension built its content into the void there (#307).
     */
    static void end(IChunkProvider provider, World world, Random rand, int chunkX, int chunkZ, boolean ores, EventOrder order) {
        if (order.due(Step.PRE)) MinecraftForge.EVENT_BUS.post(new PopulateChunkEvent.Pre(provider, world, rand, chunkX, chunkZ, false));
        if (ores) ores(world, rand, chunkX << 4, chunkZ << 4, order);
        if (order.whole()) MinecraftForge.EVENT_BUS.post(new PopulateChunkEvent.Post(provider, world, rand, chunkX, chunkZ, false));
    }

    /**
     * What the game's biome decorator posted for the chunk at the block position; the End's ({@code kinds} false) posted only the ore events. The modern ores
     * there ask for each kind themselves.
     */
    public static void decoration(World world, Random rand, int x, int z, boolean kinds) {
        var order = EventOrder.without(step -> step instanceof OreGenEvent.GenerateMinable.EventType);
        if (kinds) decoration(world, rand, x, z, order);
        else ores(world, rand, x, z, order);
    }

    private static void decoration(World world, Random rand, int x, int z, EventOrder order) {
        if (order.due(Step.DECORATE_PRE)) MinecraftForge.EVENT_BUS.post(new DecorateBiomeEvent.Pre(world, rand, x, z));
        ores(world, rand, x, z, order);
        if (!order.whole()) return;
        for (var type : DECORATIONS) order.ask(type, () -> TerrainGen.decorate(world, rand, x, z, type));
        MinecraftForge.EVENT_BUS.post(new DecorateBiomeEvent.Post(world, rand, x, z));
    }

    private static void ores(World world, Random rand, int x, int z, EventOrder order) {
        if (order.due(Step.ORE_PRE)) MinecraftForge.ORE_GEN_BUS.post(new OreGenEvent.Pre(world, rand, x, z));
        for (var type : ORES) order.ask(type, () -> ore(world, rand, x, z, type));
        if (order.due(Step.ORE_POST)) MinecraftForge.ORE_GEN_BUS.post(new OreGenEvent.Post(world, rand, x, z));
    }

    /**
     * What Forge 1.7.10's {@code ChunkProviderHell.populate} posted: no ore Pre and Post (it had no biome decorator), but the Populate and Decorate
     * kinds it makes itself and the question for its quartz.
     */
    static void nether(IChunkProvider provider, World world, Random rand, int chunkX, int chunkZ, boolean decorate,
            EventOrder order) {
        int x = chunkX << 4, z = chunkZ << 4;
        if (order.due(Step.PRE)) MinecraftForge.EVENT_BUS.post(new PopulateChunkEvent.Pre(provider, world, rand, chunkX, chunkZ, false));
        populate(world, rand, chunkX, chunkZ, provider, PopulateChunkEvent.Populate.EventType.NETHER_LAVA, order);
        populate(world, rand, chunkX, chunkZ, provider, PopulateChunkEvent.Populate.EventType.FIRE, order);
        populate(world, rand, chunkX, chunkZ, provider, PopulateChunkEvent.Populate.EventType.GLOWSTONE, order);
        if (decorate) {
            if (order.due(Step.DECORATE_PRE)) MinecraftForge.EVENT_BUS.post(new DecorateBiomeEvent.Pre(world, rand, x, z));
            order.ask(DecorateBiomeEvent.Decorate.EventType.SHROOM, () -> TerrainGen.decorate(world, rand, x, z, DecorateBiomeEvent.Decorate.EventType.SHROOM));
        }
        order.ask(OreGenEvent.GenerateMinable.EventType.QUARTZ, () -> ore(world, rand, x, z, OreGenEvent.GenerateMinable.EventType.QUARTZ));
        if (!order.whole()) return;
        if (decorate) MinecraftForge.EVENT_BUS.post(new DecorateBiomeEvent.Post(world, rand, x, z));
        MinecraftForge.EVENT_BUS.post(new PopulateChunkEvent.Post(provider, world, rand, chunkX, chunkZ, false));
    }

    /**
     * {@code ChunkProviderEvent.ReplaceBiomeBlocks} for a chunk of a vanilla dimension (in the Nether and the End with the 128 high arrays their generators had): 1.7.10's generator posted it with the bare terrain (stone,
     * water, air) before the biomes' surface replaced the stone, and handlers reshape the terrain in the arrays. The chunk's blocks from 0 up
     * are handed over in 1.7.10's layout and those a handler changed are written back; the modern surface then covers the stone that is left, as
     * 1.7.10's did. Returns whether a handler denied the surface.
     */
    public static boolean surface(net.minecraft.server.level.WorldGenRegion region, net.minecraft.world.level.chunk.ChunkAccess chunk) {
        if (chunk.isUpgrading()) return false; // land of the old game: its surface was made there, and what is built on it is no terrain
        var dimension = region.getLevel().dimension();
        boolean overworld = dimension == net.minecraft.world.level.Level.OVERWORLD;
        if (!overworld && dimension != net.minecraft.world.level.Level.NETHER && dimension != net.minecraft.world.level.Level.END
                || !MinecraftForge.EVENT_BUS.mcc$hasListeners(ReplaceBiomeBlocks.class) && !MinecraftForge.EVENT_BUS.mcc$hasListeners(ChunkProviderEvent.class)) return false;
        int cx = chunk.getPos().x, cz = chunk.getPos().z;
        boolean[] denied = new boolean[1];
        try (var turn = org.kylebeep.legacyconnector.core.worldgen.GenerationTurns.turn(LOCK, region.getLevel(), cx, cz)) {
            World world = World.mcc$wrap(region);
            exclusive(() -> world.mcc$reading(() -> denied[0] = postSurface(world, chunk, cx, cz, overworld ? 256 : 128)));
        } catch (RuntimeException | LinkageError e) {
            org.kylebeep.legacyconnector.core.worldgen.GenerationFailures.report(org.slf4j.LoggerFactory.getLogger("LegacyConnector/WorldGen"),
                    "1.7.10 surface event handler", null, dimension.location() + " chunk " + cx + "," + cz, e);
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
                    && (MinecraftForge.EVENT_BUS.mcc$hasListeners(ReplaceBiomeBlocks.class) || MinecraftForge.EVENT_BUS.mcc$hasListeners(ChunkProviderEvent.class));
        }

        @Override
        public void shape(net.minecraft.server.level.ServerLevel level, net.minecraft.world.level.chunk.ChunkAccess chunk) {
            int cx = chunk.getPos().x, cz = chunk.getPos().z;
            try (var turn = org.kylebeep.legacyconnector.core.worldgen.GenerationTurns.turn(LOCK, level, cx, cz)) {
                World world = World.mcc$wrap(level);
                exclusive(() -> world.mcc$reading(() -> postSurface(world, chunk, cx, cz, level.dimension() == net.minecraft.world.level.Level.OVERWORLD ? 256 : 128)));
            }
        }
    };

    /** The turn at the terrain events for a chunk (the thread may hold it already). */
    static org.kylebeep.legacyconnector.core.worldgen.GenerationTurns.Turn turn(net.minecraft.server.level.WorldGenRegion region, int cx, int cz) {
        return org.kylebeep.legacyconnector.core.worldgen.GenerationTurns.turn(LOCK, region.getLevel(), cx, cz);
    }

    /** Fills 1.7.10's arrays with the chunk's blocks from 0 up. */
    static void read(net.minecraft.world.level.chunk.ChunkAccess chunk, Block[] blocks, byte[] meta, int height) {
        int from = Math.max(0, chunk.getMinBuildHeight()), to = Math.min(height, chunk.getMaxBuildHeight());
        for (int y0 = from; y0 < to; y0 += 16) {
            var section = chunk.getSection(chunk.getSectionIndex(y0));
            if (section.hasOnlyAir()) continue; // 1.7.10's array holds null for air
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    for (int y = y0; y < y0 + 16; y++) {
                        var state = section.getBlockState(x, y & 15, z);
                        if (state.isAir()) continue;
                        int i = (x * 16 + z) * height + y;
                        Block legacy = BlockBridge.legacyBlock(state);
                        if (legacy == null) legacy = Blocks.stone; // a modern rock 1.7.10 code does not know
                        else meta[i] = (byte) BlockBridge.legacyMeta(state);
                        blocks[i] = legacy;
                    }
                }
            }
        }
    }

    static boolean postSurface(World world, net.minecraft.world.level.chunk.ChunkAccess chunk, int cx, int cz, int height) {
        Block[] blocks = new Block[256 * height];
        byte[] meta = MapGens1710.META.get(); // what mods' map generators get after the surface
        if (meta == null || meta.length != blocks.length) meta = new byte[256 * height];
        read(chunk, blocks, meta, height);
        BiomeGenBase[] biomes = new BiomeGenBase[256];
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) biomes[x + z * 16] = world.getBiomeGenForCoords((cx << 4) + x, (cz << 4) + z);
        Block[] oldBlocks = blocks.clone();
        byte[] oldMeta = meta.clone();
        var event = new ReplaceBiomeBlocks(world.getChunkProvider(), cx, cz, blocks, meta, biomes, world);
        MinecraftForge.EVENT_BUS.post(event);
        event.mcc$syncIds();
        write(chunk, blocks, meta, oldBlocks, oldMeta, height, state -> {});
        return event.getResult() == legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event.Result.DENY;
    }

    /** Writes back what changed in the arrays. */
    static void write(net.minecraft.world.level.chunk.ChunkAccess chunk, Block[] blocks, byte[] meta, Block[] oldBlocks, byte[] oldMeta, int height,
            java.util.function.Consumer<net.minecraft.world.level.block.state.BlockState> placed) {
        int from = Math.max(0, chunk.getMinBuildHeight()), to = Math.min(height, chunk.getMaxBuildHeight()), cx = chunk.getPos().x, cz = chunk.getPos().z;
        var pos = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int i = 0; i < blocks.length; i++) {
            if (blocks[i] == oldBlocks[i] && meta[i] == oldMeta[i]) continue;
            int y = i % height, column = i / height;
            if (y < from || y >= to) continue;
            if (blocks[i] == Blocks.bedrock && org.kylebeep.legacyconnector.core.worldgen.WorldFloor.oldFloor(y, chunk.getMinBuildHeight())) continue;
            var state = blocks[i] == null ? null : BlockBridge.toModern(blocks[i], meta[i] & 15);
            if (state == null) state = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
            chunk.setBlockState(pos.set((cx << 4) + (column >> 4), y, (cz << 4) + (column & 15)), state, false);
            placed.accept(state);
        }
    }

    private static boolean wanted() {
        return MinecraftForge.EVENT_BUS.mcc$hasListeners(PopulateChunkEvent.Pre.class) || MinecraftForge.EVENT_BUS.mcc$hasListeners(PopulateChunkEvent.Post.class)
                || MinecraftForge.EVENT_BUS.mcc$hasListeners(DecorateBiomeEvent.Pre.class) || MinecraftForge.EVENT_BUS.mcc$hasListeners(DecorateBiomeEvent.Post.class)
                || MinecraftForge.ORE_GEN_BUS.mcc$hasListeners(OreGenEvent.Pre.class) || MinecraftForge.ORE_GEN_BUS.mcc$hasListeners(OreGenEvent.Post.class)
                || MinecraftForge.EVENT_BUS.mcc$hasListeners(PopulateChunkEvent.class) || MinecraftForge.ORE_GEN_BUS.mcc$hasListeners(OreGenEvent.class)
                || MinecraftForge.ORE_GEN_BUS.mcc$hasListeners(OreGenEvent.GenerateMinable.class)
                || MinecraftForge.EVENT_BUS.mcc$hasListeners(DecorateBiomeEvent.class)
                || MinecraftForge.TERRAIN_GEN_BUS.mcc$hasListeners(PopulateChunkEvent.Populate.class) || MinecraftForge.TERRAIN_GEN_BUS.mcc$hasListeners(PopulateChunkEvent.class)
                || MinecraftForge.TERRAIN_GEN_BUS.mcc$hasListeners(DecorateBiomeEvent.Decorate.class) || MinecraftForge.TERRAIN_GEN_BUS.mcc$hasListeners(DecorateBiomeEvent.class);
    }
}
