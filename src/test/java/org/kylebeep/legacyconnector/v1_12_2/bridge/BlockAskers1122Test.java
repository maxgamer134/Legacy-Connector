package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.BlockFence;
import legacyconnector.v1_12_2.net.minecraft.block.BlockFenceGate;
import legacyconnector.v1_12_2.net.minecraft.block.BlockPane;
import legacyconnector.v1_12_2.net.minecraft.block.BlockPlanks;
import legacyconnector.v1_12_2.net.minecraft.block.BlockWall;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.BlockFaceShape;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.SolidFaces;
import org.kylebeep.legacyconnector.core.SolidFaces.Asker;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122PlainBlock;

/** Each block of the game that joins, hangs on or stands on a mod's 1.12.2 block asks it what 1.12.2's asked. The expected answers follow the original's bytecode. */
class BlockAskers1122Test {
    private static final BlockPos AT = new BlockPos(1, 64, 2);
    private static final Set<Asker> SIDES = EnumSet.of(Asker.FENCE, Asker.WALL, Asker.PANE, Asker.WALL_TORCH, Asker.LADDER, Asker.TRIPWIRE_HOOK);
    private static int names;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.living();
        TestComponents.bindLegacyMeta();
        if (BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
        var bind = net.minecraft.core.Holder.Reference.class.getDeclaredMethod("bindTags", java.util.Collection.class);
        bind.setAccessible(true);
        bind.invoke(Blocks.OAK_FENCE.builtInRegistryHolder(), Set.of(net.minecraft.tags.BlockTags.WOODEN_FENCES));
    }

    @AfterAll
    static void putBack() throws Exception {
        var bind = net.minecraft.core.Holder.Reference.class.getDeclaredMethod("bindTags", java.util.Collection.class);
        bind.setAccessible(true);
        bind.invoke(Blocks.OAK_FENCE.builtInRegistryHolder(), Set.of());
    }

    /** A block that writes down what it is asked. */
    private static class Heard extends Block {
        final Set<String> asked = new TreeSet<>();
        BlockFaceShape shape = BlockFaceShape.UNDEFINED;
        boolean cube, joins, torch, side, power;

        Heard() {
            super(Material.ROCK);
        }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, EnumFacing face) {
            asked.add("shape");
            return shape;
        }

        @Override
        public boolean canBeConnectedTo(IBlockAccess world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, EnumFacing facing) {
            asked.add("joins " + facing.getName());
            return joins;
        }

        @Override
        public boolean canPlaceTorchOnTop(IBlockState state, IBlockAccess world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
            asked.add("torch");
            return torch;
        }

        @Override
        public boolean isSideSolid(IBlockState state, IBlockAccess world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, EnumFacing face) {
            asked.add("side");
            return side;
        }

        @Override
        public boolean canProvidePower(IBlockState state) {
            return power;
        }

        @Override
        public boolean isTopSolid(IBlockState state) {
            return cube;
        }

        @Override
        public boolean isBlockNormalCube(IBlockState state) {
            return cube;
        }
    }

    private static Set<Asker> yes(Block block, net.minecraft.world.level.block.Block fence) throws ReflectiveOperationException {
        if (block.mcc$modern == null) {
            block.setRegistryName(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("block_askers", "b" + names++));
            block.mcc$modern = new Legacy1122PlainBlock(block, BlockBehaviour.Properties.of());
        }
        var state = ((Legacy1122PlainBlock) block.mcc$modern).defaultBlockState();
        var level = BlocksLevel.of(Map.of(AT, state)).withServer();
        if (block instanceof Heard heard) heard.asked.clear();
        Set<Asker> out = EnumSet.noneOf(Asker.class);
        for (Asker asker : Asker.values()) {
            Boolean holds = SolidFaces.old(asker, fence, state, level, AT, SIDES.contains(asker) ? Direction.EAST : Direction.UP);
            if (holds == null) throw new AssertionError(asker + " got no answer");
            if (holds) out.add(asker);
        }
        return out;
    }

    private static Set<Asker> yes(Block block) throws ReflectiveOperationException {
        return yes(block, Blocks.OAK_FENCE);
    }

    @Test
    void everyAskerHasItsOwnQuestion() throws Exception {
        var block = new Heard();
        assertEquals(EnumSet.noneOf(Asker.class), yes(block), "a block that says no to everything holds nothing");
        assertEquals(Set.of("shape", "joins east", "torch", "side"), block.asked);

        block.joins = true;
        assertEquals(EnumSet.of(Asker.FENCE, Asker.WALL, Asker.PANE), yes(block), "canBeConnectedTo");
        block.joins = false;
        block.torch = true;
        assertEquals(EnumSet.of(Asker.TORCH), yes(block), "canPlaceTorchOnTop");
        block.torch = false;
        block.side = true;
        assertEquals(EnumSet.of(Asker.RAIL, Asker.WIRE_CLIMBS), yes(block), "isSideSolid");
        block.side = false;
        block.shape = BlockFaceShape.SOLID;
        assertEquals(EnumSet.of(Asker.FENCE, Asker.WALL, Asker.PANE, Asker.WALL_TORCH, Asker.BUTTON, Asker.LADDER, Asker.TRIPWIRE_HOOK, Asker.WIRE, Asker.DIODE),
                yes(block), "getBlockFaceShape");
        block.power = true;
        assertEquals(EnumSet.of(Asker.FENCE, Asker.WALL, Asker.PANE, Asker.WALL_TORCH, Asker.BUTTON, Asker.WIRE, Asker.DIODE), yes(block),
                "no ladder and no hook on what gives power");
    }

    /** The answers of a block that leaves them all to Forge: a whole one holds everything, one that is no cube what goes by the shape. */
    @Test
    void aPlainBlockHoldsEverything() throws Exception {
        assertEquals(EnumSet.allOf(Asker.class), yes(new Block(Material.ROCK)));
    }

    @Test
    void fencesWallsPanesAndGates() throws Exception {
        var post = EnumSet.of(Asker.TORCH);
        assertEquals(with(post, Asker.FENCE, Asker.PLATE), yes(new BlockFence(Material.WOOD, Material.WOOD.getMaterialMapColor())), "a wooden fence and the oak one");
        assertEquals(with(post, Asker.PLATE), yes(new BlockFence(Material.IRON, Material.IRON.getMaterialMapColor())), "an iron one and the oak one");
        assertEquals(with(post, Asker.FENCE, Asker.PLATE),
                yes(new BlockFence(Material.ROCK, Material.ROCK.getMaterialMapColor()), Blocks.NETHER_BRICK_FENCE), "a stone one and that of nether brick");
        assertEquals(with(post, Asker.WALL), yes(new BlockWall(new Block(Material.ROCK))), "a wall");
        assertEquals(EnumSet.of(Asker.PANE), yes(new BlockPane(Material.GLASS, true) {}), "a pane");
        // closed, to the north: its posts are at the east and the west
        assertEquals(EnumSet.of(Asker.FENCE, Asker.WALL), yes(new BlockFenceGate(BlockPlanks.EnumType.OAK)), "a gate");
    }

    private static Set<Asker> with(Set<Asker> some, Asker... more) {
        Set<Asker> out = EnumSet.copyOf(some);
        out.addAll(java.util.List.of(more));
        return out;
    }

    @Test
    void theGameAnswersForItsOwn() throws Exception {
        var level = BlocksLevel.of(Map.of(AT, Blocks.STONE.defaultBlockState()));
        for (Asker asker : Asker.values()) assertNull(SolidFaces.old(asker, Blocks.OAK_FENCE, Blocks.STONE.defaultBlockState(), level, AT, Direction.UP));
    }
}
