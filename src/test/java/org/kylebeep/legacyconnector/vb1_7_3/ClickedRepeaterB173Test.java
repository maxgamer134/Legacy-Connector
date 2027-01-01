package org.kylebeep.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.vb1_7_3.net.minecraft.block.Block;
import legacyconnector.vb1_7_3.net.minecraft.block.material.Material;
import legacyconnector.vb1_7_3.net.minecraft.entity.player.PlayerEntity;
import legacyconnector.vb1_7_3.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RepeaterBlock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A Beta mod that calls a vanilla block's own click hook: the native block answers. */
class ClickedRepeaterB173Test {
    private static final BlockPos AT = new BlockPos(5, 70, 5);

    @BeforeAll
    static void boot() {
        GameForTests.living();
        VanillaB173.init(); // the vanilla id table the runtime fills before the first mod
    }

    @Test
    void aClickedRepeaterChangesItsDelay() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of(AT, Blocks.REPEATER.defaultBlockState(), AT.below(), Blocks.STONE.defaultBlockState())).withWorldData().withServer().writable();
        var world = Allocated.of(World.class);
        Allocated.set(world, World.class, "mcc$level", level);
        var view = Allocated.of(Block.class);
        view.mcc$initVanilla(world.getBlockId(5, 70, 5), 0, Material.STONE, 1, Block.DEFAULT_SOUND_GROUP, "diode");
        view.mcc$modern = Blocks.REPEATER;
        var player = new PlayerEntity(null) {};
        player.mcc$modern = AServerPlayer.source(level);

        assertFalse(view.onUse(world, 5, 69, 5, player), "another block is there");
        assertTrue(view.onUse(world, 5, 70, 5, player));
        assertEquals(2, level.getBlockState(AT).getValue(RepeaterBlock.DELAY));

        // a mod's block under the vanilla id: the world has the game's repeater, which its super call reaches
        Allocated.set(view, Block.class, "mcc$owner", "a mod");
        assertTrue(view.onUse(world, 5, 70, 5, player));
        assertEquals(3, level.getBlockState(AT).getValue(RepeaterBlock.DELAY));
    }

    /** A machine that places a trapdoor, a lever or a ladder says which side it clicked. */
    @Test
    void whatIsPutAgainstAWallTurnsToIt() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of(AT.south(), Blocks.STONE.defaultBlockState())).withWorldData().withServer().writable();
        var world = Allocated.of(World.class);
        Allocated.set(world, World.class, "mcc$level", level);
        var blocks = Map.of(Blocks.OAK_TRAPDOOR, 0, Blocks.LADDER, 2, Blocks.LEVER, 4, Blocks.STONE_BUTTON, 4);
        for (var block : blocks.keySet()) {
            var facing = net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING;
            level.put(AT, block.defaultBlockState().setValue(facing, net.minecraft.core.Direction.EAST));
            var view = Allocated.of(Block.class);
            view.mcc$initVanilla(world.getBlockId(5, 70, 5), 0, Material.STONE, 1, Block.DEFAULT_SOUND_GROUP, "against");
            view.mcc$modern = block;
            view.onPlaced(world, 5, 70, 5, 2);
            assertEquals(blocks.get(block), world.getBlockMeta(5, 70, 5), block.toString());
            assertEquals(net.minecraft.core.Direction.NORTH, level.getBlockState(AT).getValue(facing), block.toString());
        }
    }
}
