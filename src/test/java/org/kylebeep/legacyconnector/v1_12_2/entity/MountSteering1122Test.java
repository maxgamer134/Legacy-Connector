package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.FoodOnStickMount1122;

/** A player moves a hosted mount only while the mod's canBeSteered says so; the mount walks by itself otherwise. */
class MountSteering1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static <T extends FoodOnStickMount1122> T mount(Class<T> type, LivingEntity rider) throws Exception {
        T mount = Allocated.of(type);
        var host = Allocated.of(MobHost1122.class);
        Allocated.set(host, MobHost1122.class, "legacy", mount);
        Allocated.set(mount, Entity.class, "mcc$entity", host);
        mount.mcc$markHosted();
        mount.rider = Allocated.of(FoodOnStickMount1122.class);
        Allocated.set(mount.rider, Entity.class, "mcc$entity", rider);
        return mount;
    }

    private static LivingEntity steering(FoodOnStickMount1122 mount) {
        return ((MobHost1122) mount.mcc$entity).getControllingPassenger();
    }

    @Test
    void aPlayerSteersWhileTheModSaysSo() throws Exception {
        var player = Allocated.of(ServerPlayer.class);
        var mount = mount(FoodOnStickMount1122.class, player);
        assertNull(steering(mount), "without its food the mount walks by itself");
        assertFalse(mount.canPassengerSteer());
        mount.food = true;
        assertSame(player, steering(mount));
    }

    @Test
    void aMobRiderAndAMountWithItsOwnRuleAreLeftAlone() throws Exception {
        var zombie = Allocated.of(Zombie.class);
        assertSame(zombie, steering(mount(FoodOnStickMount1122.class, zombie)));
        var player = Allocated.of(ServerPlayer.class);
        assertSame(player, steering(mount(FoodOnStickMount1122.Own.class, player)));
    }
}
