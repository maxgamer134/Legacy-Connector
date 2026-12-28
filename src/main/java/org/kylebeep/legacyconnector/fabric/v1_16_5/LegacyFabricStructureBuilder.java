package org.kylebeep.legacyconnector.fabric.v1_16_5;

import com.google.common.collect.ImmutableMap;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import org.kylebeep.legacyconnector.v1_16_5.world.Structures1165;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.ConfiguredStructureFeature1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeatureConfiguration1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureSettings1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.Structures1171;

/**
 * Fabric API 1.16.5's {@code FabricStructureBuilder}: what a Forge mod of that version does by hand (the structure feature registered, its name, step,
 * spacing, superflat form and terrain adaption entered in the game's static maps). Each goes where the layer keeps it for the Forge lane
 * ({@code StructureFeature1171}), so the structure sets and structures come out of the same data pack path.
 */
public final class LegacyFabricStructureBuilder<C extends FeatureConfiguration, S extends StructureFeature1171<C>> {
    private final Identifier id;
    private final S structure;
    private GenerationStep.Decoration step;
    private StructureFeatureConfiguration1171 grid;
    private ConfiguredStructureFeature1171<?> flat;
    private boolean adjustsSurface;

    private LegacyFabricStructureBuilder(Identifier id, S structure) {
        this.id = id;
        this.structure = structure;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static LegacyFabricStructureBuilder create(Identifier id, StructureFeature1171 structure) {
        return new LegacyFabricStructureBuilder(id, structure);
    }

    public LegacyFabricStructureBuilder<C, S> step(GenerationStep.Decoration step) {
        this.step = step;
        return this;
    }

    public LegacyFabricStructureBuilder<C, S> defaultConfig(StructureFeatureConfiguration1171 grid) {
        this.grid = grid;
        return this;
    }

    public LegacyFabricStructureBuilder<C, S> defaultConfig(int spacing, int separation, int salt) {
        return defaultConfig(new StructureFeatureConfiguration1171(spacing, separation, salt));
    }

    public LegacyFabricStructureBuilder<C, S> superflatFeature(ConfiguredStructureFeature1171<?> configured) {
        this.flat = configured;
        return this;
    }

    @SuppressWarnings("unchecked")
    public LegacyFabricStructureBuilder<C, S> superflatFeature(FeatureConfiguration config) {
        return superflatFeature(structure.configured((C) config));
    }

    public LegacyFabricStructureBuilder<C, S> adjustsSurface() {
        this.adjustsSurface = true;
        return this;
    }

    public StructureFeature1171<C> register() {
        if (step == null) throw new NullPointerException("Structure " + id + " does not have a decoration step");
        if (grid == null) throw new NullPointerException("Structure " + id + " does not have a default config");
        Registry.register(BuiltInRegistries.STRUCTURE_TYPE, id, structure);
        StructureFeature1171.STRUCTURES_REGISTRY.put(id.toString(), structure);
        StructureFeature1171.STEP.put(structure, step);
        StructureSettings1171.DEFAULTS = ImmutableMap.<StructureFeature1171<?>, StructureFeatureConfiguration1171>builder()
                .putAll(StructureSettings1171.DEFAULTS).put(structure, grid).buildKeepingLast();
        Structures1171.addDefaultGrid(structure, grid);
        if (flat != null) Structures1165.flatStructureFeatures().put(structure, flat);
        if (adjustsSurface) { // a mod may have put a list that takes no additions in the field's place
            var adapting = new java.util.ArrayList<>(StructureFeature1171.NOISE_AFFECTING_FEATURES);
            adapting.add(structure);
            StructureFeature1171.NOISE_AFFECTING_FEATURES = adapting;
        }
        return structure;
    }
}
