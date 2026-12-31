package org.kylebeep.legacyconnector.core.flatten;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Map;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A state of today with the name and the properties it had in 1.12.2. */
class OldVanillaStatesTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static void is(String block, Map<String, String> properties, BlockState state) {
        var old = OldVanillaStates.of(state);
        assertNotNull(old, state.toString());
        assertEquals(block, old.block());
        assertEquals(properties, old.properties());
    }

    @Test
    void whatTheMetadataHeld() {
        is("stone", Map.of("variant", "stone"), Blocks.STONE.defaultBlockState());
        is("log", Map.of("axis", "x", "variant", "birch"), Blocks.BIRCH_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS, net.minecraft.core.Direction.Axis.X));
        is("log", Map.of("axis", "none", "variant", "oak"), Blocks.OAK_WOOD.defaultBlockState());
        is("wool", Map.of("color", "silver"), Blocks.LIGHT_GRAY_WOOL.defaultBlockState());
    }

    @Test
    void whatItDidNotHold() {
        is("fence", Map.of("north", "true", "east", "false", "south", "false", "west", "true"), Blocks.OAK_FENCE.defaultBlockState()
                .setValue(BlockStateProperties.NORTH, true).setValue(BlockStateProperties.WEST, true));
        is("grass", Map.of("snowy", "true"), Blocks.GRASS_BLOCK.defaultBlockState().setValue(BlockStateProperties.SNOWY, true));
        is("oak_stairs", Map.of("facing", "north", "half", "top", "shape", "inner_left"), Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.HALF, net.minecraft.world.level.block.state.properties.Half.TOP)
                .setValue(BlockStateProperties.STAIRS_SHAPE, net.minecraft.world.level.block.state.properties.StairsShape.INNER_LEFT));
        is("cobblestone_wall", Map.of("north", "true", "east", "false", "south", "false", "west", "false", "up", "true", "variant", "mossy_cobblestone"),
                Blocks.MOSSY_COBBLESTONE_WALL.defaultBlockState().setValue(BlockStateProperties.NORTH_WALL, net.minecraft.world.level.block.state.properties.WallSide.LOW));
    }

    @Test
    void blocksThatAreOthersToday() {
        // where it faced is nothing today's plant knows, and no part of 1.12.2's model name (its state mapper left it out)
        var rose = OldVanillaStates.of(Blocks.ROSE_BUSH.defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
        assertEquals("double_plant", rose.block());
        assertEquals("upper", rose.properties().get("half"));
        assertEquals("double_rose", rose.properties().get("variant"));
        assertEquals("rose", OldVanillaStates.of(Blocks.POTTED_POPPY.defaultBlockState()).properties().get("contents"));
        assertEquals("empty", OldVanillaStates.of(Blocks.FLOWER_POT.defaultBlockState()).properties().get("contents"));
        assertEquals("west", OldVanillaStates.of(Blocks.ATTACHED_PUMPKIN_STEM.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, net.minecraft.core.Direction.WEST))
                .properties().get("facing"));
        assertEquals("up", OldVanillaStates.of(Blocks.PUMPKIN_STEM.defaultBlockState()).properties().get("facing"));
    }

    @Test
    void blocks1122DidNotHave() {
        assertNull(OldVanillaStates.of(Blocks.DEEPSLATE.defaultBlockState()));
        assertNull(OldVanillaStates.of(Blocks.CHERRY_LEAVES.defaultBlockState()));
        assertNull(OldVanillaStates.of(Blocks.POTTED_CHERRY_SAPLING.defaultBlockState()));
    }
}
