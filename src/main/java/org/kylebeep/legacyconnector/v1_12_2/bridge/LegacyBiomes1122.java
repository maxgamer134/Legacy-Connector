package org.kylebeep.legacyconnector.v1_12_2.bridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.function.IntSupplier;
import legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureType;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.biome.Biome;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import org.kylebeep.legacyconnector.core.worldgen.OwnSurface;
import org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122;
import org.kylebeep.legacyconnector.v1_12_2.entity.VanillaEntities1122;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Mod biomes of 1.12.2 as modern biomes (the counterpart of the 1.7.10 {@code LegacyBiomes}). Every legacy {@code Biome} registered
 * under a mod's namespace becomes the data pack biome {@code <namespace>:<name>}: its climate, colours (the legacy
 * {@code getGrassColorAtPos}, {@code getFoliageColorAtPos}, {@code getWaterColorMultiplier}, {@code getSkyColorByTemp}) and the
 * mobs of its legacy spawn lists mapped to modern entity types. It has no features and carvers: the mod's own chunk generator
 * and decorator place everything (see {@code LegacyChunkGenerator1122}). The dimension's biome source
 * ({@code LegacyBiomeSource1122}) answers these biomes, and {@link BiomeBridge1122#legacy} maps them back to the mod's object.
 */
public final class LegacyBiomes1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Biomes1122");
    /** Number of decoration steps a biome lists features for. */
    private static final int STEPS = 11;

    private LegacyBiomes1122() {}

    /** The registered mod biomes (registry order). */
    public static List<Biome> modBiomes() {
        List<Biome> out = new ArrayList<>();
        try {
            for (Biome b : Registries1122.BIOMES.getValues()) {
                if (b != null && BiomeBridge1122.isModBiome(b) && validId(BiomeBridge1122.modernId(b))) {
                    out.add(b);
                    // the name maps and JourneyMap show: Biome.getName() is the translation key biome.<namespace>.<path>
                    String name = b.getBiomeName();
                    var id = BiomeBridge1122.modernId(b);
                    org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyLang.biomeName(id.getNamespace(), id.getPath(), name);
                }
            }
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Could not list the mod biomes: {}", e.toString());
        }
        return out;
    }

    /** The mod biomes registered by now, in their data pack form (LateBiomes). */
    public static Map<ResourceLocation, Supplier<JsonObject>> registered() {
        Map<ResourceLocation, Supplier<JsonObject>> out = new java.util.LinkedHashMap<>();
        for (Biome b : modBiomes()) out.putIfAbsent(BiomeBridge1122.modernId(b), () -> biomeJson(b));
        return out;
    }

    /** These ids stand for new biome objects. */
    public static void forget(java.util.Set<ResourceLocation> ids) {
        byId = null;
        BiomeBridge1122.forget(ids);
    }

    private static boolean validId(ResourceLocation id) {
        return id != null && ResourceLocation.isValidNamespace(id.getNamespace()) && ResourceLocation.isValidPath(id.getPath());
    }

    public static void contribute(Map<String, Supplier<byte[]>> out) {
        int n = 0;
        // biomes the default overworld places (BiomeManager lists): they keep their analog's vanilla features and carvers and decorate through the legacy decorator
        Map<ResourceLocation, String> placed = new java.util.HashMap<>();
        try {
            for (var e : LegacyBiomeClimate1122.entries()) placed.put(e.biome().location(), e.analog().location().getPath());
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Could not read the overworld biome placement: {}", e.toString());
        }
        for (Biome b : modBiomes()) {
            try {
                ResourceLocation id = BiomeBridge1122.modernId(b);
                if (org.kylebeep.legacyconnector.core.worldgen.LateBiomes.isLate(id)) continue; // its mod makes it again with its world
                JsonObject biome = biomeJson(b);
                if (placed.containsKey(id)) inheritAnalog(biome, placed.get(id), b.decorator == null || b.decorator.generateFalls);
                byte[] bytes = biome.toString().getBytes(StandardCharsets.UTF_8);
                out.put("data/" + id.getNamespace() + "/worldgen/biome/" + id.getPath() + ".json", () -> bytes);
                n++;
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Could not generate the biome {}: {}", b.getRegistryName(), e.toString());
            }
        }
        if (n > 0) LOG.info("1.12.2: generated {} mod biome(s)", n);
        // as for 1.7.10: a biome of the default overworld joins every biome tag of its vanilla analog (is_overworld, has_structure/mineshaft,
        // NeoForge's climate tags), so vanilla structures, spawns and other mods' biome modifiers reach it
        Map<String, String> templates = new java.util.LinkedHashMap<>();
        placed.forEach((id, analog) -> templates.put(id.toString(), "minecraft:" + analog));
        if (!templates.isEmpty()) org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyBiomes.contributeTags(out, templates);
        java.util.Set<String> villages = new java.util.TreeSet<>();
        for (Biome b : legacyconnector.v1_12_2.net.minecraft.world.gen.structure.MapGenVillage.VILLAGE_SPAWN_BIOMES) if (b != null) villages.add(BiomeBridge1122.modernId(b).toString());
        org.kylebeep.legacyconnector.core.worldgen.VillageBiomes.contribute(out, templates, villages,
                java.util.List.of("minecraft:plains", "minecraft:desert", "minecraft:savanna", "minecraft:taiga"));
    }

    /**
     * A mod biome that generates in the default overworld: the vanilla analog's features (ores, caves' carvers, plants) with its
     * trees and small plants replaced by the legacy decorator ({@code legacyconnector:legacy_biome}, which also applies the surface blocks): it makes the
     * flowers, mushrooms, reeds and patches of sand, clay and gravel in the mod's own numbers, so the analog's would come on top of them.
     */
    static void inheritAnalog(JsonObject json, String analog, boolean springs) {
        JsonObject template = null;
        String path = "data/minecraft/worldgen/biome/" + analog + ".json";
        for (ClassLoader cl : new ClassLoader[] {net.minecraft.world.level.biome.Biome.class.getClassLoader(), Thread.currentThread().getContextClassLoader()}) {
            if (cl == null) continue;
            try (var in = cl.getResourceAsStream(path)) {
                if (in != null) {
                    template = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                    break;
                }
            } catch (java.io.IOException | RuntimeException ignored) {
                // try the next loader
            }
        }
        if (template == null) {
            LOG.warn("Vanilla biome template {} not found; the mod biome keeps no vanilla features", analog);
            return;
        }
        JsonArray steps = template.getAsJsonArray("features");
        while (steps.size() <= 9) steps.add(new JsonArray());
        JsonArray vegetation = new JsonArray();
        for (var f : steps.get(9).getAsJsonArray()) {
            String id = f.isJsonPrimitive() ? f.getAsString() : "";
            if (!org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeFeature.decoratorMakes(id)) vegetation.add(f);
        }
        vegetation.add("legacyconnector:legacy_biome");
        steps.set(9, vegetation);
        JsonArray ores = new JsonArray();
        for (var f : steps.get(6).getAsJsonArray()) {
            if (!(f.isJsonPrimitive() && f.getAsString().startsWith("minecraft:disk_"))) ores.add(f);
        }
        steps.set(6, ores);
        if (!springs) steps.set(8, new JsonArray());
        flowers(steps);
        json.add("features", steps);
        if (template.has("carvers")) json.add("carvers", template.get("carvers"));
    }

    /** Adds the biome's own flowers for bone meal, see LegacyFlowerFeature. */
    private static void flowers(JsonArray steps) {
        while (steps.size() <= org.kylebeep.legacyconnector.core.worldgen.LegacyFlowerFeature.STEP) steps.add(new JsonArray());
        steps.get(org.kylebeep.legacyconnector.core.worldgen.LegacyFlowerFeature.STEP).getAsJsonArray().add(org.kylebeep.legacyconnector.core.worldgen.LegacyFlowerFeature.ID);
    }

    /** The flowers bone meal finds: BlockGrass asked the world for its biome, and the biome for a flower. */
    public static final org.kylebeep.legacyconnector.core.worldgen.LegacyFlowerFeature.Source FLOWERS = new org.kylebeep.legacyconnector.core.worldgen.LegacyFlowerFeature.Source() {
        @Override
        public boolean plant(net.minecraft.world.level.WorldGenLevel level, net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome, net.minecraft.core.BlockPos pos) {
            var world = WorldBridge1122.wrap(level);
            var at = BlockPos.mcc$of(pos);
            Biome legacy = world.getBiome(at);
            if (!BiomeBridge1122.isModBiome(legacy)) return false;
            legacy.plantFlower(world, world.rand, at);
            return true;
        }

        @Override
        public boolean changed() {
            return Vanilla1122.flowersChanged();
        }

        @Override
        public boolean plantAdded(net.minecraft.world.level.WorldGenLevel level, net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome, net.minecraft.core.BlockPos pos) {
            if (!org.kylebeep.legacyconnector.core.worldgen.LegacyFlowerFeature.gamesOwn(biome)) return false;
            var world = WorldBridge1122.wrap(level);
            var at = BlockPos.mcc$of(pos);
            return world.getBiome(at).mcc$plantAdded(world, world.rand, at);
        }
    };

    static JsonObject biomeJson(Biome b) {
        JsonObject json = new JsonObject();
        float temperature = safe(b::getDefaultTemperature, 0.5F);
        json.addProperty("temperature", temperature);
        json.addProperty("downfall", Math.max(0.0F, Math.min(1.0F, safe(b::getRainfall, 0.5F))));
        boolean rain = true;
        try {
            rain = b.canRain() || b.getEnableSnow();
        } catch (RuntimeException | LinkageError e) {
            // keep rain
        }
        json.addProperty("has_precipitation", rain);
        float chance = safe(b::getSpawningChance, 0.1F);
        if (chance > 0.0F) json.addProperty("creature_spawn_probability", Math.min(0.9999999F, chance));

        JsonObject effects = new JsonObject();
        effects.addProperty("fog_color", 12638463);
        int water = safeInt(b::getWaterColorMultiplier, 0xFFFFFF);
        // 1.12 water textures are blue and multiplied by this (white = unchanged); 1.21 textures are grey and tinted by it
        effects.addProperty("water_color", org.kylebeep.legacyconnector.core.worldgen.LegacyClimate.modernWater(water));
        effects.addProperty("water_fog_color", 329011);
        effects.addProperty("sky_color", safeInt(() -> b.getSkyColorByTemp(temperature), 0x78A7FF) & 0xFFFFFF);
        colours(effects, b);
        json.add("effects", effects);

        json.add("spawners", spawners(b));
        json.add("spawn_costs", new JsonObject());
        JsonArray features = new JsonArray();
        for (int i = 0; i < STEPS; i++) features.add(new JsonArray());
        flowers(features);
        json.add("features", features);
        var carvers = new com.google.gson.JsonObject();
        carvers.add("air", new JsonArray());
        json.add("carvers", carvers); // required by the 1.21 biome codec; the mod's own generator carves
        return json;
    }

    /** The legacy spawn lists as modern spawners (mob categories keyed by their serialized names). */
    private static JsonObject spawners(Biome b) {
        Map<String, JsonArray> byCategory = new LinkedHashMap<>();
        for (EnumCreatureType type : EnumCreatureType.values()) {
            List<Biome.SpawnListEntry> list;
            try {
                list = b.getSpawnableList(type);
            } catch (RuntimeException | LinkageError e) {
                continue;
            }
            if (list == null) continue;
            for (Biome.SpawnListEntry e : List.copyOf(list)) {
                if (e == null || e.entityClass == null || e.itemWeight <= 0) continue;
                Hosts1122.Info info = Hosts1122.info(e.entityClass);
                EntityType<?> et = info != null ? info.type() : VanillaEntities1122.mcc$modernTypeOf(e.entityClass);
                if (et == null) continue;
                var category = Spawns1122.mobCategory(type);
                if (info != null) Spawns1122.adoptCategory(et, type);
                ResourceLocation typeId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(et);
                int min = Math.max(1, e.minGroupCount);
                JsonObject spawn = new JsonObject();
                spawn.addProperty("type", typeId.toString());
                spawn.addProperty("weight", e.itemWeight);
                spawn.addProperty("minCount", min);
                spawn.addProperty("maxCount", Math.max(min, e.maxGroupCount));
                byCategory.computeIfAbsent(category.getName(), k -> new JsonArray()).add(spawn);
            }
        }
        JsonObject out = new JsonObject();
        byCategory.forEach(out::add);
        return out;
    }

    private static float safe(Supplier<Float> s, float fallback) {
        try {
            Float v = s.get();
            return v == null ? fallback : v;
        } catch (RuntimeException | LinkageError e) {
            return fallback;
        }
    }

    /** The biome's own grass and foliage colour; the colour map's is left to the client (a dedicated server has no map: every such biome came out black). */
    static void colours(JsonObject effects, Biome b) {
        double t = Math.max(0.0F, Math.min(1.0F, safe(b::getDefaultTemperature, 0.5F))), r = Math.max(0.0F, Math.min(1.0F, safe(b::getRainfall, 0.5F)));
        int mapGrass = legacyconnector.v1_12_2.net.minecraft.world.ColorizerGrass.getGrassColor(t, r);
        int mapFoliage = legacyconnector.v1_12_2.net.minecraft.world.ColorizerFoliage.getFoliageColor(t, r);
        BlockPos at = new BlockPos(0, 64, 0);
        boolean own = org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.overrides(b.getClass(), "getGrassColorAtPos", BlockPos.class);
        org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeColors.write(effects, safeInt(() -> b.getGrassColorAtPos(at), mapGrass), mapGrass,
                safeInt(() -> b.getFoliageColorAtPos(at), mapFoliage), mapFoliage, b.mcc$grassModifier(own));
    }

    private static int safeInt(IntSupplier s, int fallback) {
        try {
            // without the BiomeEvent listeners, which are asked as the colour is drawn (BiomeColors1122)
            return org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeColors.probe(s::getAsInt).value();
        } catch (RuntimeException | LinkageError e) {
            return fallback;
        }
    }

    // ------------------------------------------------------------------ decoration in the default overworld

    private static final java.util.concurrent.atomic.AtomicInteger DECORATED = new java.util.concurrent.atomic.AtomicInteger();
    private static volatile Map<ResourceLocation, Biome> byId;

    public static void registerDecoration() {
        org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeFeature.addHook(LegacyBiomes1122::decorate);
        org.kylebeep.legacyconnector.core.worldgen.LegacyFlowerFeature.addSource(FLOWERS);
    }

    /** O(1): chunk generation asks for this per column; the registries are final once the first chunk generates, so the map is built once. */
    private static Biome byModernId(ResourceLocation id) {
        Map<ResourceLocation, Biome> m = byId;
        if (m == null) {
            synchronized (LegacyBiomes1122.class) {
                m = byId;
                if (m == null) {
                    Map<ResourceLocation, Biome> built = new java.util.HashMap<>();
                    for (Biome b : modBiomes()) built.put(BiomeBridge1122.modernId(b), b);
                    byId = m = built;
                }
            }
        }
        return m.get(id);
    }

    /** The mod biome a chunk is decorated as (the one at its centre), or null. */
    private static Biome chunkBiome(net.minecraft.world.level.WorldGenLevel level, int chunkX, int chunkZ) {
        int cx = (chunkX << 4) + 8;
        int cz = (chunkZ << 4) + 8;
        var center = new net.minecraft.core.BlockPos(cx, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, cx, cz), cz);
        return level.getBiome(center).unwrapKey().map(k -> byModernId(k.location())).orElse(null);
    }

    /** Whether the chunk is decorated as a mod biome: its decorator posts the decoration events then. */
    static boolean isLegacyChunk(net.minecraft.world.level.WorldGenLevel level, int chunkX, int chunkZ) {
        return chunkBiome(level, chunkX, chunkZ) != null;
    }

    /** What GenLayer-placed mod biomes got in 1.12: the surface blocks of genTerrainBlocks, then the biome's decorator for the chunk. */
    private static boolean decorate(net.minecraft.world.level.levelgen.feature.FeaturePlaceContext<net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration> ctx) {
        net.minecraft.world.level.WorldGenLevel level = ctx.level();
        net.minecraft.core.BlockPos origin = ctx.origin();
        int chunkX = origin.getX() >> 4;
        int chunkZ = origin.getZ() >> 4;
        surfaces(level, chunkX, chunkZ);
        Biome legacy = chunkBiome(level, chunkX, chunkZ);
        if (legacy == null) return false;
        if (DECORATED.incrementAndGet() <= 5) LOG.info("1.12.2 overworld decoration of chunk {} {} in {}", chunkX, chunkZ, BiomeBridge1122.modernId(legacy));
        try (var step = WorldBridge1122.generation(level)) {
            legacyconnector.v1_12_2.net.minecraft.world.World world = step.world();
            legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk.mcc$beginPopulating(chunkX, chunkZ);
            try {
                // ChunkGeneratorOverworld.populate's seeding
                java.util.Random rand = new java.util.Random(level.getSeed());
                long a = rand.nextLong() / 2L * 2L + 1L;
                long b = rand.nextLong() / 2L * 2L + 1L;
                rand.setSeed((long) chunkX * a + (long) chunkZ * b ^ level.getSeed());
                decorateLocked(legacy, world, rand, new BlockPos(chunkX << 4, 0, chunkZ << 4));
            } finally {
                legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk.mcc$endPopulating();
            }
        }
        return true;
    }

    /** The ground of the chunk's mod biomes: every column has its own biome's, as ChunkGeneratorOverworld.replaceBiomeBlocks did it. */
    private static void surfaces(net.minecraft.world.level.WorldGenLevel level, int chunkX, int chunkZ) {
        var at = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (Biome legacy : OwnSurface.kinds(chunkX, chunkZ, (x, z) -> level.getBiome(at.set(x,
                level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1, z)).unwrapKey().map(k -> byModernId(k.location())).orElse(null))) {
            var own = new byte[1][];
            if (hasOwnSurface(legacy)) {
                var ground = OwnSurface.of(level, p -> level.getBiome(p).unwrapKey().map(k -> byModernId(k.location()) == legacy).orElse(false));
                try (var step = WorldBridge1122.generation(level)) {
                    var world = step.world();
                    org.kylebeep.legacyconnector.core.LegacyModLocks.generation(org.kylebeep.legacyconnector.core.LegacyModLocks.of(legacy),
                            () -> own[0] = ownSurface(legacy, world, level.getSeed(), chunkX, chunkZ, ground));
                }
            }
            applySurface(level, chunkX, chunkZ, legacy, own[0]);
        }
    }

    /**
     * The biome's decoration under its mod's lock, as the mod's world generators run. A biome has one decorator object, which keeps the chunk it decorates in its
     * fields and refuses a second chunk while it runs: with several generation workers (C2ME) the second chunk was left bare or got the first one's position.
     */
    static void decorateLocked(Biome legacy, legacyconnector.v1_12_2.net.minecraft.world.World world, java.util.Random rand, BlockPos pos) {
        org.kylebeep.legacyconnector.core.LegacyModLocks.generation(org.kylebeep.legacyconnector.core.LegacyModLocks.of(legacy), () -> legacy.decorate(world, rand, pos));
    }

    /** The noise 1.12.2's generator gave the surface passes, for one world. */
    private record SurfaceNoise(long seed, legacyconnector.v1_12_2.net.minecraft.world.gen.NoiseGeneratorPerlin noise) {}

    private static volatile SurfaceNoise surfaceNoise;
    private static final java.util.Set<Class<?>> SURFACE_FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    static boolean hasOwnSurface(Biome legacy) {
        try {
            return org.kylebeep.legacyconnector.util.Declared.publicOwner(legacy.getClass(), "genTerrainBlocks", legacyconnector.v1_12_2.net.minecraft.world.World.class,
                    java.util.Random.class, legacyconnector.v1_12_2.net.minecraft.world.chunk.ChunkPrimer.class, int.class, int.class, double.class) != Biome.class;
        } catch (NoSuchMethodException | LinkageError e) {
            return false;
        }
    }

    /**
     * Runs the biome's own {@code genTerrainBlocks} over its columns of the chunk, as ChunkGeneratorOverworld.replaceBiomeBlocks did: many biomes choose their
     * ground only there. Answers the columns it did, as {@link OwnSurface#has} reads them, null for none: the others (the pass failed, or a mountain above the
     * old height) get the ground of the biome's fields.
     */
    static byte[] ownSurface(Biome legacy, legacyconnector.v1_12_2.net.minecraft.world.World world, long seed, int chunkX, int chunkZ, OwnSurface.Ground ground) {
        byte[] bare = OwnSurface.bare(ground, chunkX, chunkZ);
        if (bare == null) return null;
        var noise = surfaceNoise;
        if (noise == null || noise.seed() != seed) {
            var seeded = new java.util.Random(seed);
            // the generator made three other noises from the same numbers first
            for (int octaves : new int[] {16, 16, 8}) new legacyconnector.v1_12_2.net.minecraft.world.gen.NoiseGeneratorOctaves(seeded, octaves);
            surfaceNoise = noise = new SurfaceNoise(seed, new legacyconnector.v1_12_2.net.minecraft.world.gen.NoiseGeneratorPerlin(seeded, 4));
        }
        var stone = legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE;
        var water = legacyconnector.v1_12_2.net.minecraft.init.Blocks.WATER;
        var primer = new legacyconnector.v1_12_2.net.minecraft.world.chunk.ChunkPrimer();
        for (int i = 0; i < bare.length; i++) {
            // the primer's order is the same
            if (bare[i] == OwnSurface.STONE) primer.setBlockState(i, stone.getDefaultState());
            else if (bare[i] == OwnSurface.WATER) primer.setBlockState(i, water.getDefaultState());
        }
        var rand = new java.util.Random(chunkX * 341873128712L + chunkZ * 132897987541L);
        try {
            for (int dz = 0; dz < 16; dz++) {
                for (int dx = 0; dx < 16; dx++) {
                    if (!OwnSurface.has(bare, dx, dz)) continue;
                    int x = (chunkX << 4) + dx, z = (chunkZ << 4) + dz;
                    double depth = noise.noise().getRegion(null, x, z, 1, 1, 0.0625D, 0.0625D, 1.0D)[0];
                    // the game's own mix: the chunk's corner is right, the place inside the chunk is swapped, and the pass swaps it back
                    legacy.genTerrainBlocks(world, rand, primer, (chunkX << 4) + dz, (chunkZ << 4) + dx, depth);
                }
            }
        } catch (RuntimeException | LinkageError e) {
            if (SURFACE_FAILED.add(legacy.getClass())) LOG.warn("The surface pass of biome {} failed, its top and filler blocks are used: {}", BiomeBridge1122.modernId(legacy), e.toString());
            return null;
        }
        OwnSurface.write(ground, chunkX, chunkZ, bare, (dx, y, dz) -> {
            byte was = bare[OwnSurface.index(dx, y, dz)];
            var state = primer.getBlockState(dx, y, dz);
            if (state == null || state.getMaterial() == legacyconnector.v1_12_2.net.minecraft.block.material.Material.AIR) {
                return was == OwnSurface.AIR ? null : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
            }
            var block = state.getBlock();
            if (block == legacyconnector.v1_12_2.net.minecraft.init.Blocks.BEDROCK || was == OwnSurface.STONE && block == stone && block.getMetaFromState(state) == 0
                    || was == OwnSurface.WATER && block == water) return null;
            return StatesBridge1122.toModern(state);
        });
        return bare;
    }

    /** The legacy biome's topBlock/fillerBlock replace the vanilla grass/dirt in its columns: genTerrainBlocks of a biome that does not override it. */
    private static void applySurface(net.minecraft.world.level.WorldGenLevel level, int chunkX, int chunkZ, Biome legacy, byte[] done) {
        var top = legacy.topBlock == null ? null : StatesBridge1122.toModern(legacy.topBlock);
        var filler = legacy.fillerBlock == null ? null : StatesBridge1122.toModern(legacy.fillerBlock);
        var grass = net.minecraft.world.level.block.Blocks.GRASS_BLOCK;
        var dirt = net.minecraft.world.level.block.Blocks.DIRT;
        if ((top == null || top.is(grass)) && (filler == null || filler.is(dirt))) return;
        var pos = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                if (done != null && OwnSurface.has(done, dx, dz)) continue;
                int x = (chunkX << 4) + dx;
                int z = (chunkZ << 4) + dz;
                int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
                pos.set(x, y, z);
                if (level.getBiome(pos).unwrapKey().map(k -> byModernId(k.location()) != legacy).orElse(true)) continue;
                for (int depth = 0; depth < 4; depth++, pos.move(0, -1, 0)) {
                    var s = level.getBlockState(pos);
                    if (depth == 0 && top != null && s.is(grass)) {
                        level.setBlock(pos, top, 2);
                    } else if (filler != null && (s.is(dirt) || s.is(grass))) {
                        level.setBlock(pos, filler, 2);
                    } else if (depth > 0) {
                        break;
                    }
                }
            }
        }
    }
}
