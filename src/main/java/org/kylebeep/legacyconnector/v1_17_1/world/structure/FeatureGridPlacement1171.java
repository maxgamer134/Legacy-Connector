package org.kylebeep.legacyconnector.v1_17_1.world.structure;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192;

/**
 * The placement of a 1.16/1.17 structure whose feature picks its own chunk in a grid cell. 1.16's generator asked the feature
 * ({@code getPotentialFeatureChunk(grid, seed, random, chunkX, chunkZ)}, final there, opened by a mod's access transformer, as Structure Gel's
 * {@code GelStructure} does with its own spacing and offset). This is 1.21.1's random spread with the grid, whose chunk choice is the feature's own
 * override: placement ({@code isPlacementChunk}) and locating (the ring search over {@code getPotentialStructureChunk}) both ask it. Written as
 * {@code legacyconnector:feature_grid} with the structure's id; a structure that is not (or no longer) a 1.17 structure falls back to the spread.
 */
public final class FeatureGridPlacement1171 extends RandomSpreadStructurePlacement {
    /** A random spread's fields and the structure's id; the spread is linear (the feature's own override draws the offset). */
    public static final MapCodec<FeatureGridPlacement1171> CODEC = RecordCodecBuilder.mapCodec(i -> placementCodec(i).and(i.group(
            Codec.intRange(0, 4096).fieldOf("spacing").forGetter(RandomSpreadStructurePlacement::spacing),
            Codec.intRange(0, 4096).fieldOf("separation").forGetter(RandomSpreadStructurePlacement::separation),
            Identifier.CODEC.fieldOf("structure").forGetter(FeatureGridPlacement1171::structure))).apply(i, FeatureGridPlacement1171::new));
    public static final StructurePlacementType<FeatureGridPlacement1171> TYPE = () -> CODEC;
    public static final Identifier TYPE_ID = Identifier.fromNamespaceAndPath("legacyconnector", "feature_grid");

    private final Identifier structure;
    private volatile StructureFeature1171<?> feature;
    private volatile boolean looked;

    public FeatureGridPlacement1171(Vec3i locateOffset, FrequencyReductionMethod reduction, float frequency, int salt,
            Optional<StructurePlacement.ExclusionZone> exclusionZone, int spacing, int separation, Identifier structure) {
        super(locateOffset, reduction, frequency, salt, exclusionZone, spacing, separation, RandomSpreadType.LINEAR);
        this.structure = structure;
    }

    /** The same placement with another grid (a dimension's own 1.16 settings; {@code StructureSpacing1165}). */
    public FeatureGridPlacement1171 withGrid(int spacing, int separation, int salt) {
        return new FeatureGridPlacement1171(locateOffset(), frequencyReductionMethod(), frequency(), salt, exclusionZone(), spacing, separation,
                structure);
    }

    public Identifier structure() {
        return structure;
    }

    /** True when a feature's class overrides {@code getPotentialFeatureChunk} (its sets are written with this placement). */
    public static boolean picksOwnChunk(StructureFeature1171<?> feature) {
        for (Class<?> c = feature.getClass(); c != null && c != StructureFeature1171.class; c = c.getSuperclass()) {
            if (org.kylebeep.legacyconnector.util.OwnMethods.declares(c, "getPotentialFeatureChunk", StructureFeatureConfiguration1171.class, long.class, WorldgenRandom.class, int.class, int.class)) return true;
        }
        return false;
    }

    private StructureFeature1171<?> feature() {
        if (!looked) {
            Object recorded = WorldgenData1192.recorded(Registries.STRUCTURE).get(structure);
            if (recorded instanceof ConfiguredStructureFeature1171<?> c && c.feature instanceof StructureFeature1171<?> f) feature = f;
            looked = true;
        }
        return feature;
    }

    @Override
    public ChunkPos getPotentialStructureChunk(long seed, int chunkX, int chunkZ) {
        StructureFeature1171<?> f = feature();
        if (f == null) return super.getPotentialStructureChunk(seed, chunkX, chunkZ);
        return f.getPotentialFeatureChunk(new StructureFeatureConfiguration1171(spacing(), separation(), salt()), seed,
                new WorldgenRandom(new LegacyRandomSource(0L)), chunkX, chunkZ);
    }

    @Override
    public StructurePlacementType<?> type() {
        return TYPE;
    }
}
