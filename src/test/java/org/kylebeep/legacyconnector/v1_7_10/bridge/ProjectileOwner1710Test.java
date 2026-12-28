package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityZombie;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityArrow;
import legacyconnector.v1_7_10.cpw.mods.fml.relauncher.ReflectionHelper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.LegacyArrowKnockback;

/** The legacy view of a modern projectile and the projectile itself share the shooter, damage, fire and knockback (#717). */
class ProjectileOwner1710Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @SuppressWarnings("unchecked")
    private static <T> T bare(Class<T> type) throws Exception {
        var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        return (T) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(type); // an entity without a world
    }

    private static class Zombie extends EntityZombie {
        Zombie() {
            super((legacyconnector.v1_7_10.net.minecraft.world.World) null);
        }
    }

    /** The mixin that gives entities their view slot is not applied in a unit test. */
    private static class Shooter extends net.minecraft.world.entity.monster.zombie.Zombie implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private Object view;

        Shooter() {
            super(null, null);
        }

        @Override
        public Object legacyconnector$slot1710() {
            return view;
        }

        @Override
        public void legacyconnector$setSlot1710(Object value) {
            view = value;
        }
    }

    @Test
    void anArrowsViewIsTheArrow() throws Exception {
        net.minecraft.world.entity.projectile.arrow.Arrow arrow = bare(net.minecraft.world.entity.projectile.arrow.Arrow.class);
        net.minecraft.world.entity.monster.zombie.Zombie shooter = bare(Shooter.class);
        shooter.setId(1);
        Zombie legacyShooter = bare(Zombie.class);
        EntityBridge.bind(legacyShooter, shooter);
        arrow.pickup = net.minecraft.world.entity.projectile.arrow.AbstractArrow.Pickup.CREATIVE_ONLY;
        arrow.setOwner(shooter);
        EntityArrow view = new EntityArrow(arrow);
        assertSame(legacyShooter, ReflectionHelper.getPrivateValue(EntityArrow.class, view, "shootingEntity"), "what a mod's arrow handler reads at EntityJoinWorldEvent");

        view.setDamage(view.getDamage() + 5.0D);
        assertEquals(arrow.getBaseDamage(), view.getDamage());
        assertTrue(arrow.getBaseDamage() >= 5.0D);
        view.setFire(200);
        assertEquals(4000, arrow.getRemainingFireTicks());
        view.setKnockbackStrength(3);
        assertEquals(3, LegacyArrowKnockback.get(arrow));

        ReflectionHelper.setPrivateValue(EntityArrow.class, view, null, "shootingEntity");
        assertNull(arrow.getOwner());
        assertNull(EntityArrow.mcc$get$shootingEntity(view));
        EntityArrow.mcc$set$shootingEntity(view, legacyShooter);
        assertSame(shooter, arrow.getOwner());
        assertEquals(net.minecraft.world.entity.projectile.arrow.AbstractArrow.Pickup.CREATIVE_ONLY, arrow.pickup, "writing the field changes the shooter only");
    }
}
