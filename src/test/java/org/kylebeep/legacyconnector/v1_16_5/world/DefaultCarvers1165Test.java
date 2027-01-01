package org.kylebeep.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.valueproviders.ConstantFloat;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.carver.CarverDebugSettings;
import net.minecraft.world.level.levelgen.carver.CaveCarverConfiguration;
import net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import net.minecraft.world.level.levelgen.heightproviders.UniformHeight;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 1.16's carving step of a generator that never wrote one ({@link GeneratorBridge1165#defaultCarvers}, also 1.16's terrain's carving step): the carvers
 * the biomes list, seeded per chunk as 1.16 seeded them, with no aquifer (no water appears) and nothing when the biomes list no carver.
 */
class DefaultCarvers1165Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** A biome whose generation lists {@code carver} (or nothing) for the air step. */
    private static Biome biome(ConfiguredWorldCarver<?> carver) {
        return biomeOf(carver == null ? List.of() : List.of(carver));
    }

    private static Biome biomeOf(List<ConfiguredWorldCarver<?>> carvers) {
        BiomeGenerationSettings.PlainBuilder generation = new BiomeGenerationSettings.PlainBuilder();
        for (ConfiguredWorldCarver<?> carver : carvers) generation.addCarver(GenerationStep.Carving.AIR, Holder.direct(carver));
        return new Biome.BiomeBuilder().hasPrecipitation(false).temperature(0.5F).downfall(0.5F)
                .specialEffects(new BiomeSpecialEffects.Builder().fogColor(0).waterColor(0).waterFogColor(0).skyColor(0).build())
                .mobSpawnSettings(MobSpawnSettings.EMPTY).generationSettings(generation.build()).build();
    }

    /** A cave carver that starts in every chunk, between y 10 and 60, through stone. */
    private static ConfiguredWorldCarver<CaveCarverConfiguration> cave() {
        return new ConfiguredWorldCarver<>(WorldCarver.CAVE, new CaveCarverConfiguration(1.0F,
                UniformHeight.of(VerticalAnchor.absolute(10), VerticalAnchor.absolute(60)), ConstantFloat.of(1.0F), VerticalAnchor.absolute(-64),
                CarverDebugSettings.DEFAULT, HolderSet.direct(Block::builtInRegistryHolder, Blocks.STONE), ConstantFloat.of(1.0F),
                ConstantFloat.of(1.0F), ConstantFloat.of(-0.7F)));
    }

    private record Carved(int air, int water, int masked, int caveAir, int lava, long hash) {}

    private static Carved carve(Biome biome, long seed) {
        return carve(biome, seed, new ChunkPos(2, -3), Blocks.STONE);
    }

    /** A chunk of one rock from y 0 to 127. */
    private static ProtoChunk rock(Biome biome, ChunkPos at, Block block) {
        MappedRegistry<Biome> registry = new MappedRegistry<>(Registries.BIOME, com.mojang.serialization.Lifecycle.stable());
        // a chunk's biome palettes start at plains: the test biome takes its key
        Holder<Biome> holder = Registry.registerForHolder(registry, net.minecraft.world.level.biome.Biomes.PLAINS, biome);
        LevelHeightAccessor height = LevelHeightAccessor.create(-64, 384);
        ProtoChunk chunk = new ProtoChunk(at, UpgradeData.EMPTY, height, registry, null);
        BlockState stone = block.defaultBlockState();
        for (int y = 0; y < 128; y++) {
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) chunk.getSection(chunk.getSectionIndex(y)).setBlockState(x, y & 15, z, stone, false);
            }
        }
        return chunk;
    }

    private static ProtoChunk carvedChunk(Biome biome, long seed, ChunkPos at, Block block) {
        ProtoChunk chunk = rock(biome, at, block);
        Holder<Biome> holder = Holder.direct(biome);
        NoiseBasedChunkGenerator generator = new NoiseBasedChunkGenerator(new FixedBiomeSource(holder), Holder.direct(NoiseGeneratorSettings.dummy()));
        RandomState random = RandomState.create(NoiseGeneratorSettings.dummy(),
                net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(Registries.NOISE), seed);
        GeneratorBridge1165.carve(generator, RegistryAccess.EMPTY, seed, random, new BiomeManager((x, y, z) -> holder, seed),
                chunk, GenerationStep.Carving.AIR);
        return chunk;
    }

    private static Carved carve(Biome biome, long seed, ChunkPos at, Block block) {
        ProtoChunk chunk = carvedChunk(biome, seed, at, block);
        BlockState stone = block.defaultBlockState();
        int air = 0;
        int water = 0;
        int caveAir = 0;
        int lava = 0;
        long hash = 0;
        for (int y = 0; y < 128; y++) {
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    BlockState state = chunk.getSection(chunk.getSectionIndex(y)).getBlockState(x, y & 15, z);
                    if (state.isAir()) air++;
                    int kind = state.is(Blocks.CAVE_AIR) ? 1 : state.is(Blocks.LAVA) ? 2 : state == stone ? 0 : 3;
                    if (kind == 1) caveAir++;
                    if (kind == 2) lava++;
                    hash = hash * 31 + kind;
                    if (!state.getFluidState().isEmpty() && !state.is(Blocks.LAVA)) water++;
                }
            }
        }
        net.minecraft.world.level.chunk.CarvingMask mask = chunk.getCarvingMask(GenerationStep.Carving.AIR);
        int masked = mask == null ? 0 : (int) mask.stream(chunk.getPos()).count();
        return new Carved(air, water, masked, caveAir, lava, hash);
    }

    @Test
    void theBiomesCarversCarve() {
        Carved carved = carve(biome(cave()), 12345L);
        assertTrue(carved.air() > 0, "the caves opened the stone");
        assertEquals(0, carved.water(), "no aquifer: a carved cell is air, never water");
        assertTrue(carved.masked() >= carved.air(), "every opened cell is in the carving mask");
        // seeded per chunk from the world seed, as 1.16 did: the same seed carves the same, another seed elsewhere
        assertEquals(carved, carve(biome(cave()), 12345L));
        assertNotEquals(carved.air(), carve(biome(cave()), 54321L).air());
    }

    /** A configured carver as the loader writes it for a 1.16 jar's file. */
    private static ConfiguredWorldCarver<?> ofAFile(String type, float probability) throws ReflectiveOperationException {
        var file = com.google.gson.JsonParser.parseString("{\"type\": \"minecraft:" + type + "\", \"config\": {\"probability\": " + probability + "}}").getAsJsonObject();
        var convert = Class.forName("org.kylebeep.legacyconnector.loader.resource.Worldgen1165").getDeclaredMethod("carver", com.google.gson.JsonObject.class);
        convert.setAccessible(true);
        var ops = net.minecraft.data.registries.VanillaRegistries.createLookup().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
        var converted = (com.google.gson.JsonObject) convert.invoke(null, file);
        converted.getAsJsonObject("config").addProperty("replaceable", "minecraft:stone"); // block tags are not bound in a unit test
        return ConfiguredWorldCarver.DIRECT_CODEC.parse(ops, (com.google.gson.JsonElement) converted).getOrThrow();
    }

    private static BiomeGenerationSettings only(Holder<ConfiguredWorldCarver<?>> carver) {
        return new BiomeGenerationSettings.PlainBuilder().addCarver(GenerationStep.Carving.AIR, carver).build();
    }

    /** A jar's own file for one of the game's carvers, and the ocean's cave the loader brings: 1.16's code with the file's chance, which leaves water alone. */
    @Test
    void aCarverOfA116FileIsTheGamesOfThatTime() throws ReflectiveOperationException {
        var games = net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(Registries.CONFIGURED_CARVER);
        for (var kind : Map.of("cave", net.minecraft.data.worldgen.Carvers.CAVE, "canyon", net.minecraft.data.worldgen.Carvers.CANYON,
                "nether_cave", net.minecraft.data.worldgen.Carvers.NETHER_CAVE).entrySet()) {
            float chance = kind.getKey().equals("cave") ? 0.14285715F : kind.getKey().equals("canyon") ? 0.02F : 0.2F;
            var game = Carvers1165.in1165(only(games.getOrThrow(kind.getValue())).getCarvers(GenerationStep.Carving.AIR));
            var own = Carvers1165.in1165(only(Holder.direct(ofAFile(kind.getKey(), chance))).getCarvers(GenerationStep.Carving.AIR));
            assertEquals(game, own, kind.getKey() + ": the same carver as the game's, which was compared with 1.16.5's");
        }
        ConfiguredWorldCarver<?> ocean = ofAFile("cave", 0.06666667F);
        var carver = Carvers1165.in1165(only(Holder.direct(ocean)).getCarvers(GenerationStep.Carving.AIR)).get(0);
        assertTrue(carver.worldCarver() instanceof CaveWorldCarver1165, carver.toString());
        assertEquals(0.06666667F, carver.config().probability);
        int opened = 0;
        for (int x = 0; x < 12; x++) {
            opened += carve(biome(ocean), 1710L, new ChunkPos(x, 0), Blocks.STONE).caveAir();
            assertEquals(0, carve(biome(ocean), 1710L, new ChunkPos(x, 0), Blocks.WATER).caveAir(), "air in the sea at chunk " + x);
        }
        assertTrue(opened > 0, "caves in rock");
        // the underwater carvers are no dry caves: they stay what the loader made of them
        for (String type : List.of("underwater_cave", "underwater_canyon")) {
            ConfiguredWorldCarver<?> underwater = ofAFile(type, 0.06666667F);
            assertEquals(List.of(underwater), Carvers1165.in1165(only(Holder.direct(underwater)).getCarvers(GenerationStep.Carving.AIR)), type);
        }
        // so does a newer mod's cave, also at 1.16's heights
        ConfiguredWorldCarver<?> newer = new ConfiguredWorldCarver<>(WorldCarver.CAVE, new CaveCarverConfiguration(0.5F,
                net.minecraft.world.level.levelgen.heightproviders.BiasedToBottomHeight.of(VerticalAnchor.absolute(0), VerticalAnchor.absolute(127), 8),
                ConstantFloat.of(1.0F), VerticalAnchor.aboveBottom(10), CarverDebugSettings.DEFAULT, HolderSet.direct(Block::builtInRegistryHolder, Blocks.STONE),
                ConstantFloat.of(1.0F), ConstantFloat.of(1.0F), ConstantFloat.of(-0.7F)));
        assertEquals(List.of(newer), Carvers1165.in1165(only(Holder.direct(newer)).getCarvers(GenerationStep.Carving.AIR)));
        assertEquals(WorldCarver.CAVE, Carvers1165.in1165(only(Holder.direct(cave())).getCarvers(GenerationStep.Carving.AIR)).get(0).worldCarver());
    }

    /**
     * A biome that lists more than one carver: 1.16.5's applyCarvers takes the chunk's mask once, before its loops, and hands the same set to every
     * carver. The expected chunk is made by that loop, with the same carver classes.
     */
    @Test
    void allCarversOfAChunkShareOneMask() throws ReflectiveOperationException {
        Biome biome = biomeOf(List.of(ofAFile("cave", 0.14285715F), ofAFile("nether_cave", 0.2F), ofAFile("canyon", 0.02F)));
        int apart = 0;
        for (int x = 0; x < 12; x++) {
            ChunkPos at = new ChunkPos(x * 3, 5);
            BlockState[] wanted = loopOf1165(biome, 1710L, at, true);
            BlockState[] carved = new BlockState[256 * 128];
            ProtoChunk chunk = carvedChunk(biome, 1710L, at, Blocks.NETHERRACK);
            read(chunk, carved);
            for (int i = 0; i < wanted.length; i++) {
                assertEquals(wanted[i], carved[i], "chunk " + at + " at " + (i & 15) + "," + (i >> 8) + "," + (i >> 4 & 15));
            }
            if (!java.util.Arrays.equals(wanted, loopOf1165(biome, 1710L, at, false))) apart++;
        }
        assertTrue(apart > 0, "no chunk shows whether the mask is shared");
    }

    /** 1.16.5's loop over the chunks around and the biome's carvers; {@code shared}: with the one mask it has, or a new one for each carver. */
    private static BlockState[] loopOf1165(Biome biome, long seed, ChunkPos at, boolean shared) {
        ProtoChunk chunk = rock(biome, at, Blocks.NETHERRACK);
        var carvers = Carvers1165.in1165(biome.getGenerationSettings().getCarvers(GenerationStep.Carving.AIR));
        var random = new net.minecraft.world.level.levelgen.WorldgenRandom(new net.minecraft.world.level.levelgen.LegacyRandomSource(0L));
        java.util.BitSet mask = new java.util.BitSet(65536);
        for (int x = at.x - 8; x <= at.x + 8; x++) {
            for (int z = at.z - 8; z <= at.z + 8; z++) {
                for (int i = 0; i < carvers.size(); i++) {
                    random.setLargeFeatureSeed(seed + i, x, z);
                    java.util.Random old = org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182.random(random);
                    if (!Carvers1165.isStartChunk(carvers.get(i), old, x, z)) continue;
                    if (!shared) mask = new java.util.BitSet(65536);
                    Carvers1165.carve(carvers.get(i), chunk, pos -> biome, old, 63, x, z, at.x, at.z, mask);
                }
            }
        }
        BlockState[] out = new BlockState[256 * 128];
        read(chunk, out);
        return out;
    }

    private static void read(ProtoChunk chunk, BlockState[] out) {
        for (int i = 0; i < out.length; i++) out[i] = chunk.getSection(chunk.getSectionIndex(i >> 8)).getBlockState(i & 15, i >> 8 & 15, i >> 4 & 15);
    }

    /** The game's mask begins at the chunk's floor, 1.16's at y 0. */
    @Test
    void aMaskIsReadFromAnyFloor() {
        for (int floor : new int[] {-64, 0, 16, -512}) {
            var mask = new net.minecraft.world.level.chunk.CarvingMask(384, floor);
            java.util.BitSet wanted = new java.util.BitSet();
            for (int y = floor; y < floor + 384; y += 7) {
                mask.set(y & 15, y, 3);
                if (y >= 0) wanted.set(y & 15 | 3 << 4 | y << 8);
            }
            assertEquals(wanted, WorldCarver1165.bits(mask, floor), "floor " + floor);
        }
    }

    @Test
    void noCarverNoCaves() {
        Carved carved = carve(biome(null), 12345L);
        assertEquals(0, carved.air());
        assertEquals(0, carved.masked());
    }

    /**
     * The caves and canyons of 1.21.1's plains and the caves of its nether wastes, in the land of a 1.16 generator: block for block what 1.16.5's own
     * carver classes make of the same chunk of rock with the same seed (they were run for these numbers). 1.21.1's plains list a second cave carver
     * 1.16 did not have.
     */
    @Test
    void theGamesCarversAreThoseOf1165() {
        var biomes = net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME);
        Biome plains = biomes.getOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS).value();
        Biome nether = biomes.getOrThrow(net.minecraft.world.level.biome.Biomes.NETHER_WASTES).value();
        same(plains, Blocks.STONE, 12345L, 2, -3, 601, 55, 7380209448347518129L);
        same(plains, Blocks.STONE, 54321L, 2, -3, 999, 65, 5045862162748179435L);
        same(plains, Blocks.STONE, 1710L, -20, 0, 198, 513, 6732027571075148600L);
        same(plains, Blocks.STONE, 1710L, -13, 5, 3064, 1054, -4774735250243215418L);
        same(plains, Blocks.STONE, 1710L, 1, 15, 504, 42, 6700343077241033376L);
        same(plains, Blocks.STONE, 1710L, 15, 25, 0, 0, 0L);
        same(nether, Blocks.NETHERRACK, 1710L, -20, 0, 130, 5, 609572953819820650L);
        same(nether, Blocks.NETHERRACK, 1710L, -6, 10, 209, 51, -7118437107393254191L);
        same(nether, Blocks.NETHERRACK, 1710L, 1, 15, 433, 0, -8684518267762111539L);
    }

    private static void same(Biome biome, Block rock, long seed, int x, int z, int caveAir, int lava, long hash) {
        Carved carved = carve(biome, seed, new ChunkPos(x, z), rock);
        assertEquals(List.of(caveAir, lava, hash), List.of(carved.caveAir(), carved.lava(), carved.hash()), rock + " " + seed + " " + x + "," + z);
    }

    /** 1.17.1's prototype carvers keep their own settings and have no game id, so a biome gets them as data of its own. */
    @Test
    void prototypeCarversAreNotTheGamesOwn() {
        CaveCarverConfiguration cave = (CaveCarverConfiguration) VanillaCarvers1165.field("PROTOTYPE_CAVE").config();
        assertEquals(0.33333334F, cave.probability);
        assertEquals(0.7F, cave.horizontalRadiusMultiplier.getMinValue());
        assertEquals(1.3F, cave.verticalRadiusMultiplier.getMaxValue());
        assertEquals(VerticalAnchor.aboveBottom(8), cave.lavaLevel);
        var canyon = (net.minecraft.world.level.levelgen.carver.CanyonCarverConfiguration) VanillaCarvers1165.field("PROTOTYPE_CANYON").config();
        assertEquals(0.02F, canyon.probability);
        assertEquals(3, canyon.shape.widthSmoothness);
        var crevice = (net.minecraft.world.level.levelgen.carver.CanyonCarverConfiguration) VanillaCarvers1165.field("PROTOTYPE_CREVICE").config();
        assertEquals(0.00125F, crevice.probability);
        assertEquals(6, crevice.shape.widthSmoothness);
        assertEquals(5.0F, crevice.shape.verticalRadiusCenterFactor);
        for (String name : List.of("PROTOTYPE_CAVE", "PROTOTYPE_CANYON", "PROTOTYPE_CREVICE")) {
            org.junit.jupiter.api.Assertions.assertNull(VanillaCarvers1165.keyOf(VanillaCarvers1165.field(name)), name);
        }
        assertEquals("cave", VanillaCarvers1165.keyOf(VanillaCarvers1165.field("CAVE")).location().getPath());
    }
}
