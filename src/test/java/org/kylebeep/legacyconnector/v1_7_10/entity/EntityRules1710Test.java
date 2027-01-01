package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType;
import modtest.v1_7_10.PickedEntities;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Rules about a mod's entities that need no world. */
class EntityRules1710Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        org.kylebeep.legacyconnector.GameForTests.entities();
        org.kylebeep.legacyconnector.GameForTests.living();
    }

    private static net.minecraft.world.entity.Entity host() throws Exception {
        return new net.minecraft.world.entity.Marker(net.minecraft.world.entity.EntityType.MARKER,
                org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of()).withWorldData().withServer());
    }

    @Test
    void theClassDecidesTheCreatureType() {
        assertTrue(new PickedEntities.Monster().isCreatureType(EnumCreatureType.monster, false));
        assertFalse(new PickedEntities.Monster().isCreatureType(EnumCreatureType.creature, false));
        assertFalse(new PickedEntities.Plain().isCreatureType(EnumCreatureType.monster, false));
        assertFalse(new PickedEntities.Plain().isCreatureType(null, false));
    }

    @Test
    void aModAnswersTheMiddleClickWithEitherMethod() {
        assertTrue(LegacyHosts.customPick(new PickedEntities.Picked()));
        assertTrue(LegacyHosts.customPick(new PickedEntities.PickedChild()));
        assertTrue(LegacyHosts.customPick(new PickedEntities.ItemCart()));
        assertFalse(LegacyHosts.customPick(new PickedEntities.Plain()));
        assertFalse(LegacyHosts.customPick(new PickedEntities.PlainCart()));
        assertFalse(LegacyHosts.customPick(new PickedEntities.NoCart()));
        assertFalse(LegacyHosts.customPick(null));
    }

    @Test
    void preventEntitySpawningReachesTheHostWheneverItIsSet() throws Exception {
        Entity before = new PickedEntities.Plain();
        Entity.mcc$set$preventEntitySpawning(before, true);
        assertTrue(Entity.mcc$get$preventEntitySpawning(before));
        var host = host();
        before.mcc$hosted(host);
        assertTrue(host.blocksBuilding);

        Entity after = new PickedEntities.Plain();
        var other = host();
        after.mcc$hosted(other);
        assertFalse(other.blocksBuilding);
        Entity.mcc$set$preventEntitySpawning(after, true);
        assertTrue(other.blocksBuilding);
        Entity.mcc$set$preventEntitySpawning(after, false);
        assertFalse(other.blocksBuilding);
        assertEquals(false, Entity.mcc$get$preventEntitySpawning(after));
    }
}
