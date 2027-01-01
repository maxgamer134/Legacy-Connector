package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Water and lava are Forge's own fluids for a mod that asks while it loads, before the mods' fluids register. */
class VanillaFluidsFromTheStart1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void waterAndLavaAreThemselves() {
        assertSame(FluidRegistry.WATER, FluidBridge1122.fromModern(new FluidStack(Fluids.WATER, 250)).getFluid());
        assertSame(FluidRegistry.LAVA, FluidBridge1122.fromModern(new FluidStack(Fluids.LAVA, 250)).getFluid());
        var modern = FluidBridge1122.toModern(new legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack(FluidRegistry.WATER, 250));
        assertSame(Fluids.WATER, modern.getFluid());
        assertEquals(250, modern.getAmount());
    }
}
