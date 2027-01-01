package org.kylebeep.legacyconnector.v1_7_10.block;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.block.BlockRedstoneWire;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat;

/** Redstone dust's private flag canProvidePower: old wire mods switch it off by reflection, ask for the power around, and switch it on again. */
class RedstoneDustFlag1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static boolean gives() {
        return net.minecraft.world.level.block.Blocks.REDSTONE_WIRE.defaultBlockState().isSignalSource();
    }

    @Test
    void theFlagOfTheGamesDustIsTheGamesOwn() throws Exception {
        var flag = BlockRedstoneWire.class.getDeclaredField("canProvidePower");
        ReflectionCompat.setAccessible(flag, true);
        assertTrue(ReflectionCompat.getBoolean(flag, Blocks.redstone_wire));
        ReflectionCompat.setBoolean(flag, Blocks.redstone_wire, false);
        try {
            assertFalse(gives());
            assertFalse(ReflectionCompat.getBoolean(flag, Blocks.redstone_wire));
            assertFalse(Blocks.redstone_wire.canProvidePower());
        } finally {
            ReflectionCompat.setBoolean(flag, Blocks.redstone_wire, true);
        }
        assertTrue(gives());
        assertTrue(Blocks.redstone_wire.canProvidePower());
    }

    @Test
    void aModsOwnWireKeepsItsOwnFlag() throws Exception {
        var flag = BlockRedstoneWire.class.getDeclaredField("canProvidePower");
        ReflectionCompat.setAccessible(flag, true);
        var own = new BlockRedstoneWire() {};
        ReflectionCompat.setBoolean(flag, own, false);
        assertTrue(gives());
        assertFalse(own.canProvidePower());
        ReflectionCompat.setBoolean(flag, own, true);
        assertTrue(own.canProvidePower());
    }
}
