package org.kylebeep.legacyconnector.v1_18_2.world.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.FrontAndTop;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.Pools;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElementType;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.apache.commons.lang3.mutable.MutableObject;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A mod's copy of vanilla's jigsaw assembly loop, run on the game's assembler. */
class JigsawPlacer1182Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        }
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final ResourceKey<StructureTemplatePool> POOL = ResourceKey.create(Registries.TEMPLATE_POOL, Identifier.fromNamespaceAndPath("t", "row"));

    /** One block with a connector on its east and its west side. */
    private static final class Cell extends StructurePoolElement {
        Cell() {
            super(StructureTemplatePool.Projection.RIGID);
        }

        @Override
        public Vec3i getSize(StructureTemplateManager templates, Rotation rotation) {
            return new Vec3i(1, 1, 1);
        }

        @Override
        public List<StructureTemplate.StructureBlockInfo> getShuffledJigsawBlocks(StructureTemplateManager templates, BlockPos pos, Rotation rotation, RandomSource random) {
            List<StructureTemplate.StructureBlockInfo> out = new ArrayList<>();
            for (FrontAndTop side : new FrontAndTop[] {FrontAndTop.EAST_UP, FrontAndTop.WEST_UP}) {
                BlockState state = Blocks.JIGSAW.defaultBlockState().setValue(JigsawBlock.ORIENTATION, side).rotate(rotation);
                CompoundTag tag = new CompoundTag();
                tag.putString("name", "t:side");
                tag.putString("target", "t:side");
                tag.putString("pool", "t:row");
                tag.putString("joint", "aligned");
                out.add(new StructureTemplate.StructureBlockInfo(pos, state, tag));
            }
            return out;
        }

        @Override
        public BoundingBox getBoundingBox(StructureTemplateManager templates, BlockPos pos, Rotation rotation) {
            return new BoundingBox(pos);
        }

        @Override
        public boolean place(StructureTemplateManager templates, WorldGenLevel level, StructureManager structures, ChunkGenerator generator, BlockPos pos, BlockPos pivot,
                Rotation rotation, BoundingBox box, RandomSource random, LiquidSettings liquid, boolean keepJigsaws) {
            return true;
        }

        @Override
        public StructurePoolElementType<?> getType() {
            return StructurePoolElementType.EMPTY;
        }
    }

    private static final class OwnPiece extends PoolElementStructurePiece {
        OwnPiece(StructureTemplateManager templates, StructurePoolElement element, BlockPos pos, int groundLevelDelta, Rotation rotation, BoundingBox box) {
            super(templates, element, pos, groundLevelDelta, rotation, box, LiquidSettings.APPLY_WATERLOGGING);
        }
    }

    private static Registry<StructureTemplatePool> pools() {
        MappedRegistry<StructureTemplatePool> pools = new MappedRegistry<>(Registries.TEMPLATE_POOL, com.mojang.serialization.Lifecycle.stable());
        Holder<StructureTemplatePool> empty = Registry.registerForHolder(pools, Pools.EMPTY, new StructureTemplatePool(Holder.direct(null), List.of()));
        Registry.register(pools, POOL, new StructureTemplatePool(empty, List.of(Pair.of(new Cell(), 1))));
        return pools;
    }

    private static MutableObject<VoxelShape> space(PoolElementStructurePiece start) {
        return new MutableObject<>(Shapes.join(Shapes.create(new AABB(-20, -20, -20, 21, 21, 21)), Shapes.create(AABB.of(start.getBoundingBox())), BooleanOp.ONLY_FIRST));
    }

    private static void loop(JigsawPlacement.Placer placer) {
        Deque<JigsawPlacement.PieceState> placing = JigsawPlacer1182.placing(placer);
        while (!placing.isEmpty()) {
            JigsawPlacement.PieceState s = placing.removeFirst();
            JigsawPlacer1182.tryPlacingChildren(placer, s.piece(), s.free(), s.depth(), false, LevelHeightAccessor.create(-64, 384), null);
        }
    }

    @Test
    void theModsLoopGrowsItsOwnPieces() {
        OwnPiece start = new OwnPiece(null, new Cell(), BlockPos.ZERO, 0, Rotation.NONE, new BoundingBox(BlockPos.ZERO));
        List<PoolElementStructurePiece> pieces = new ArrayList<>(List.of(start));
        JigsawPlacement.Placer placer = JigsawPlacer1182.create(pools(), 3, OwnPiece::new, null, null, pieces, new Random(4));
        assertSame(JigsawPlacer1182.placing(placer), JigsawPlacer1182.placing(placer));
        JigsawPlacer1182.placing(placer).addLast(new JigsawPlacement.PieceState(start, space(start), 0));
        loop(placer);
        assertTrue(pieces.size() > 3, "it grew past the first step: " + pieces.size());
        assertTrue(pieces.stream().allMatch(p -> p instanceof OwnPiece), "each piece is the factory's");
        // a piece's junction to its own child is found after the factory made the piece: it must be on the piece in the list
        int junctions = pieces.stream().mapToInt(p -> p.getJunctions().size()).sum();
        assertEquals(2 * (pieces.size() - 1), junctions);
    }

    @Test
    void aQueueThatRanEmptyTakesPiecesAgain() {
        PoolElementStructurePiece start = new OwnPiece(null, new Cell(), BlockPos.ZERO, 0, Rotation.NONE, new BoundingBox(BlockPos.ZERO));
        List<PoolElementStructurePiece> pieces = new ArrayList<>();
        JigsawPlacement.Placer placer = JigsawPlacer1182.create(pools(), 1, null, null, pieces, RandomSource.create(4));
        int before = 0;
        for (int i = 1; i <= 2; i++) {
            JigsawPlacer1182.placing(placer).addLast(new JigsawPlacement.PieceState(start, space(start), 0));
            loop(placer);
            assertTrue(pieces.size() > before, "round " + i);
            before = pieces.size();
        }
        assertFalse(pieces.get(0) instanceof OwnPiece, "1.19 and later have no factory");
    }
}
