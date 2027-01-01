package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockFire;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
/** 1.7.10's fire table: the game's fire has its own blocks in it, a mod's fire a table of its own. */
class FireOdds1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    static class MyFire extends BlockFire {}

    static class Machine extends Block {
        Machine() {
            super(legacyconnector.v1_7_10.net.minecraft.block.material.Material.wood);
        }
    }

    /** A mod up to 1.6.4 writes the odds at its own number, which is not 1.7.10's, and often before the block is made. */
    @Test
    void theNumbersAreThoseOfTheModThatHasTheArray() {
        String before = legacyconnector.v1_6_4.net.minecraft.util.Ids.enter("1.4.7", null);
        try {
            int[] odds = BlockFire.mcc$get$abilityToCatchFire(Blocks.fire);
            odds[2345] = 17;
            assertEquals(0, Blocks.fire.getFlammability(null));
            assertSame(odds, BlockFire.mcc$get$abilityToCatchFire(Blocks.fire), "read again before the block is there");
            Block late = new Machine();
            legacyconnector.v1_6_4.net.minecraft.util.Ids.claimBlock(late, 2345);
            assertEquals(0, Blocks.fire.getFlammability(late), "not registered yet");
            BlockBridge.register(late, null, "fireOddsLate", null, new Object[0]);
            odds(late, 0, 17);
            assertEquals(17, odds[2345]);
        } finally {
            legacyconnector.v1_6_4.net.minecraft.util.Ids.leave(before);
        }
    }

    private static void odds(Block block, int encouragement, int flammability) {
        assertEquals(encouragement, Blocks.fire.getEncouragement(block), block + " encouragement");
        assertEquals(flammability, Blocks.fire.getFlammability(block), block + " flammability");
    }

    private static int modern(net.minecraft.world.level.block.Block block) {
        return block.defaultBlockState().getFlammability(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.UP);
    }

    @Test
    void theGamesFireKnowsItsBlocks() {
        odds(Blocks.planks, 5, 20);
        odds(Blocks.fence, 5, 20);
        odds(Blocks.log, 5, 5);
        odds(Blocks.leaves2, 30, 60);
        odds(Blocks.tnt, 15, 100);
        odds(Blocks.double_plant, 60, 100);
        odds(Blocks.hay_block, 60, 20);
        odds(Blocks.deadbush, 0, 0);
        odds(Blocks.stone, 0, 0);
    }

    @Test
    void aModsOddsHoldForEveryKindOfABlock() {
        try {
            Blocks.fire.setFireInfo(Blocks.wool, 1, 2);
            odds(Blocks.wool, 1, 2);
            assertEquals(2, modern(net.minecraft.world.level.block.Blocks.WHITE_WOOL));
            assertEquals(2, modern(net.minecraft.world.level.block.Blocks.RED_WOOL));
        } finally {
            Blocks.fire.setFireInfo(Blocks.wool, 30, 60);
        }
    }

    @Test
    void aModsFireHasATableOfItsOwn() {
        var mine = new MyFire();
        assertEquals(0, mine.getFlammability(Blocks.planks));
        mine.setFireInfo(Blocks.stone, 7, 8);
        assertEquals(8, mine.getFlammability(Blocks.stone));
        odds(Blocks.stone, 0, 0);
        assertEquals(0, modern(net.minecraft.world.level.block.Blocks.STONE));
    }

    /** Up to 1.6.4 the odds were two arrays by block id: what a mod writes into the array it got counts (IC2 1.43 sets its own blocks that way). */
    @Test
    void theArrayAModHoldsIsTheGames() {
        int wool = Block.getIdFromBlock(Blocks.wool);
        int[] odds = BlockFire.mcc$get$abilityToCatchFire(Blocks.fire);
        try {
            assertEquals(60, odds[wool]);
            odds[wool] = 3;
            odds(Blocks.wool, 30, 3);
            assertEquals(3, modern(net.minecraft.world.level.block.Blocks.RED_WOOL));
            assertSame(odds, BlockFire.mcc$get$abilityToCatchFire(Blocks.fire));
            Blocks.fire.setFireInfo(Blocks.wool, 30, 4);
            odds(Blocks.wool, 30, 4);
        } finally {
            Blocks.fire.setFireInfo(Blocks.wool, 30, 60);
        }
    }
}
