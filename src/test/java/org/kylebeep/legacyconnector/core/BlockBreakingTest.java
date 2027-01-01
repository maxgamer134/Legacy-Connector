package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10's and 1.12.2's tryHarvestBlock answered whether the block is gone; the game's method also answers true for a block that refused to go. */
class BlockBreakingTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** The game's method with what {@code BlockWentMixin} adds to it. */
    static class Game extends ServerPlayerGameMode implements BlockBreaking.Noted {
        boolean done;
        Boolean goes, noted;

        Game() {
            super(null);
        }

        @Override public boolean destroyBlock(BlockPos pos) {
            if (goes != null) noted = goes;
            return done;
        }

        @Override public Boolean legacyconnector$blockWent() {
            return noted;
        }

        @Override public void legacyconnector$blockWent(Boolean went) {
            noted = went;
        }
    }

    private static boolean harvest(boolean done, Boolean goes, Boolean before) throws Exception {
        Game game = Allocated.of(Game.class);
        game.done = done;
        game.goes = goes;
        game.noted = before;
        return BlockBreaking.harvest(game, BlockPos.ZERO);
    }

    @Test
    void theAnswerIsWhetherTheBlockWent() throws Exception {
        assertTrue(harvest(true, true, null));
        assertFalse(harvest(true, false, null), "the block refused");
        assertFalse(harvest(false, null, null), "a mod refused the break");
    }

    @Test
    void theLastBreakDoesNotCount() throws Exception {
        assertTrue(harvest(true, null, false));
        assertFalse(harvest(false, null, true));
    }

    /** What the mixin wraps: the game takes the block away in one call for a creative player and in one for the others, and uses the answer for the drops only. */
    @Test
    void theGameTakesTheBlockAwayInTwoPlaces() throws Exception {
        var node = new org.objectweb.asm.tree.ClassNode();
        try (var in = ServerPlayerGameMode.class.getResourceAsStream("ServerPlayerGameMode.class")) {
            new org.objectweb.asm.ClassReader(in).accept(node, 0);
        }
        int calls = 0;
        for (var method : node.methods) {
            if (!method.name.equals("destroyBlock")) continue;
            for (var insn : method.instructions) {
                if (insn instanceof org.objectweb.asm.tree.MethodInsnNode call && call.owner.equals("net/minecraft/server/level/ServerPlayerGameMode") && call.name.equals("removeBlock")
                        && call.desc.equals("(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)Z")) calls++;
            }
        }
        org.junit.jupiter.api.Assertions.assertEquals(2, calls);
    }
}
