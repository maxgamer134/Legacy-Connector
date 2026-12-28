package org.kylebeep.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.StructurePieces1201;

/**
 * Members of the old world generation classes that mods' own features, carvers and pieces call and 1.21.1 no longer has (the offline check's
 * soft links of the 1.16.5 sets): {@code Feature.isStone(Block)}, {@code WorldCarver.canReach}, {@code StructurePiece.edgesLiquid}.
 */
class RemovedWorldgenMembers1165Test {
    @BeforeAll
    static void boot() {
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void isStoneIsStoneGraniteDioriteAndAndesite() {
        assertTrue(Features1165.isStone(Blocks.STONE));
        assertTrue(Features1165.isStone(Blocks.GRANITE));
        assertTrue(Features1165.isStone(Blocks.DIORITE));
        assertTrue(Features1165.isStone(Blocks.ANDESITE));
        assertFalse(Features1165.isStone(Blocks.DEEPSLATE), "1.16 had no deepslate");
        assertFalse(Features1165.isStone(Blocks.DIRT));
    }

    /** A tunnel at the chunk's centre always reaches it; one far away with few steps left does not; with enough steps left it does again. */
    @Test
    void aTunnelReachesTheChunkWhileItsStepsLeftCoverTheDistance() {
        CanyonWorldCarver1165 carver = new CanyonWorldCarver1165(null);
        assertTrue(carver.canReach(0, 0, 8.0, 8.0, 0, 10, 1.0F));
        assertFalse(carver.canReach(0, 0, 208.0, 8.0, 90, 100, 1.0F));
        assertTrue(carver.canReach(0, 0, 208.0, 8.0, 0, 200, 1.0F));
    }

    /** A piece next to water on any side (within the chunk's box) touches a liquid; one in dry stone does not, nor water outside the grown box. */
    @Test
    void edgesLiquidFindsWaterOnEveryFaceOfThePieceGrownByOne() {
        Piece piece = new Piece(new BoundingBox(0, 10, 0, 4, 14, 4));
        BoundingBox chunk = new BoundingBox(-16, 0, -16, 31, 63, 31);
        assertFalse(StructurePieces1201.edgesLiquid(piece, level(pos -> false), chunk));
        assertTrue(StructurePieces1201.edgesLiquid(piece, level(pos -> pos.equals(new BlockPos(2, 9, 2))), chunk), "below");
        assertTrue(StructurePieces1201.edgesLiquid(piece, level(pos -> pos.equals(new BlockPos(2, 15, 2))), chunk), "above");
        assertTrue(StructurePieces1201.edgesLiquid(piece, level(pos -> pos.equals(new BlockPos(2, 12, -1))), chunk), "north");
        assertTrue(StructurePieces1201.edgesLiquid(piece, level(pos -> pos.equals(new BlockPos(5, 12, 2))), chunk), "east");
        assertFalse(StructurePieces1201.edgesLiquid(piece, level(pos -> pos.equals(new BlockPos(2, 12, 2))), chunk), "inside is not an edge");
        assertFalse(StructurePieces1201.edgesLiquid(piece, level(pos -> pos.equals(new BlockPos(7, 12, 2))), chunk), "two blocks away");
        BoundingBox clipped = new BoundingBox(0, 10, 0, 4, 14, 4);
        assertFalse(StructurePieces1201.edgesLiquid(piece, level(pos -> pos.getX() == 5), clipped), "outside the chunk's box");
    }

    /** 1.16's {@code SinglePoolElement.processors} was a supplier: a read gives one over the element's holder, and it gives that holder back. */
    @Test
    void aJigsawPiecesProcessorsReadAsASupplierOfItsList() {
        var list = new net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList(List.of());
        var holder = net.minecraft.core.Holder.direct(list);
        var element = net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement.single("minecraft:a", holder)
                .apply(net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool.Projection.RIGID);
        java.util.function.Supplier<?> processors = PoolElements1165.processors(element);
        org.junit.jupiter.api.Assertions.assertSame(list, processors.get());
        org.junit.jupiter.api.Assertions.assertSame(holder, PoolElements1165.holder(processors));
    }

    private static BlockGetter level(Predicate<BlockPos> water) {
        return new BlockGetter() {
            @Override
            public BlockEntity getBlockEntity(BlockPos pos) {
                return null;
            }

            @Override
            public BlockState getBlockState(BlockPos pos) {
                return water.test(pos) ? Blocks.WATER.defaultBlockState() : Blocks.STONE.defaultBlockState();
            }

            @Override
            public FluidState getFluidState(BlockPos pos) {
                return getBlockState(pos).getFluidState();
            }

            @Override
            public int getHeight() {
                return 256;
            }

            @Override
            public int getMinY() {
                return 0;
            }
        };
    }

    private static final class Piece extends StructurePiece {
        Piece(BoundingBox box) {
            super(StructurePieceType.MINE_SHAFT_CORRIDOR, 0, box);
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox box,
                ChunkPos chunk, BlockPos pivot) {
        }
    }
}
