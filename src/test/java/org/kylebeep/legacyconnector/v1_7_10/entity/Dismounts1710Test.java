package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.Dismounts;

/** A mod's rider that says itself where it stands after leaving its vehicle. */
class Dismounts1710Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @Test
    void theClassIsAskedWithTheVehicle() throws ReflectiveOperationException {
        var rider = HostedMob1710.of(testmod1710.OwnWorld1710.Rider.class);
        var vehicle = HostedMob1710.of(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityZombie.class);
        assertTrue(Dismounts.by1710(HostedMob1710.host(rider), HostedMob1710.host(vehicle)));
        assertEquals(java.util.List.of(vehicle), rider.left);
    }

    @Test
    void theGamePlacesTheOthers() throws ReflectiveOperationException {
        var rider = HostedMob1710.of(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityZombie.class);
        assertFalse(Dismounts.by1710(HostedMob1710.host(rider), HostedMob1710.host(rider)));
    }

    @Test
    void theGameHasThePlaceThatAsks() throws ReflectiveOperationException {
        assertNotNull(net.minecraft.world.entity.LivingEntity.class.getDeclaredMethod("dismountVehicle", net.minecraft.world.entity.Entity.class));
        var mixins = getClass().getResourceAsStream("/legacyconnector.mixins.json");
        assertTrue(new String(assertDoesNotThrow(mixins::readAllBytes), java.nio.charset.StandardCharsets.UTF_8).contains("\"LivingEntityDismountLegacyMixin\""));
    }
}
