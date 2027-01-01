package org.kylebeep.legacyconnector.v1_18_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code @OnlyIn(Dist.CLIENT) getOffsetType()}: a dedicated server has no such method in the mod's class and asks the class above it. */
class StrippedOffset1182Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    @Test
    void aServerWithoutTheModsAnswerTakesTheGames() {
        BlockAnswers1182.OffsetSource stripped = () -> {
            throw new AbstractMethodError();
        };
        assertEquals(BlockBehaviour.OffsetType.XYZ, BlockAnswers1182.offsetType(Blocks.SHORT_GRASS, stripped));
        assertEquals(BlockBehaviour.OffsetType.XZ, BlockAnswers1182.offsetType(Blocks.POPPY, stripped));
        assertEquals(BlockBehaviour.OffsetType.NONE, BlockAnswers1182.offsetType(Blocks.STONE, stripped));
        assertEquals(BlockBehaviour.OffsetType.XZ, BlockAnswers1182.offsetType(Blocks.STONE, () -> BlockBehaviour.OffsetType.XZ));
    }
}
