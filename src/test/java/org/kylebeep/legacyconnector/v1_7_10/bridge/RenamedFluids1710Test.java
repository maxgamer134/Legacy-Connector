package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** An old fluid name whose mod renamed the fluid since finds the modern one, before a fluid that only has the same path. */
class RenamedFluids1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @AfterEach
    void forget() {
        FluidBridge.RENAMED.remove("sap");
        FluidBridge.RENAMED.remove("lava");
        FluidBridge.RENAMED.remove("gone");
    }

    /** Asked before the fluids register (a mod's own start, or a game whose only old jar is a library). */
    @Test
    void waterAndLavaAreThemselvesFromTheStart() {
        var water = legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry.WATER;
        assertSame(water, FluidBridge.legacyFor(Fluids.WATER));
        assertSame(legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry.LAVA, FluidBridge.legacyFor(Fluids.LAVA));
        var modern = FluidBridge.toModern(new legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack(water, 250));
        assertSame(Fluids.WATER, modern.getFluid());
        assertEquals(250, modern.getAmount());
    }

    @Test
    void theOldNameFindsTheRenamedFluid() {
        assertNull(FluidBridge.modernNamed("sap"));
        FluidBridge.RENAMED.put("sap", "minecraft:water");
        assertSame(Fluids.WATER, FluidBridge.modernNamed("sap"));
    }

    @Test
    void theTableGoesBeforeThePath() {
        assertSame(Fluids.LAVA, FluidBridge.modernNamed("lava"));
        FluidBridge.RENAMED.put("lava", "minecraft:water");
        assertSame(Fluids.WATER, FluidBridge.modernNamed("lava"));
    }

    @Test
    void aRowWithoutItsFluidLeavesTheGuess() {
        FluidBridge.RENAMED.put("lava", "othermod:absent");
        assertSame(Fluids.LAVA, FluidBridge.modernNamed("lava"));
        FluidBridge.RENAMED.put("gone", "othermod:absent");
        assertNull(FluidBridge.modernNamed("gone"));
    }
}
