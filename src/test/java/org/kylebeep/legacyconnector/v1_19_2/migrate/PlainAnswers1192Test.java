package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MiddleCompat;

/** Expected values follow the bytecode of Mojang's 1.16.5, 1.19.2, 1.19.4 and 1.20.1 and of Forge 47.4.0's FluidStack. */
class PlainAnswers1192Test {
    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @Test
    void limitsTheWrongWayRound() {
        assertEquals(64, PlainAnswers1192.clamp(3, 64, 4));
        assertEquals(0, PlainAnswers1192.clamp(-1, 0, -3));
        assertEquals(-3, PlainAnswers1192.clamp(0, 0, -3));
        assertEquals(64L, PlainAnswers1192.clamp(3L, 64L, 4L));
        assertEquals(7, PlainAnswers1192.clamp(7, 0, 10));
        assertEquals(10, PlainAnswers1192.clamp(70, 0, 10));
    }

    @Test
    void aNameWithoutNamespace() {
        assertEquals("minecraft", PlainAnswers1192.namespace(""));
        assertEquals("minecraft", PlainAnswers1192.namespace(null));
        assertEquals("some", PlainAnswers1192.namespace("some"));
    }

    @Test
    void timeUpTo1192() {
        assertEquals("0:05", PlainAnswers1192.formatTickDuration(100));
        assertEquals("1:30", PlainAnswers1192.formatTickDuration(1800));
        assertEquals("75:00", PlainAnswers1192.formatTickDuration(90000));
        assertEquals("0:00", PlainAnswers1192.formatTickDuration(-1));
    }

    @Test
    void timeIn1201() {
        assertEquals("00:00", MiddleCompat.formatTickDuration(-1));
        assertEquals("01:30", MiddleCompat.formatTickDuration(1800));
        assertEquals("01:15:00", MiddleCompat.formatTickDuration(90000));
        assertEquals("29826:09:42", MiddleCompat.formatTickDuration(2147483640));
    }

    @Test
    void aStackOfNothingKeepsItsFluid() {
        FluidStack stack = new FluidStack(Fluids.LAVA, 5);
        stack.setAmount(0);
        assertSame(Fluids.EMPTY, stack.getFluid());
        assertSame(Fluids.LAVA, legacyconnector.v1_20_1.ForgeApiTail1201.fluidGetRawFluid(stack));
        assertSame(Fluids.EMPTY, legacyconnector.v1_20_1.ForgeApiTail1201.fluidGetRawFluid(FluidStack.EMPTY));
    }

    @Test
    void aSignTakesItsTextBeforeItHasALevel() {
        var sign = new net.minecraft.world.level.block.entity.SignBlockEntity(net.minecraft.core.BlockPos.ZERO, net.minecraft.world.level.block.Blocks.OAK_SIGN.defaultBlockState());
        Stage1Blocks.setMessage(sign, 1, net.minecraft.network.chat.Component.literal("keep out"));
        assertEquals("keep out", Stage1Blocks.getMessage(sign, 1, false).getString());
        assertEquals("", Stage1Blocks.getMessage(sign, 0, false).getString());
        assertEquals(true, Stage1Blocks.setColor(sign, net.minecraft.world.item.DyeColor.RED));
        assertEquals(false, Stage1Blocks.setColor(sign, net.minecraft.world.item.DyeColor.RED));
        assertEquals(true, Stage1Blocks.setHasGlowingText(sign, true));
        assertEquals(true, Stage1Blocks.hasGlowingText(sign));
    }
}
