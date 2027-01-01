package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The golem test of a pumpkin at the edge of the loaded area says no instead of failing. */
class UnloadedPatternTest {
    private static BlockInWorld block(boolean loaded) {
        var level = (LevelReader) Proxy.newProxyInstance(LevelReader.class.getClassLoader(), new Class<?>[] {LevelReader.class}, (proxy, method, args) -> switch (method.getName()) {
            case "hasChunkAt" -> loaded;
            case "getBlockState" -> Blocks.AIR.defaultBlockState();
            default -> throw new AssertionError(method.getName());
        });
        return new BlockInWorld(level, new BlockPos(0, 64, 0), false);
    }

    @Test
    void aBlockThatIsNotLoadedIsNotAir() {
        GameForTests.boot();
        Predicate<BlockInWorld> air = b -> b.getState().isAir(); // as the game's golem pattern has it
        assertThrows(NullPointerException.class, () -> air.test(block(false)));
        assertFalse(UnloadedPattern.matches(air, block(false)));
        assertTrue(UnloadedPattern.matches(air, block(true)));
        assertTrue(UnloadedPattern.matches(BlockInWorld.hasState(s -> true), block(false)));
    }

    /** A fault in a part that has its block is not hidden. */
    @Test
    void otherFaultsStay() {
        GameForTests.boot();
        assertThrows(NullPointerException.class, () -> UnloadedPattern.matches(b -> {
            throw new NullPointerException();
        }, block(true)));
    }
}
