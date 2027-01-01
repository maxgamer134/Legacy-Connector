package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A sign in a chunk that is still being made has no level; {@code setMessage} of 1.14.4 to 1.19.4 never asked for one. */
class SignBeforeLevelTest {
    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    private static SignBlockEntity sign() {
        SignBlockEntity sign = new SignBlockEntity(BlockPos.ZERO, Blocks.OAK_SIGN.defaultBlockState());
        assertNull(sign.getLevel());
        return sign;
    }

    @Test
    void textIsKept() {
        SignBlockEntity sign = sign();
        Stage1Blocks.setMessage(sign, 1, Component.literal("keep out"));
        assertEquals("keep out", Stage1Blocks.getMessage(sign, 1, false).getString());
        assertEquals("", Stage1Blocks.getMessage(sign, 0, false).getString());
    }

    @Test
    void filteredTextIsKept() {
        SignBlockEntity sign = sign();
        Stage1Blocks.setMessage(sign, 2, Component.literal("plain"), Component.literal("filtered"));
        assertEquals("plain", Stage1Blocks.getMessage(sign, 2, false).getString());
        assertEquals("filtered", Stage1Blocks.getMessage(sign, 2, true).getString());
    }

    @Test
    void colourAndGlowAreKept() {
        SignBlockEntity sign = sign();
        assertTrue(Stage1Blocks.setColor(sign, DyeColor.RED));
        assertFalse(Stage1Blocks.setColor(sign, DyeColor.RED));
        assertTrue(Stage1Blocks.setHasGlowingText(sign, true));
        assertTrue(Stage1Blocks.hasGlowingText(sign));
    }
}
