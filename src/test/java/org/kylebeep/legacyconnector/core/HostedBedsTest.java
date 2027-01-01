package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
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
        var zombie = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.world.entity.monster.Zombie.class);
        HostedBeds.askMobs((mob, player) -> mob == zombie);
        assertFalse(HostedBeds.keepsAwake(zombie, null, false));
        assertTrue(HostedBeds.keepsAwake(zombie, null, true));
        // ends 7.8 blocks west of the bed's corner: in the old game's box, not in the game's
        var at = new net.minecraft.world.phys.AABB(-8.4, 0, 0, -7.8, 1.9, 0.6);
        assertTrue(HostedBeds.around(net.minecraft.world.phys.Vec3.atLowerCornerOf(BlockPos.ZERO)).intersects(at));
        assertFalse(HostedBeds.around(net.minecraft.world.phys.Vec3.atBottomCenterOf(BlockPos.ZERO)).intersects(at));
    }

    private static final class Sleeper extends net.minecraft.server.level.ServerPlayer {
        private net.minecraft.world.phys.Vec3 at;

        private Sleeper() {
            super(null, null, null, null);
        }

        @Override
        public boolean isSleeping() {
            return false;
        }

        @Override
        public boolean isCreative() {
            return false;
        }

        @Override
        public boolean isAlive() {
            return true;
        }

        @Override
        public net.minecraft.world.phys.Vec3 position() {
            return at;
        }
    }

    private static net.minecraft.world.entity.player.Player.BedSleepingProblem lyingDown(boolean day, double x, boolean oldMod) throws ReflectiveOperationException {
        var level = org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of());
        org.kylebeep.legacyconnector.Allocated.set(level, net.minecraft.world.level.Level.class, "skyDarken", day ? 0 : 11);
        var player = org.kylebeep.legacyconnector.Allocated.of(Sleeper.class);
        player.at = new net.minecraft.world.phys.Vec3(x, 0, 0);
        org.kylebeep.legacyconnector.Allocated.set(player, net.minecraft.world.entity.Entity.class, "level", level);
        var event = new net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent(player, BlockPos.ZERO, null);
        if (oldMod) HostedBeds.asked(() -> {
            HostedBeds.liesDown(event);
            return null;
        });
        else HostedBeds.liesDown(event);
        return event.getProblem();
    }

    /** An old mod's call at a block that is no bed: the old rules, measured from the block's corner. Nobody else's call is changed. */
    @Test
    void anOldModsCallNeedsNoBed() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        assertEquals(net.minecraft.world.entity.player.Player.BedSleepingProblem.NOT_POSSIBLE_NOW, lyingDown(true, 1, true));
        assertNull(lyingDown(false, 3, true));
        assertEquals(net.minecraft.world.entity.player.Player.BedSleepingProblem.TOO_FAR_AWAY, lyingDown(false, 3.4, true));
        assertNull(lyingDown(true, 1, false));
        HostedBeds.askTime((player, pos, bed) -> true);
        assertNull(lyingDown(true, 1, true));
    }

    /** A bed of the game, asked about by an old mod: day before distance, and what stands over the bed counts for nothing (EntityPlayer.trySleep of both). */
    @Test
    void anOldModsCallAtABedOfTheGameKeepsTheOldOrder() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        var far = net.minecraft.world.entity.player.Player.BedSleepingProblem.TOO_FAR_AWAY;
        var blocked = net.minecraft.world.entity.player.Player.BedSleepingProblem.OBSTRUCTED;
        assertEquals(net.minecraft.world.entity.player.Player.BedSleepingProblem.NOT_POSSIBLE_NOW, atABed(true, 9, far, true));
        assertEquals(far, atABed(false, 9, far, true));
        assertNull(atABed(false, 1, blocked, true));
        assertEquals(blocked, atABed(false, 1, blocked, false), "nobody else's call is changed");
    }

    private static net.minecraft.world.entity.player.Player.BedSleepingProblem atABed(boolean day, double x,
            net.minecraft.world.entity.player.Player.BedSleepingProblem found, boolean oldMod) throws ReflectiveOperationException {
        var level = org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of(BlockPos.ZERO, net.minecraft.world.level.block.Blocks.RED_BED.defaultBlockState()));
        org.kylebeep.legacyconnector.Allocated.set(level, net.minecraft.world.level.Level.class, "skyDarken", day ? 0 : 11);
        var player = org.kylebeep.legacyconnector.Allocated.of(Sleeper.class);
        player.at = new net.minecraft.world.phys.Vec3(x, 0, 0);
        org.kylebeep.legacyconnector.Allocated.set(player, net.minecraft.world.entity.Entity.class, "level", level);
        var event = new net.neoforged.neoforge.event.entity.player.CanPlayerSleepEvent(player, BlockPos.ZERO, found);
        if (oldMod) HostedBeds.asked(() -> {
            HostedBeds.liesDown(event);
            return null;
        });
        else HostedBeds.liesDown(event);
        return event.getProblem();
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
