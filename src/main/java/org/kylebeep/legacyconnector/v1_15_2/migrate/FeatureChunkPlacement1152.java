package org.kylebeep.legacyconnector.v1_15_2.migrate;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.ConfiguredStructureFeature1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171;
import org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192;

/**
 * The placement of a 1.14/1.15 structure ({@code legacyconnector:feature_chunk}, with the structure's id). Those versions had no placement grid outside
 * the structure: the generator asked every structure for every chunk ({@code isFeatureChunk}), and the structure drew its own grid there. So every
 * chunk may hold it as far as this placement goes, and the structure answers when it is about to start ({@link StructureFeature1171}). Locating walks
 * the structure's own cells: {@code getPotentialFeatureChunkFromLocationWithOffset}, which 1.14 and 1.15's search asked too. A 1.16/1.17 structure that
 * overrides {@code generate} is placed the same way ({@link StructureFeature1171#startsItself}).
 */
public final class FeatureChunkPlacement1152 extends RandomSpreadStructurePlacement {
    public static final MapCodec<FeatureChunkPlacement1152> CODEC = RecordCodecBuilder.mapCodec(i -> placementCodec(i).and(
            Identifier.CODEC.fieldOf("structure").forGetter(FeatureChunkPlacement1152::structure)).apply(i, FeatureChunkPlacement1152::new));
    public static final StructurePlacementType<FeatureChunkPlacement1152> TYPE = () -> CODEC;
    public static final Identifier TYPE_ID = Identifier.fromNamespaceAndPath("legacyconnector", "feature_chunk");

    private final Identifier structure;
    private volatile StructureFeature1171<?> feature;
    private volatile boolean looked;
    private volatile int cell;

    public FeatureChunkPlacement1152(Vec3i locateOffset, FrequencyReductionMethod reduction, float frequency, int salt,
            Optional<StructurePlacement.ExclusionZone> exclusionZone, Identifier structure) {
        super(locateOffset, reduction, frequency, salt, exclusionZone, 1, 0, RandomSpreadType.LINEAR);
        this.structure = structure;
    }

    public Identifier structure() {
        return structure;
    }

    private StructureFeature1171<?> feature() {
        if (!looked) {
            Object recorded = WorldgenData1192.recorded(Registries.STRUCTURE).get(structure);
            if (recorded instanceof ConfiguredStructureFeature1171<?> c) feature = c.feature;
            looked = true;
        }
        return feature;
    }

    /** The generator the structure is asked with while locating (the placement is not told which level is searched): the overworld's. */
    private static ChunkGenerator generator() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server == null || server.overworld() == null ? null : server.overworld().getChunkSource().getGenerator();
    }

    /** The size of the structure's own cells, which the locate search steps by (1 when it has none). */
    @Override
    public int spacing() {
        int known = cell;
        if (known > 0) return known;
        StructureFeature1171<?> f = feature();
        ChunkGenerator generator = f == null ? null : generator();
        if (generator == null) return 1;
        return cell = f.cellSize1152(generator);
    }

    @Override
    public ChunkPos getPotentialStructureChunk(long seed, int chunkX, int chunkZ) {
        StructureFeature1171<?> f = feature();
        ChunkGenerator generator = f == null ? null : generator();
        return generator == null ? new ChunkPos(chunkX, chunkZ) : f.potentialChunk1152(generator, chunkX, chunkZ);
    }

    /** Every chunk: the structure's own {@code isFeatureChunk} decides at the start. */
    @Override
    protected boolean isPlacementChunk(ChunkGeneratorStructureState state, int chunkX, int chunkZ) {
        return true;
    }

    @Override
    public StructurePlacementType<?> type() {
        return TYPE;
    }
}
