package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import java.util.Optional;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.biome.EndBiomes;
import net.minecraft.data.worldgen.biome.NetherBiomes;
import net.minecraft.data.worldgen.biome.OverworldBiomes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.sounds.Music;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * 1.19.2's vanilla biome builders ({@code OverworldBiomes.jungle()}, {@code NetherBiomes.crimsonForest()}, ...) read the built-in feature registries;
 * 1.19.3 made those registries data and the builders take the placed feature and carver lookups. Mods used them as biome placeholders
 * ({@code BIOMES.register("x", OverworldBiomes::theVoid)}, the real biome coming from their data) or as a base for their own. The lookups are the loaded
 * world's; before a world exists, references by key into the stand-in of 1.19.2's built-in registry ({@link BuiltinRegistries1192#referenceLookup}), which
 * name the feature the way the biome's data names it.
 * Rows: {@code forward/1.19.2/mc-calls.tsv}, generated from both versions' builders.
 */
public final class Biomes1192 {
    private Biomes1192() {}

    static HolderGetter<PlacedFeature> placed() {
        return lookup(Registries.PLACED_FEATURE);
    }

    static HolderGetter<ConfiguredWorldCarver<?>> carvers() {
        return lookup(Registries.CONFIGURED_CARVER);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <T> HolderGetter<T> lookup(ResourceKey<? extends Registry<? extends T>> key) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            Optional<? extends HolderGetter<T>> world = (Optional) server.registryAccess().lookup((ResourceKey) key);
            if (world.isPresent()) return world.get();
        }
        // before a world: references into 1.19.2's built-in registry (its stand-in), written by id when the biome becomes data
        return BuiltinRegistries1192.referenceLookup(key);
    }

    /**
     * 1.19.2's {@code OverworldBiomes.biome(precipitation, temperature, downfall, spawns, generation, music)} (private, reached through an access
     * widener or invoker): the plain overworld biome with vanilla's water and fog colours and the sky colour of its temperature. 1.19.4 replaced the
     * precipitation with a flag and the method is private on 1.21.1, so it is built here the same way.
     */
    public static Biome overworldBiome(Biome.Precipitation precipitation, float temperature, float downfall, MobSpawnSettings.Builder spawns,
            BiomeGenerationSettings.Builder generation, Music music) {
        return overworldBiome(precipitation, temperature, downfall, 4159204, 329011, spawns, generation, music);
    }

    /** {@code OverworldBiomes.biome(precipitation, temperature, downfall, waterColor, waterFogColor, spawns, generation, music)} (1.19.2). */
    public static Biome overworldBiome(Biome.Precipitation precipitation, float temperature, float downfall, int waterColor, int waterFogColor,
            MobSpawnSettings.Builder spawns, BiomeGenerationSettings.Builder generation, Music music) {
        return new Biome.BiomeBuilder()
                .hasPrecipitation(precipitation != Biome.Precipitation.NONE)
                .temperature(temperature)
                .downfall(downfall)
                .specialEffects(new net.minecraft.world.level.biome.BiomeSpecialEffects.Builder()
                        .waterColor(waterColor)
                        .waterFogColor(waterFogColor)
                        .fogColor(12638463)
                        .skyColor(skyColor(temperature))
                        .ambientMoodSound(net.minecraft.world.level.biome.AmbientMoodSettings.LEGACY_CAVE_SETTINGS)
                        .backgroundMusic(music)
                        .build())
                .mobSpawnSettings(spawns.build())
                .generationSettings(generation.build())
                .build();
    }

    /** Vanilla's sky colour for a temperature ({@code OverworldBiomes.calculateSkyColor}, protected on 1.21.1). */
    static int skyColor(float temperature) {
        float f = net.minecraft.util.Mth.clamp(temperature / 3.0F, -1.0F, 1.0F);
        return net.minecraft.util.Mth.hsvToRgb(0.62222224F - f * 0.05F, 0.5F + f * 0.1F, 1.0F);
    }

    /** {@code OverworldBiomes.meadow()}: 1.20 made it {@code meadowOrCherryGrove(..., false)}. */
    public static Biome overworldMeadow() {
        return OverworldBiomes.meadowOrCherryGrove(placed(), carvers(), false);
    }

    public static Biome overworldOldGrowthTaiga(boolean isSpruce) {
        return OverworldBiomes.oldGrowthTaiga(placed(), carvers(), isSpruce);
    }

    public static Biome overworldSparseJungle() {
        return OverworldBiomes.sparseJungle(placed(), carvers());
    }

    public static Biome overworldJungle() {
        return OverworldBiomes.jungle(placed(), carvers());
    }

    public static Biome overworldBambooJungle() {
        return OverworldBiomes.bambooJungle(placed(), carvers());
    }

    public static Biome overworldWindsweptHills(boolean isForest) {
        return OverworldBiomes.windsweptHills(placed(), carvers(), isForest);
    }

    /**
     * 1.19.2 {@code OverworldBiomes.baseOceanGeneration()} (public then, private and with the lookups since 1.19.3; made public by the access
     * transformer): the ocean generation settings a mod builds its own ocean biome on (BYG's invoker).
     */
    public static BiomeGenerationSettings.Builder overworldBaseOceanGeneration() {
        return OverworldBiomes.baseOceanGeneration(placed(), carvers());
    }

    public static Biome overworldDesert() {
        return OverworldBiomes.desert(placed(), carvers());
    }

    public static Biome overworldPlains(boolean isSunflowerPlains, boolean isCold, boolean isIceSpikes) {
        return OverworldBiomes.plains(placed(), carvers(), isSunflowerPlains, isCold, isIceSpikes);
    }

    public static Biome overworldMushroomFields() {
        return OverworldBiomes.mushroomFields(placed(), carvers());
    }

    public static Biome overworldSavanna(boolean isShatteredSavanna, boolean isPlateau) {
        return OverworldBiomes.savanna(placed(), carvers(), isShatteredSavanna, isPlateau);
    }

    public static Biome overworldBadlands(boolean trees) {
        return OverworldBiomes.badlands(placed(), carvers(), trees);
    }

    public static Biome overworldColdOcean(boolean isDeep) {
        return OverworldBiomes.coldOcean(placed(), carvers(), isDeep);
    }

    public static Biome overworldOcean(boolean isDeep) {
        return OverworldBiomes.ocean(placed(), carvers(), isDeep);
    }

    public static Biome overworldLukeWarmOcean(boolean isDeep) {
        return OverworldBiomes.lukeWarmOcean(placed(), carvers(), isDeep);
    }

    public static Biome overworldWarmOcean() {
        return OverworldBiomes.warmOcean(placed(), carvers());
    }

    public static Biome overworldFrozenOcean(boolean isDeep) {
        return OverworldBiomes.frozenOcean(placed(), carvers(), isDeep);
    }

    public static Biome overworldForest(boolean isBirchForest, boolean tallBirchTrees, boolean isFlowerForest) {
        return OverworldBiomes.forest(placed(), carvers(), isBirchForest, tallBirchTrees, isFlowerForest);
    }

    public static Biome overworldTaiga(boolean isCold) {
        return OverworldBiomes.taiga(placed(), carvers(), isCold);
    }

    public static Biome overworldDarkForest() {
        return OverworldBiomes.darkForest(placed(), carvers());
    }

    public static Biome overworldSwamp() {
        return OverworldBiomes.swamp(placed(), carvers());
    }

    public static Biome overworldMangroveSwamp() {
        return OverworldBiomes.mangroveSwamp(placed(), carvers());
    }

    public static Biome overworldRiver(boolean isCold) {
        return OverworldBiomes.river(placed(), carvers(), isCold);
    }

    public static Biome overworldBeach(boolean isCold, boolean isStony) {
        return OverworldBiomes.beach(placed(), carvers(), isCold, isStony);
    }

    public static Biome overworldTheVoid() {
        return OverworldBiomes.theVoid(placed(), carvers());
    }

    public static Biome overworldFrozenPeaks() {
        return OverworldBiomes.frozenPeaks(placed(), carvers());
    }

    public static Biome overworldJaggedPeaks() {
        return OverworldBiomes.jaggedPeaks(placed(), carvers());
    }

    public static Biome overworldStonyPeaks() {
        return OverworldBiomes.stonyPeaks(placed(), carvers());
    }

    public static Biome overworldSnowySlopes() {
        return OverworldBiomes.snowySlopes(placed(), carvers());
    }

    public static Biome overworldGrove() {
        return OverworldBiomes.grove(placed(), carvers());
    }

    public static Biome overworldLushCaves() {
        return OverworldBiomes.lushCaves(placed(), carvers());
    }

    public static Biome overworldDripstoneCaves() {
        return OverworldBiomes.dripstoneCaves(placed(), carvers());
    }

    public static Biome overworldDeepDark() {
        return OverworldBiomes.deepDark(placed(), carvers());
    }

    public static Biome netherNetherWastes() {
        return NetherBiomes.netherWastes(placed(), carvers());
    }

    public static Biome netherSoulSandValley() {
        return NetherBiomes.soulSandValley(placed(), carvers());
    }

    public static Biome netherBasaltDeltas() {
        return NetherBiomes.basaltDeltas(placed(), carvers());
    }

    public static Biome netherCrimsonForest() {
        return NetherBiomes.crimsonForest(placed(), carvers());
    }

    public static Biome netherWarpedForest() {
        return NetherBiomes.warpedForest(placed(), carvers());
    }

    public static Biome endEndBarrens() {
        return EndBiomes.endBarrens(placed(), carvers());
    }

    public static Biome endTheEnd() {
        return EndBiomes.theEnd(placed(), carvers());
    }

    public static Biome endEndMidlands() {
        return EndBiomes.endMidlands(placed(), carvers());
    }

    public static Biome endEndHighlands() {
        return EndBiomes.endHighlands(placed(), carvers());
    }

    public static Biome endSmallEndIslands() {
        return EndBiomes.smallEndIslands(placed(), carvers());
    }
}
