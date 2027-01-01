package org.kylebeep.legacyconnector.v1_18_2.fluids;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.fluids.FluidType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Forge's fluid attributes were the same on a server: a mod that writes a fluid's texture or colour into a recipe or packet there got them. */
class ServerFluidLooks1182Test {
    @BeforeAll
    static void game() {
        GameForTests.entities();
    }

    private static ResourceLocation block(String name) {
        return ResourceLocation.withDefaultNamespace("block/" + name);
    }

    @Test
    void aServerKnowsTheGamesFluids() {
        var water = FluidClient1182.Served.of(NeoForgeMod.WATER_TYPE.value());
        assertEquals(block("water_still"), water.still());
        assertEquals(block("water_flow"), water.flowing());
        assertEquals(block("water_overlay"), water.overlay());
        assertEquals(-12618012, water.color());
        var lava = FluidClient1182.Served.of(NeoForgeMod.LAVA_TYPE.value());
        assertEquals(block("lava_still"), lava.still());
        assertEquals(block("lava_flow"), lava.flowing());
        assertNull(lava.overlay());
        assertEquals(-1, lava.color());
        var other = FluidClient1182.Served.of(new FluidType(FluidType.Properties.create()));
        assertNull(other.still());
        assertEquals(-1, other.color());
    }

    @Test
    void noFluidHasNoColour() {
        assertEquals(0, FluidClient1182.tint(NeoForgeMod.EMPTY_TYPE.value(), null));
        assertEquals(0, FluidClient1182.tintAt(NeoForgeMod.EMPTY_TYPE.value(), null, null));
    }
}
