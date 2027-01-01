package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.*;

import java.util.function.Consumer;
import legacyconnector.v1_20_1.ForgeApi1201;
import legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code ForgeEventFactory.canCreateFluidSource(level, pos, state, otherwise)}: DEFAULT is the caller's own answer, ALLOW and DENY are the listener's. */
class FluidSourceAnswer1201Test {
    @BeforeAll
    static void game() {
        GameForTests.entities();
    }

    /** The game's own answer for this block is no. */
    private static boolean ask(boolean otherwise, Consumer<ApiCompat.FluidSource> listener) {
        var event = new ApiCompat.FluidSource(null, BlockPos.ZERO, Blocks.AIR.defaultBlockState());
        assertFalse(event.getVanillaResult());
        listener.accept(event);
        return ApiCompat.fluidSource(event, otherwise);
    }

    @Test
    void whoAnswersIsHeard() {
        for (boolean otherwise : new boolean[] {false, true}) {
            assertEquals(otherwise, ask(otherwise, e -> {}));
            assertEquals(otherwise, ask(otherwise, e -> ForgeApi1201.eventSetResult(e, Event$Result.DEFAULT)));
            assertTrue(ask(otherwise, e -> ForgeApi1201.eventSetResult(e, Event$Result.ALLOW)));
            assertFalse(ask(otherwise, e -> ForgeApi1201.eventSetResult(e, Event$Result.DENY)));
            assertTrue(ask(otherwise, e -> e.setCanConvert(true)));
            assertFalse(ask(otherwise, e -> e.setCanConvert(false)), "the game's own answer, given by a listener");
        }
    }
}
