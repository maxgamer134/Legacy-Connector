package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;

/** Forge asked a block for its experience before a player's break; at every other break 1.20.1 asked it too, and the versions before gave none. */
class BlockExperience1201Test {
    private static final BlockPos AT = new BlockPos(1, 2, 3);

    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void theAnswerFromBeforeTheBreakHoldsWhileItLasts() throws Exception {
        var level = Allocated.of(net.minecraft.server.level.ServerLevel.class);
        Block block = Blocks.STONE;
        boolean done = BlockExperience1201.asked(level, AT, block, 7, () -> {
            assertEquals(7, BlockExperience1201.asked(level, new BlockPos(1, 2, 3), block));
            assertNull(BlockExperience1201.asked(level, AT.above(), block), "another block");
            assertNull(BlockExperience1201.asked(level, AT, Blocks.DIRT), "the block that stands there afterwards");
            // a listener breaks another block meanwhile
            BlockExperience1201.asked(level, AT.above(), block, 3, () -> {
                assertEquals(3, BlockExperience1201.asked(level, AT.above(), block));
                return true;
            });
            assertEquals(7, BlockExperience1201.asked(level, AT, block));
            return true;
        });
        assertTrue(done);
        assertNull(BlockExperience1201.asked(level, AT, block));
    }

    @Test
    void aPlayersBreak() {
        assertEquals(7, BlockExperience1201.mined(7, () -> 1), "the earlier answer");
        assertEquals(1, BlockExperience1201.mined(null, () -> 1), "somebody gives a player's drops without a break");
    }

    /** {@code BlockBehaviour.spawnAfterBreak} of Forge 47: {@code ForgeHooks.dropXpForBlock}, which asks {@code getExpDrop}. */
    @Test
    void aBreakWithoutAPlayerAsksTheBlockIn1201() {
        assertEquals(4, BlockExperience1201.unmined("1.20.1", () -> 4));
        assertEquals(4, BlockExperience1201.unmined("", () -> 4), "no block of an old Forge mod");
    }

    /** Forge took the experience out of the game's {@code spawnAfterBreak}, and nothing else asked for it. */
    @Test
    void aBreakWithoutAPlayerGivesNoneBefore120() {
        for (String version : new String[] {"1.13.2", "1.14.4", "1.15.2", "1.16.5", "1.17.1", "1.18.1", "1.18.2", "1.19.2"}) {
            assertEquals(0, BlockExperience1201.unmined(version, () -> 4), version);
        }
    }

    /** {@code new DropExperienceBlock(...)} of a mod: the class is the game's and overrides nothing, the name tells whose block it is. */
    @Test
    void anOreOfTheGamesClassGoesByTheModThatRegisteredIt() throws Exception {
        var field = org.kylebeep.legacyconnector.util.LegacyCallers.class.getDeclaredField("FORGE_VERSION");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        var versions = (java.util.Map<Object, String>) field.get(null);
        versions.put("oldores", "1.18.2");
        versions.put("newerores", "1.20.1");
        try {
            var ore = net.minecraft.world.level.block.DropExperienceBlock.class;
            assertEquals("1.18.2", BlockExperience1201.forgeOf(ore, "oldores"));
            assertEquals(0, BlockExperience1201.unmined(BlockExperience1201.forgeOf(ore, "oldores"), () -> 5));
            assertEquals(5, BlockExperience1201.unmined(BlockExperience1201.forgeOf(ore, "newerores"), () -> 5));
            assertEquals(5, BlockExperience1201.unmined(BlockExperience1201.forgeOf(ore, "minecraft"), () -> 5), "the game's own ore");
        } finally {
            versions.keySet().removeAll(java.util.List.of("oldores", "newerores"));
        }
    }

    @Test
    void theGamesExperienceIsGivenOnlyWhenTheModAsksForIt() {
        assertFalse(BlockExperience1201.giving(() -> {}));
        assertTrue(BlockExperience1201.giving(() -> assertTrue(BlockExperience1201.above(true))));
        assertFalse(BlockExperience1201.giving(() -> assertFalse(BlockExperience1201.above(false))));
        assertTrue(BlockExperience1201.above(true), "outside a break only the flag");
    }

    /** The game's own blocks are asked as NeoForge asks them. */
    @Test
    void aBlockOfTheGameIsLeftAlone() {
        assertEquals(5, BlockExperience1201.ofDrops(Blocks.STONE.defaultBlockState(), null, AT, null, null, ItemStack.EMPTY, () -> 5));
        assertFalse(BlockExperience1201.gives(Blocks.DIAMOND_ORE.defaultBlockState(), null));
    }

    /** Only the break event of Forge to 1.12.2 asked a block for its experience: an explosion, a piston or water gave none. */
    @Test
    void aHostedBlockGivesNoneWithoutAPlayer() {
        assertEquals(0, BlockExperience1201.withoutAPlayer(org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122PlainBlock.class, "oldmod", () -> 7));
        assertEquals(0, BlockExperience1201.withoutAPlayer(org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyPlainBlockAdapter.class, "oldmod", () -> 7));
        assertEquals(7, BlockExperience1201.withoutAPlayer(net.minecraft.world.level.block.DropExperienceBlock.class, "minecraft", () -> 7), "the game's own");
    }
}
