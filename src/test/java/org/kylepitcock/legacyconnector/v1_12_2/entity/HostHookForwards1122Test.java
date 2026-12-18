package org.kylepitcock.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The modern game asks a host whether a player can hit it ({@code isAttackable}) and whether explosions pass it by ({@code ignoreExplosion});
 * a mod's {@code canBeAttackedWithItem} / {@code isImmuneToExplosions} answers, and its call to the super method (whose legacy default asks
 * the modern method again) reaches the modern answer once instead of going round.
 */
class HostHookForwards1122Test {
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException {
        var dist = FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, Dist.CLIENT);
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void entityHostAsksTheModsHooks() throws ReflectiveOperationException {
        check(EntityHost1122.class);
    }

    @Test
    void mobHostAsksTheModsHooks() throws ReflectiveOperationException {
        check(MobHost1122.class);
    }

    private static void check(Class<? extends net.minecraft.world.entity.Entity> hostClass) throws ReflectiveOperationException {
        var unsafeField = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafeField.setAccessible(true);
        var unsafe = (sun.misc.Unsafe) unsafeField.get(null);
        var host = (net.minecraft.world.entity.Entity) unsafe.allocateInstance(hostClass);
        var legacy = new testmod1122.HookEntity(host);
        var legacyField = hostClass.getDeclaredField("legacy");
        legacyField.setAccessible(true);
        legacyField.set(host, legacy);

        assertTrue(host.isAttackable());
        assertEquals(1, legacy.attackCalls);
        legacy.attackable = false;
        assertFalse(host.isAttackable());
        assertEquals(2, legacy.attackCalls);

        assertFalse(host.ignoreExplosion(null));
        assertEquals(1, legacy.explosionCalls);
        legacy.immune = true;
        assertTrue(host.ignoreExplosion(null));
        assertEquals(2, legacy.explosionCalls);
        // the mod's answer, and the modern default through the mod's call of super (no endless loop)
        assertFalse(host.isInvulnerable());
        legacy.godMode = true;
        assertTrue(host.isInvulnerable());
        assertEquals(net.minecraft.world.level.material.PushReaction.NORMAL, host.getPistonPushReaction());
        legacy.immovable = true;
        assertEquals(net.minecraft.world.level.material.PushReaction.BLOCK, host.getPistonPushReaction());
        // canBeRidden(vehicle): asked of the rider when it mounts (the modern canRide)
        assertEquals(Boolean.TRUE, HostForwards1122.canRide(legacy, null));
        legacy.ridesNothing = true;
        assertEquals(Boolean.FALSE, HostForwards1122.canRide(legacy, null));
        // canPassengerSteer: the mod says which side moves its vehicle
        assertFalse(host.isControlledByLocalInstance());
        legacy.steersHere = true;
        assertTrue(host.isControlledByLocalInstance());
        // isEntityEqual: nothing else is the entity until the mod names its part
        assertFalse(HostForwards1122.sameEntity(legacy, null));
        // canBeLeashedTo belongs to living entities: a plain entity leaves the modern lead check alone
        assertEquals(null, HostForwards1122.leashableBy(legacy, null));
    }
}
