package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.Dismounts;

/** A mod's rider that says itself where it stands after leaving its vehicle. */
class Dismounts1122Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @Test
    void theClassIsAskedWithTheVehicle() throws ReflectiveOperationException {
        var rider = HostedMob1122.of(testmod1122.OwnWorld1122.Rider.class);
        var vehicle = HostedMob1122.of(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombie.class);
        assertTrue(Dismounts.by1122(HostedMob1122.host(rider), HostedMob1122.host(vehicle)));
        assertEquals(java.util.List.of(vehicle), rider.left);
    }

    @Test
    void theGamePlacesTheOthers() throws ReflectiveOperationException {
        var rider = HostedMob1122.of(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombie.class);
        assertFalse(Dismounts.by1122(HostedMob1122.host(rider), HostedMob1122.host(rider)));
    }

    @Test
    void theGameHasThePlaceThatAsks() throws ReflectiveOperationException {
        assertNotNull(net.minecraft.world.entity.LivingEntity.class.getDeclaredMethod("dismountVehicle", net.minecraft.world.entity.Entity.class));
        var mixins = getClass().getResourceAsStream("/legacyconnector.mixins.json");
        assertTrue(new String(assertDoesNotThrow(mixins::readAllBytes), java.nio.charset.StandardCharsets.UTF_8).contains("\"LivingEntityDismountLegacyMixin\""));
    }
}
