package org.kylebeep.legacyconnector.v1_18_2.world;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.world.ClimateSettingsBuilder;
import net.neoforged.neoforge.common.world.MobSpawnSettingsBuilder;
import net.neoforged.neoforge.common.world.ModifiableBiomeInfo;

/**
 * Forge 1.18.2's {@code BiomeLoadingEvent} (Forge 41 replaced it with biome modifiers): posted on the game bus for every biome while NeoForge applies
 * biome modifiers ({@link Biomes1182.Modifier}, the add phase), so features and spawns a mod adds go into the biome as a native modifier's would. The
 * builders are the modifier's own: changes to the feature and spawn lists take effect directly.
 */
public class BiomeLoading1182 extends Event implements org.kylebeep.legacyconnector.v1_20_1.ContainedLegacyEvent {
    private final ResourceLocation name;
    private final ModifiableBiomeInfo.BiomeInfo.Builder builder;
    private BiomeCategory1182 category;
    private GenerationSettingsBuilder1182 generation;

    /** The biome each generation builder of a loading biome belongs to (1.17 added structures through the builder alone: Structures1171). */
    private static final java.util.Map<Object, ResourceLocation> BIOME_OF = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    public BiomeLoading1182(ResourceLocation name, BiomeCategory1182 category, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        this.name = name;
        this.category = category;
        this.builder = builder;
        BIOME_OF.put(builder.getGenerationSettings(), name);
    }

    /** Depth and scale of an event a mod made itself; null for a biome the game loads (by its id: Biomes1165). */
    private float[] terrain;
    private MobSpawnSettingsBuilder spawns;

    /** Forge 36's constructor, for a mod that makes the event itself: it holds the parts it is given. */
    public BiomeLoading1182(ResourceLocation name, Biome.ClimateSettings climate, BiomeCategory1182 category, float depth, float scale, BiomeSpecialEffects effects,
            GenerationSettingsBuilder1182 generation, MobSpawnSettingsBuilder spawns) {
        this.name = name;
        this.category = category;
        this.builder = ModifiableBiomeInfo.BiomeInfo.Builder.copyOf(new ModifiableBiomeInfo.BiomeInfo(climate, effects, net.minecraft.world.level.biome.BiomeGenerationSettings.EMPTY,
                net.minecraft.world.level.biome.MobSpawnSettings.EMPTY));
        this.terrain = new float[] {depth, scale};
        this.generation = generation;
        this.spawns = spawns;
    }

    public float[] madeTerrain() {
        return terrain;
    }

    /** The biome whose generation builder this is, while biomes load; null for another builder. */
    public static ResourceLocation biomeOf(Object generationBuilder) {
        return BIOME_OF.get(GenerationSettingsBuilder1182.unwrap(generationBuilder));
    }

    public ResourceLocation getName() {
        return name;
    }

    public Biome.ClimateSettings getClimate() {
        Biome.ClimateSettings climate = builder.getClimateSettings().build();
        CLIMATE_OF.put(climate, builder.getClimateSettings());
        return climate;
    }

    /** The climate builders behind the climates {@link #getClimate()} handed out (Forge 36 handed out the biome's own, mutable climate). */
    private static final java.util.Map<Biome.ClimateSettings, ClimateSettingsBuilder> CLIMATE_OF =
            new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /**
     * 1.16 {@code climate.precipitation = ...} on a climate from {@link #getClimate()}: the loading biome rains (or snows) or not. A climate from
     * elsewhere is a record since 1.19.4 and stays as it is.
     */
    public static void setPrecipitation(Biome.ClimateSettings climate, boolean hasPrecipitation) {
        ClimateSettingsBuilder c = climate == null ? null : CLIMATE_OF.get(climate);
        if (c != null) c.setHasPrecipitation(hasPrecipitation);
    }

    public void setClimate(Biome.ClimateSettings climate) {
        ClimateSettingsBuilder c = builder.getClimateSettings();
        c.setHasPrecipitation(climate.hasPrecipitation());
        c.setTemperature(climate.temperature());
        c.setTemperatureModifier(climate.temperatureModifier());
        c.setDownfall(climate.downfall());
    }

    public BiomeCategory1182 getCategory() {
        return category;
    }

    /** Forge 40 let a listener re-categorize the biome for later listeners; the biome itself has no category any more. */
    public void setCategory(BiomeCategory1182 category) {
        this.category = category;
    }

    public BiomeSpecialEffects getEffects() {
        return builder.getSpecialEffects().build();
    }

    /** Replacing the effects wholesale has no counterpart in a biome modifier's builder: the biome keeps its effects. */
    public void setEffects(BiomeSpecialEffects effects) {
        Biomes1182.unsupported("BiomeLoadingEvent.setEffects");
    }

    /** The loading biome's effects as a layer class made them (the colours of a 1.15 mod's biome class). */
    public void layerEffects(BiomeSpecialEffects effects) {
        var b = builder.getSpecialEffects();
        b.skyColor(effects.getSkyColor());
        effects.getGrassColorOverride().ifPresent(b::grassColorOverride);
        effects.getFoliageColorOverride().ifPresent(b::foliageColorOverride);
    }

    /** Values a layer class sets on the loading biome (what a 1.15 mod wrote to the biome's fields); null leaves one as it is. */
    public void layerValues(Float temperature, Float downfall, Boolean precipitation, Integer waterColor, Integer waterFogColor) {
        ClimateSettingsBuilder c = builder.getClimateSettings();
        if (temperature != null) c.setTemperature(temperature);
        if (downfall != null) c.setDownfall(downfall);
        if (precipitation != null) c.setHasPrecipitation(precipitation);
        if (waterColor != null) builder.getSpecialEffects().waterColor(waterColor);
        if (waterFogColor != null) builder.getSpecialEffects().waterFogColor(waterFogColor);
    }

    /** Forge's builder, a game {@code Builder} as in Forge 1.16-1.18 ({@link GenerationSettingsBuilder1182}), adding to the modifier's builder. */
    public GenerationSettingsBuilder1182 getGeneration() {
        if (generation == null) generation = new GenerationSettingsBuilder1182(builder.getGenerationSettings());
        return generation;
    }

    public MobSpawnSettingsBuilder getSpawns() {
        return spawns != null ? spawns : builder.getMobSpawnSettings();
    }
}
