package org.kylebeep.legacyconnector.v1_7_10.entity;

import java.lang.reflect.Method;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Protected members of modern vanilla entities that legacy calls on a view need (a host reaches its own through super). Looked up
 * once; a missing member falls back to a neutral answer.
 */
public final class ModernAccess {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Entities");

    private ModernAccess() {}

    private static Method find(Class<?> owner, String name, Class<?>... params) {
        try {
            return ObfuscationReflectionHelper.findMethod(owner, name, params);
        } catch (RuntimeException e) {
            LOG.warn("Modern member {}.{} not found: {}", owner.getSimpleName(), name, e.toString());
            return null;
        }
    }

    private static final class Living {
        static final Method MAGIC_ABSORB = find(LivingEntity.class, "getDamageAfterMagicAbsorb", DamageSource.class, float.class);
        static final Method ARMOR_ABSORB = find(LivingEntity.class, "getDamageAfterArmorAbsorb", DamageSource.class, float.class);
        static final Method DECREASE_AIR = find(LivingEntity.class, "decreaseAirSupply", int.class);
        static final Method TICK_DEATH = find(LivingEntity.class, "tickDeath");
    }

    private static final class Mobs {
        static final Method DROP_CUSTOM = find(net.minecraft.world.entity.Mob.class, "dropCustomDeathLoot",
                net.minecraft.server.level.ServerLevel.class, DamageSource.class, boolean.class);
    }

    /**
     * Legacy {@code EntityLiving.dropEquipment(recentlyHit, looting)} on a vanilla mob (not a hosted one, which reaches it through
     * super): the mob drops the gear it wears by its drop chances, as the game does at death.
     */
    public static void dropMobEquipment(net.minecraft.world.entity.Mob mob, boolean recentlyHit) {
        if (!(mob.level() instanceof net.minecraft.server.level.ServerLevel server)) return;
        call(Mobs.DROP_CUSTOM, mob, null, server, server.damageSources().generic(), recentlyHit);
    }

    private static final class Hanging {
        static final Method SET_DIRECTION = find(net.minecraft.world.entity.decoration.HangingEntity.class, "setDirection", net.minecraft.core.Direction.class);
    }

    /** Turns a hanging entity (painting, item frame) to face {@code direction}, recomputing its box. */
    public static void setHangingDirection(net.minecraft.world.entity.decoration.HangingEntity entity, net.minecraft.core.Direction direction) {
        call(Hanging.SET_DIRECTION, entity, null, direction);
    }

    private static final class Wolves {
        static final Method SET_COLLAR_COLOR = find(net.minecraft.world.entity.animal.Wolf.class, "setCollarColor", net.minecraft.world.item.DyeColor.class);
    }

    public static void setCollarColor(net.minecraft.world.entity.animal.Wolf wolf, net.minecraft.world.item.DyeColor color) {
        if (Wolves.SET_COLLAR_COLOR != null) call(Wolves.SET_COLLAR_COLOR, wolf, null, color);
    }

    private static final class Blazes {
        static final Method SET_CHARGED = find(net.minecraft.world.entity.monster.Blaze.class, "setCharged", boolean.class);
    }

    /** Sets a blaze alight, as before it shoots. */
    public static void setCharged(net.minecraft.world.entity.monster.Blaze blaze, boolean charged) {
        call(Blazes.SET_CHARGED, blaze, null, charged);
    }

    private static final class Pigs {
        static final java.lang.reflect.Field STEERING = findField(net.minecraft.world.entity.animal.Pig.class, "steering");
    }

    /** Puts a saddle on a pig or takes it off without a sound or a drop (the game's own method only puts it on). */
    public static void setSaddled(net.minecraft.world.entity.animal.Pig pig, boolean saddled) {
        try {
            if (Pigs.STEERING != null && Pigs.STEERING.get(pig) instanceof net.minecraft.world.entity.ItemBasedSteering steering) steering.setSaddle(saddled);
        } catch (IllegalAccessException e) {
            // made accessible by findField
        }
    }

    /** Synced values the game sets in its own tick only; an entity that is only drawn never ticks. */
    private static final class Shown {
        static final java.lang.reflect.Field POWERED = findField(net.minecraft.world.entity.monster.Creeper.class, "DATA_IS_POWERED");
        static final java.lang.reflect.Field CREEPY = findField(net.minecraft.world.entity.monster.EnderMan.class, "DATA_CREEPY");
        static final java.lang.reflect.Field CONVERTING = findField(net.minecraft.world.entity.monster.ZombieVillager.class, "DATA_CONVERTING_ID");
        static final java.lang.reflect.Field FUEL = findField(net.minecraft.world.entity.vehicle.MinecartFurnace.class, "DATA_ID_FUEL");
        static final java.lang.reflect.Field FUSE = findField(net.minecraft.world.entity.vehicle.MinecartTNT.class, "fuse");
        static final java.lang.reflect.Field ATTACK = findField(net.minecraft.world.entity.animal.IronGolem.class, "attackAnimationTick");
        static final java.lang.reflect.Field FLOWER = findField(net.minecraft.world.entity.animal.IronGolem.class, "offerFlowerTick");
    }

    @SuppressWarnings("unchecked")
    private static void show(java.lang.reflect.Field data, net.minecraft.world.entity.Entity entity, boolean value) {
        if (data == null) return;
        try {
            entity.getEntityData().set((net.minecraft.network.syncher.EntityDataAccessor<Boolean>) data.get(null), value);
        } catch (IllegalAccessException e) {
            // made accessible by findField
        }
    }

    public static void showPowered(net.minecraft.world.entity.monster.Creeper creeper, boolean powered) {
        show(Shown.POWERED, creeper, powered);
    }

    public static void showCreepy(net.minecraft.world.entity.monster.EnderMan enderman, boolean creepy) {
        show(Shown.CREEPY, enderman, creepy);
    }

    public static void showConverting(net.minecraft.world.entity.monster.ZombieVillager zombie, boolean converting) {
        show(Shown.CONVERTING, zombie, converting);
    }

    public static void showBurning(net.minecraft.world.entity.vehicle.MinecartFurnace cart, boolean burning) {
        show(Shown.FUEL, cart, burning);
    }

    public static void showFuse(net.minecraft.world.entity.vehicle.MinecartTNT cart, int fuse) {
        set(Shown.FUSE, cart, fuse);
    }

    public static void showArms(net.minecraft.world.entity.animal.IronGolem golem, int attack, int flower) {
        set(Shown.ATTACK, golem, attack);
        set(Shown.FLOWER, golem, flower);
    }

    private static final class Horses {
        static final Method SET_TYPE_VARIANT = find(net.minecraft.world.entity.animal.horse.Horse.class, "setTypeVariant", int.class);
    }

    /** A horse's coat colour and markings as one value (colour | markings << 8, as 1.7.10 stored it). */
    public static void setHorseTypeVariant(net.minecraft.world.entity.animal.horse.Horse horse, int variant) {
        if (Horses.SET_TYPE_VARIANT != null) {
            call(Horses.SET_TYPE_VARIANT, horse, null, variant);
        } else {
            horse.setVariant(net.minecraft.world.entity.animal.horse.Variant.byId(variant & 255));
        }
    }

    private static java.lang.reflect.Field findField(Class<?> owner, String name) {
        try {
            return ObfuscationReflectionHelper.findField(owner, name);
        } catch (RuntimeException e) {
            LOG.warn("Modern member {}.{} not found: {}", owner.getSimpleName(), name, e.toString());
            return null;
        }
    }

    private static void set(java.lang.reflect.Field f, Object target, Object value) {
        if (f == null) return;
        try {
            f.set(target, value);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // keeps the modern default
        }
    }

    private static final class State {
        static final java.lang.reflect.Field STUCK = findField(net.minecraft.world.entity.Entity.class, "stuckSpeedMultiplier");
        static final java.lang.reflect.Field DEATH_SCORE = findField(LivingEntity.class, "deathScore");
    }

    /** Whether something the entity is caught in (a web) slows its next move. */
    public static boolean stuck(net.minecraft.world.entity.Entity entity) {
        try {
            return State.STUCK != null && State.STUCK.get(entity) instanceof net.minecraft.world.phys.Vec3 v && v.lengthSqr() > 1.0E-7D;
        } catch (IllegalAccessException e) {
            return false;
        }
    }

    /** What the next move is slowed by (zero: nothing). */
    public static void setStuck(net.minecraft.world.entity.Entity entity, net.minecraft.world.phys.Vec3 factor) {
        set(State.STUCK, entity, factor);
    }

    /** The score a player is awarded for killing the entity. */
    public static int deathScore(LivingEntity entity) {
        try {
            return State.DEATH_SCORE == null ? 0 : State.DEATH_SCORE.getInt(entity);
        } catch (IllegalAccessException e) {
            return 0;
        }
    }

    public static void setDeathScore(LivingEntity entity, int score) {
        set(State.DEATH_SCORE, entity, score);
    }

    private static final class Falling {
        static final java.lang.reflect.Field BLOCK_STATE = findField(net.minecraft.world.entity.item.FallingBlockEntity.class, "blockState");
        static final java.lang.reflect.Field HURT_ENTITIES = findField(net.minecraft.world.entity.item.FallingBlockEntity.class, "hurtEntities");
        static final java.lang.reflect.Field BLOCKS_BUILDING = findField(net.minecraft.world.entity.Entity.class, "blocksBuilding");
    }

    /** What a modern falling block entity is (its private constructor's job, for one made through its type). */
    public static void setFallingBlockState(net.minecraft.world.entity.item.FallingBlockEntity entity, net.minecraft.world.level.block.state.BlockState state) {
        set(Falling.BLOCK_STATE, entity, state);
        set(Falling.BLOCKS_BUILDING, entity, true);
    }

    public static void setFallingBlockHurts(net.minecraft.world.entity.item.FallingBlockEntity entity, boolean hurts) {
        if (hurts) entity.setHurtsEntities(2.0F, 40);
        else set(Falling.HURT_ENTITIES, entity, false);
    }

    private static final class Zombies {
        static final Method START_CONVERTING = find(net.minecraft.world.entity.monster.ZombieVillager.class, "startConverting", java.util.UUID.class, int.class);
    }

    /** Starts curing a zombie villager (it turns back into a villager after {@code ticks}). */
    public static void startZombieConversion(net.minecraft.world.entity.monster.ZombieVillager zombie, int ticks) {
        call(Zombies.START_CONVERTING, zombie, null, null, ticks);
    }

    public static void tickDeath(LivingEntity entity) {
        call(Living.TICK_DEATH, entity, null);
    }

    private static Object call(Method m, Object target, Object fallback, Object... args) {
        if (m == null) return fallback;
        try {
            return m.invoke(target, args);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return fallback;
        }
    }

    public static float damageAfterMagicAbsorb(LivingEntity entity, DamageSource source, float amount) {
        return (Float) call(Living.MAGIC_ABSORB, entity, amount, source, amount);
    }

    public static float damageAfterArmorAbsorb(LivingEntity entity, DamageSource source, float amount) {
        return (Float) call(Living.ARMOR_ABSORB, entity, amount, source, amount);
    }

    public static int decreaseAirSupply(LivingEntity entity, int air) {
        return (Integer) call(Living.DECREASE_AIR, entity, air - 1, air);
    }
}
