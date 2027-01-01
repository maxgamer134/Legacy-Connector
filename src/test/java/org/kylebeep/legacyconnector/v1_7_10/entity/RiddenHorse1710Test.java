package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.client.multiplayer.PlayerControllerMP;
import net.minecraft.world.entity.Entity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;
import testmod1710.Animals1710;

/** The inventory key opens the window of the horse the player rides, also a mod's own, which is no horse of the modern game. */
class RiddenHorse1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @Test
    void everyHorseCounts() throws ReflectiveOperationException {
        var controller = Allocated.of(PlayerControllerMP.class);
        var horse = HostedMob1710.of(Animals1710.Horse.class);
        try (var game = new RunningGame()) {
            assertFalse(controller.isRidingHorse());
            var player = Allocated.of(net.minecraft.client.player.LocalPlayer.class);
            game.minecraft.player = player;
            assertFalse(controller.isRidingHorse());
            Allocated.set(player, Entity.class, "vehicle", Allocated.of(net.minecraft.world.entity.animal.Pig.class));
            assertFalse(controller.isRidingHorse());
            Allocated.set(player, Entity.class, "vehicle", Allocated.of(net.minecraft.world.entity.animal.horse.Horse.class));
            assertTrue(controller.isRidingHorse());
            Allocated.set(player, Entity.class, "vehicle", HostedMob1710.host(horse));
            assertTrue(controller.isRidingHorse());
        }
    }
}
