package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** The time of lying down in a mod's bed: by night, unless the version's mods say otherwise. */
class HostedBedsTest {
    @AfterEach
    void nobodySaysAnything() {
        HostedBeds.askTime((player, pos, bed) -> null);
    }

    private static boolean isTime(boolean day) {
        return HostedBeds.isTime(null, BlockPos.ZERO, null, day);
    }

    @Test
    void byNightUnlessAModSaysOtherwise() {
        HostedBeds.askTime((player, pos, bed) -> null);
        assertTrue(isTime(false));
        assertFalse(isTime(true));
        HostedBeds.askTime((player, pos, bed) -> true);
        assertTrue(isTime(true));
        HostedBeds.askTime((player, pos, bed) -> false);
        assertFalse(isTime(false));
    }

    /** A vanilla bed: the game has counted its own monsters already, around the middle of the bed, and has the last word on them. */
    @Test
    void theGamesMonstersAreNotCountedAsAMods() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        var zombie = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.world.entity.monster.zombie.Zombie.class);
        HostedBeds.askMobs((mob, player) -> mob == zombie);
        assertFalse(HostedBeds.keepsAwake(zombie, null, false));
        assertTrue(HostedBeds.keepsAwake(zombie, null, true));
        // ends 7.8 blocks west of the bed's corner: in the old game's box, not in the game's
        var at = new net.minecraft.world.phys.AABB(-8.4, 0, 0, -7.8, 1.9, 0.6);
        assertTrue(HostedBeds.around(net.minecraft.world.phys.Vec3.atLowerCornerOf(BlockPos.ZERO)).intersects(at));
        assertFalse(HostedBeds.around(net.minecraft.world.phys.Vec3.atBottomCenterOf(BlockPos.ZERO)).intersects(at));
    }

    @Test
    void oneVersionsMonsterIsEnough() {
        assertFalse(HostedBeds.hostedKeepsAwake(null, null));
        HostedBeds.askMobs((mob, player) -> false);
        assertFalse(HostedBeds.hostedKeepsAwake(null, null));
        HostedBeds.askMobs((mob, player) -> mob == null);
        assertTrue(HostedBeds.hostedKeepsAwake(null, null));
    }
}
