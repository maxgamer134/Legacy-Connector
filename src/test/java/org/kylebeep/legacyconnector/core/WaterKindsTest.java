package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What the names of blocks tell, and what today's blocks of those kinds do where a liquid flows. */
class WaterKindsTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static void is(Block today, String... names) {
        for (String name : names) assertEquals(List.of(today), WaterKinds.named(name), name);
    }

    @Test
    void aNameTellsTheKind() {
        is(Blocks.CANDLE, "mod:blockCandle", "mod:candle_black", "mod:floatCandle", "mod:Candle", "mod:candle_double_gold", "BlockCandle", "mod:candle_7", "mod:ironCandelabra");
        is(Blocks.LANTERN, "mod:moonstone_lantern", "BlockLantern", "mod:block_paper_lantern", "mod:lanternBlock", "mod:lantern_on");
        is(Blocks.CHAIN, "mod:orcChain", "mod:chains");
        is(Blocks.LADDER, "mod:iron_ladder", "BlockRopeLadder");
        is(Blocks.RAIL, "mod:tour_rail", "apalachiaRails");
        is(Blocks.CANDLE_CAKE, "mod:black_candle_cake");
        is(Blocks.TORCH, "mod:stoneTorch");
        for (String two : new String[] {"mod:mud_flower_pot_candle", "mod:candle_lever", "mod:candle_lever_gold", "mod:candle_lilypad"}) assertEquals(List.of(), WaterKinds.named(two), two);
        for (String none : new String[] {"mod:cable", "mod:conveyor", "mod:fallenLeaves", "mod:invisible_light", "mod:street_light", "mod:hole_in_the_wall", "mod:chainsaw_rack",
                "mod:smokeGrate", "mod:trail", "mod:123", "mod:"}) assertNull(WaterKinds.named(none), none);
    }

    /** Read from the game: what stays, what goes. */
    @Test
    void whatTodaysBlocksDo() {
        for (Block stays : new Block[] {Blocks.LADDER, Blocks.OAK_SIGN, Blocks.OAK_HANGING_SIGN, Blocks.STONE_PRESSURE_PLATE, Blocks.BELL, Blocks.TURTLE_EGG, Blocks.BAMBOO, Blocks.OAK_DOOR})
            check(true, stays);
        for (Block stays : new Block[] {Blocks.RAIL, Blocks.CANDLE, Blocks.LANTERN, Blocks.CHAIN, Blocks.CAMPFIRE, Blocks.SCAFFOLDING, Blocks.LIGHTNING_ROD, Blocks.TUBE_CORAL,
                Blocks.AMETHYST_CLUSTER, Blocks.GLOW_LICHEN, Blocks.SCULK_VEIN, Blocks.HANGING_ROOTS}) check(true, stays);
        for (Block goes : new Block[] {Blocks.TORCH, Blocks.LEVER, Blocks.STONE_BUTTON, Blocks.REDSTONE_WIRE, Blocks.REPEATER, Blocks.END_ROD, Blocks.WHITE_CARPET, Blocks.MOSS_CARPET,
                Blocks.FLOWER_POT, Blocks.LILY_PAD, Blocks.POPPY, Blocks.OAK_SAPLING, Blocks.VINE, Blocks.COBWEB, Blocks.TRIPWIRE, Blocks.SKELETON_SKULL, Blocks.BAMBOO_SAPLING,
                Blocks.AZALEA, Blocks.SNOW}) check(false, goes);
    }

    private static void check(boolean stays, Block block) {
        assertEquals(stays, block instanceof net.minecraft.world.level.block.LiquidBlockContainer || !WaterKindsAsked.flowsInto(block.defaultBlockState(), Fluids.WATER), block.toString());
    }
}
