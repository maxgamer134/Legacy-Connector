package org.kylebeep.legacyconnector.v1_7_10.entity;

import java.util.function.Function;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderEye;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderPearl;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityExpBottle;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityFireworkRocket;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityTNTPrimed;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityEgg;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityFireball;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityLargeFireball;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityPotion;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntitySmallFireball;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntitySnowball;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityThrowable;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityWitherSkull;
import legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.hurtingprojectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.EyeOfEnder;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEgg;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownExperienceBottle;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.entity.projectile.hurtingprojectile.WitherSkull;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/**
 * The 1.7.10 class of the game's own thrown and burning things: shields, magnets and explosion rules of mods ask {@code instanceof EntityThrowable},
 * {@code EntityFireball}, {@code IProjectile} or {@code EntityTNTPrimed}. A projectile 1.7.10 did not have is of the nearest base class.
 */
public final class VanillaThings1710 {
    private VanillaThings1710() {}

    /** The object that stands for {@code modern}, or null when it is none of these. */
    public static legacyconnector.v1_7_10.net.minecraft.entity.Entity create(Entity modern) {
        Function<World, legacyconnector.v1_7_10.net.minecraft.entity.Entity> made = switch (modern) {
            case Snowball s -> EntitySnowball::new;
            case ThrownEgg e -> EntityEgg::new;
            case ThrownEnderpearl p -> EntityEnderPearl::new;
            case ThrownPotion p -> EntityPotion::new;
            case ThrownExperienceBottle b -> EntityExpBottle::new;
            case ThrowableProjectile t -> Thrown::new;
            case LargeFireball f -> EntityLargeFireball::new;
            case SmallFireball f -> EntitySmallFireball::new;
            case WitherSkull s -> EntityWitherSkull::new;
            case AbstractHurtingProjectile h -> Fireball::new;
            case PrimedTnt t -> EntityTNTPrimed::new;
            case FireworkRocketEntity r -> EntityFireworkRocket::new;
            case EyeOfEnder e -> EntityEnderEye::new;
            default -> null;
        };
        if (made == null) return null;
        World world = World.mcc$wrap(modern.level());
        try {
            return (legacyconnector.v1_7_10.net.minecraft.entity.Entity) EntityBridge.construct(modern, () -> made.apply(world));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static final class Thrown extends EntityThrowable {
        Thrown(World world) {
            super(world);
        }

        @Override
        protected void onImpact(MovingObjectPosition hit) {
        }
    }

    private static final class Fireball extends EntityFireball {
        Fireball(World world) {
            super(world);
        }

        @Override
        protected void onImpact(MovingObjectPosition hit) {
        }
    }
}
