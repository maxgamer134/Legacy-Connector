package org.kylepitcock.legacyconnector.v1_18_2.world;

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
public class BiomeLoading1182 extends Event implements org.kylepitcock.legacyconnector.v1_20_1.ContainedLegacyEvent {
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

    /** The biome whose generation builder this is, while biomes load; null for another builder. */
    public static ResourceLocation biomeOf(Object generationBuilder) {
        return BIOME_OF.get(GenerationSettingsBuilder1182.unwrap(generationBuilder));
    }

    public ResourceLocation getName() {
        return name;
    }

    public Biome.ClimateSettings getClimate() {
        return builder.getClimateSettings().build();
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

    /** Forge's builder, a game {@code Builder} as in Forge 1.16-1.18 ({@link GenerationSettingsBuilder1182}), adding to the modifier's builder. */
    public GenerationSettingsBuilder1182 getGeneration() {
        if (generation == null) generation = new GenerationSettingsBuilder1182(builder.getGenerationSettings());
        return generation;
    }

    public MobSpawnSettingsBuilder getSpawns() {
        return builder.getMobSpawnSettings();
    }
}
