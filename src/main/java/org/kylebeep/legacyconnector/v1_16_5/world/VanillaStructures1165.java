package org.kylebeep.legacyconnector.v1_16_5.world;

import java.util.List;
import java.util.Random;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.alias.PoolAliasLookup;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.phys.shapes.Shapes;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.SwamplandHutFeature1171;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182;
import org.kylebeep.legacyconnector.v1_18_2.world.structure.JigsawPlacement1182;

/**
 * 1.16.5's vanilla structure API where 1.21.1 changed its shape (forward stage A1; rows in forward/1.16.5/mc-calls.tsv and mc-fields.tsv): the
 * typed {@code Structure.SWAMP_HUT} constant, {@code PlacementSettings.keepLiquids}, the scattered piece's random facing, a pool piece read back
 * from a tag, and the jigsaw assembly from a start piece.
 */
public final class VanillaStructures1165 {
    private VanillaStructures1165() {
    }

    /** 1.16's {@code Structure.SWAMP_HUT} was typed as the hut's feature class; the layer's constant is that class. */
    public static SwamplandHutFeature1171 swampHut(StructureFeature1171<?> feature) {
        return (SwamplandHutFeature1171) feature;
    }

    /** 1.16's {@code settings.keepLiquids}: a block placed into a liquid is waterlogged (1.21.1's liquid settings). */
    public static boolean keepLiquids(StructurePlaceSettings settings) {
        return settings.shouldApplyWaterlogging();
    }

    /** 1.16's {@code settings.keepLiquids = keep}. */
    public static void setKeepLiquids(StructurePlaceSettings settings, boolean keep) {
        settings.setLiquidSettings(keep ? LiquidSettings.APPLY_WATERLOGGING : LiquidSettings.IGNORE_WATERLOGGING);
    }

    /** 1.16's {@code ScatteredStructurePiece(type, random, ...)} faced a random horizontal direction drawn from the random; 1.21.1 takes the direction. */
    public static Direction randomDirection(Random random) {
        return Direction.Plane.HORIZONTAL.getRandomDirection(Random1182.source(random));
    }

    /** The serialization context a pool piece read back from a tag (1.16: with the template manager alone) needs: the server's resources. */
    public static StructurePieceSerializationContext serializationContext(StructureTemplateManager templates) {
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) throw new IllegalStateException("Legacy Connector: a structure piece was read back with no server running");
        return new StructurePieceSerializationContext(server.getResourceManager(), server.registryAccess(), templates);
    }

    /** The serialization context of the running server (1.16's {@code addAdditionalSaveData(tag)} had none). */
    public static StructurePieceSerializationContext currentSerializationContext() {
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) throw new IllegalStateException("Legacy Connector: a structure piece was saved with no server running");
        return new StructurePieceSerializationContext(server.getResourceManager(), server.registryAccess(), server.getStructureManager());
    }

    /**
     * 1.16's {@code JigsawManager.addPieces(registries, start, depth, factory, generator, templates, pieces, random)}: grows the jigsaw children of an
     * already placed start piece into {@code pieces}, up to {@code depth} levels, with no expansion hack and the whole world free (1.16 began with an
     * unbounded free shape). 1.21.1 makes every child a {@link PoolElementStructurePiece}; each child is then made again through the factory (1.16's piece
     * constructor, {@link JigsawPlacement1182#throughFactory}).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void addJigsawPieces(RegistryAccess registries, PoolElementStructurePiece start, int depth, JigsawPlacement1182.PieceFactory factory,
            ChunkGenerator generator, StructureTemplateManager templates, List pieces, Random random) {
        LevelHeightAccessor heights = LevelHeightAccessor.create(generator.getMinY(), generator.getGenDepth());
        int before = pieces.size();
        JigsawPlacement.addPieces(org.kylebeep.legacyconnector.v1_18_2.world.structure.Generators1182.randomState(generator), depth, false, generator,
                templates, heights, Random1182.source(random), registries.lookupOrThrow(Registries.TEMPLATE_POOL), start, (List<PoolElementStructurePiece>) pieces,
                Shapes.INFINITY, PoolAliasLookup.EMPTY, LiquidSettings.APPLY_WATERLOGGING);
        for (int i = before; i < pieces.size(); i++) {
            pieces.set(i, JigsawPlacement1182.throughFactory((StructurePiece) pieces.get(i), factory, templates));
        }
    }

    /** 1.16's {@code piece.postProcess(...)} answered whether it placed; 1.21.1's places and answers nothing (1.16's pieces all answered true). */
    public static boolean postProcess(StructurePiece piece, net.minecraft.world.level.WorldGenLevel level, net.minecraft.world.level.StructureManager structures,
            ChunkGenerator generator, Random random, net.minecraft.world.level.levelgen.structure.BoundingBox box, net.minecraft.world.level.ChunkPos chunk,
            net.minecraft.core.BlockPos pos) {
        piece.postProcess(level, structures, generator, Random1182.source(random), box, chunk, pos);
        return true;
    }

    /** The answer of a 1.16 super {@code postProcess} call (see {@link #postProcess}). */
    public static boolean placed() {
        return true;
    }
}
