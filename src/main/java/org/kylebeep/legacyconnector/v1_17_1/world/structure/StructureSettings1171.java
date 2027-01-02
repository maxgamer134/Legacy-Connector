package org.kylebeep.legacyconnector.v1_17_1.world.structure;

import com.google.common.collect.ImmutableMap;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * 1.17.1's {@code StructureSettings}: the placement grid of each structure feature. Mods add theirs to {@link #DEFAULTS} (replacing the map); 1.21.1
 * places a structure through its structure set, which the layer writes from these grids ({@link Structures1171}). The settings of one generator
 * ({@code generator.getSettings()}) are one object per noise settings, else one shared instance: what a mod writes into them while a world loads reaches that level (RuntimeGrids1165).
 */
public class StructureSettings1171 {
    /**
     * 1.16's {@code DimensionStructuresSettings.DEFAULTS}: the grid of each vanilla feature (spacing, separation, salt, as 1.16.5 had them). A generator
     * that places structures itself (its own {@code createStructures}, e.g. a world type's) reads these grids; the world's own structures keep 1.21.1's
     * structure sets.
     */
    public static ImmutableMap<StructureFeature1171<?>, StructureFeatureConfiguration1171> DEFAULTS = ImmutableMap.<StructureFeature1171<?>, StructureFeatureConfiguration1171>builder()
            .put(StructureFeature1171.VILLAGE, new StructureFeatureConfiguration1171(32, 8, 10387312))
            .put(StructureFeature1171.DESERT_PYRAMID, new StructureFeatureConfiguration1171(32, 8, 14357617))
            .put(StructureFeature1171.IGLOO, new StructureFeatureConfiguration1171(32, 8, 14357618))
            .put(StructureFeature1171.JUNGLE_TEMPLE, new StructureFeatureConfiguration1171(32, 8, 14357619))
            .put(StructureFeature1171.SWAMP_HUT, new StructureFeatureConfiguration1171(32, 8, 14357620))
            .put(StructureFeature1171.PILLAGER_OUTPOST, new StructureFeatureConfiguration1171(32, 8, 165745296))
            .put(StructureFeature1171.STRONGHOLD, new StructureFeatureConfiguration1171(1, 0, 0))
            .put(StructureFeature1171.OCEAN_MONUMENT, new StructureFeatureConfiguration1171(32, 5, 10387313))
            .put(StructureFeature1171.END_CITY, new StructureFeatureConfiguration1171(20, 11, 10387313))
            .put(StructureFeature1171.WOODLAND_MANSION, new StructureFeatureConfiguration1171(80, 20, 10387319))
            .put(StructureFeature1171.BURIED_TREASURE, new StructureFeatureConfiguration1171(1, 0, 0))
            .put(StructureFeature1171.MINESHAFT, new StructureFeatureConfiguration1171(1, 0, 0))
            .put(StructureFeature1171.RUINED_PORTAL, new StructureFeatureConfiguration1171(40, 15, 34222645))
            .put(StructureFeature1171.SHIPWRECK, new StructureFeatureConfiguration1171(24, 4, 165745295))
            .put(StructureFeature1171.OCEAN_RUIN, new StructureFeatureConfiguration1171(20, 8, 14357621))
            .put(StructureFeature1171.BASTION_REMNANT, new StructureFeatureConfiguration1171(27, 4, 30084232))
            .put(StructureFeature1171.NETHER_BRIDGE, new StructureFeatureConfiguration1171(27, 4, 30084232))
            .put(StructureFeature1171.NETHER_FOSSIL, new StructureFeatureConfiguration1171(2, 1, 14357921))
            .build();

    /** The numbers above as 1.16.5 and 1.17.1 had them, whatever mods make of {@link #DEFAULTS}. */
    static final ImmutableMap<StructureFeature1171<?>, StructureFeatureConfiguration1171> VANILLA = DEFAULTS;

    /** 1.16's and 1.17's default stronghold rings (distance 32, spread 3, 128 strongholds). */
    public static final StrongholdConfiguration1171 DEFAULT_STRONGHOLD = new StrongholdConfiguration1171(32, 3, 128);

    /**
     * The settings as data: the stronghold rings and the grids of the features registered by name ({@link StructureFeature1171#STRUCTURES_REGISTRY});
     * a feature without a name is left out when written.
     */
    public static final Codec<StructureSettings1171> CODEC = RecordCodecBuilder.create(i -> i.group(
            StrongholdConfiguration1171.CODEC.optionalFieldOf("stronghold").forGetter(s -> Optional.ofNullable(s.stronghold)),
            Codec.unboundedMap(Codec.STRING, StructureFeatureConfiguration1171.CODEC).fieldOf("structures").forGetter(StructureSettings1171::byName)
    ).apply(i, StructureSettings1171::fromNames));

    public Map<StructureFeature1171<?>, StructureFeatureConfiguration1171> structureConfig;
    private final StrongholdConfiguration1171 stronghold;

    public StructureSettings1171(boolean withStronghold) {
        this.structureConfig = new HashMap<>(DEFAULTS);
        this.stronghold = withStronghold ? DEFAULT_STRONGHOLD : null;
    }

    /** 1.16's and 1.17's constructor: the stronghold rings (or none) and the grids. */
    public StructureSettings1171(Optional<StrongholdConfiguration1171> stronghold, Map<StructureFeature1171<?>, StructureFeatureConfiguration1171> structureConfig) {
        this.structureConfig = new HashMap<>(structureConfig);
        this.stronghold = stronghold.orElse(null);
    }

    public StructureSettings1171(Map<StructureFeature1171<?>, StructureFeatureConfiguration1171> structureConfig) {
        this.structureConfig = new HashMap<>(structureConfig);
        this.stronghold = DEFAULT_STRONGHOLD;
    }

    /** The stronghold rings, or null when the generator places no strongholds. */
    public StrongholdConfiguration1171 stronghold() {
        return stronghold;
    }

    private Map<String, StructureFeatureConfiguration1171> byName() {
        Map<String, StructureFeatureConfiguration1171> out = new HashMap<>();
        structureConfig.forEach((feature, grid) -> {
            String name = StructureFeature1171.STRUCTURES_REGISTRY.inverse().get(feature);
            if (name != null) out.put(name, grid);
        });
        return out;
    }

    private static StructureSettings1171 fromNames(Optional<StrongholdConfiguration1171> stronghold, Map<String, StructureFeatureConfiguration1171> byName) {
        Map<StructureFeature1171<?>, StructureFeatureConfiguration1171> grids = new HashMap<>();
        byName.forEach((name, grid) -> {
            StructureFeature1171<?> feature = StructureFeature1171.STRUCTURES_REGISTRY.get(name);
            if (feature != null) grids.put(feature, grid);
        });
        return new StructureSettings1171(stronghold, grids);
    }

    public Map<StructureFeature1171<?>, StructureFeatureConfiguration1171> structureConfig() {
        return structureConfig;
    }

    public StructureFeatureConfiguration1171 getConfig(StructureFeature1171<?> feature) {
        return structureConfig.get(feature);
    }
}
