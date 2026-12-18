package org.kylepitcock.legacyconnector.v1_12_2.entity;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import org.kylepitcock.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/**
 * Methods of a 1.12.2 entity that the game asked it and that the hosts forward when the mod's class declares them: being added to and
 * removed from the world, taking, adding and removing riders, riders interacting and being thrown off under water, invulnerability to a
 * damage source and a living entity's blocked movement. A null answer means "not overridden": the host keeps the modern behaviour. Adding and
 * removing riders call back into the modern method from the legacy default; the guards send that call to the modern one.
 */
public final class HostForwards1122 {
    private static final ThreadLocal<Boolean> IN_ADD = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final ThreadLocal<Boolean> IN_REMOVE = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private HostForwards1122() {}

    private static boolean declares(Entity legacy, String name, Class<?>... params) {
        return legacy != null && Hosts1122.overrides(legacy.getClass(), name, params);
    }

    private static Object run(Entity legacy, String what, java.util.function.Supplier<Object> call) {
        try {
            return call.get();
        } catch (RuntimeException | LinkageError e) {
            Hosts1122.failed(legacy.getClass(), what, e);
            return null;
        }
    }

    /** Forge 1.12.2's {@code onAddedToWorld}, after the modern entity joined its level. */
    public static void added(Entity legacy) {
        if (declares(legacy, "onAddedToWorld")) run(legacy, "onAddedToWorld", () -> {
            legacy.onAddedToWorld();
            return null;
        });
    }

    /** Forge 1.12.2's {@code onRemovedFromWorld}, after the modern entity left its level. */
    public static void removed(Entity legacy) {
        if (declares(legacy, "onRemovedFromWorld")) run(legacy, "onRemovedFromWorld", () -> {
            legacy.onRemovedFromWorld();
            return null;
        });
    }

    /** {@code canFitPassenger}: how many riders the entity takes (a two-seat vehicle). */
    public static Boolean canFit(Entity legacy, net.minecraft.world.entity.Entity passenger) {
        if (!declares(legacy, "canFitPassenger", Entity.class)) return null;
        Entity rider = EntityBridge1122.wrap(passenger);
        return rider == null ? null : (Boolean) run(legacy, "canFitPassenger", () -> legacy.mcc$canFitPassenger(rider));
    }

    /** {@code canBeRidden(vehicle)}, asked of the rider when it mounts: whether it may ride that vehicle (the modern {@code canRide}). */
    public static Boolean canRide(Entity legacy, net.minecraft.world.entity.Entity vehicle) {
        if (!declares(legacy, "canBeRidden", Entity.class)) return null;
        Entity mount = vehicle == null ? null : EntityBridge1122.wrap(vehicle);
        return (Boolean) run(legacy, "canBeRidden", () -> legacy.mcc$canBeRidden(mount));
    }

    /**
     * {@code EntityLiving.canBeLeashedTo(player)}, asked when a player uses a lead on the entity; null when the class does not override it
     * (the modern check then stands).
     */
    public static Boolean leashableBy(Entity legacy, net.minecraft.world.entity.player.Player player) {
        if (!(legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving living)
                || !declares(legacy, "canBeLeashedTo", legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.class)) return null;
        if (!(EntityBridge1122.wrap(player) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer holder)) return null;
        return (Boolean) run(legacy, "canBeLeashedTo", () -> living.canBeLeashedTo(holder));
    }

    /** {@code addPassenger}: true when the mod's method took the rider (its default adds it through the modern method). */
    public static boolean addPassenger(Entity legacy, net.minecraft.world.entity.Entity passenger) {
        if (IN_ADD.get() || !declares(legacy, "addPassenger", Entity.class)) return false;
        Entity rider = EntityBridge1122.wrap(passenger);
        if (rider == null) return false;
        IN_ADD.set(Boolean.TRUE);
        try {
            return run(legacy, "addPassenger", () -> {
                legacy.mcc$addPassenger(rider);
                return Boolean.TRUE;
            }) != null;
        } finally {
            IN_ADD.set(Boolean.FALSE);
        }
    }

    /** {@code removePassenger}: true when the mod's method handled it. */
    public static boolean removePassenger(Entity legacy, net.minecraft.world.entity.Entity passenger) {
        if (IN_REMOVE.get() || !declares(legacy, "removePassenger", Entity.class)) return false;
        Entity rider = EntityBridge1122.wrap(passenger);
        if (rider == null) return false;
        IN_REMOVE.set(Boolean.TRUE);
        try {
            return run(legacy, "removePassenger", () -> {
                legacy.mcc$removePassenger(rider);
                return Boolean.TRUE;
            }) != null;
        } finally {
            IN_REMOVE.set(Boolean.FALSE);
        }
    }

    /** Whether the modern removePassenger runs because the mod's own method called its default. */
    public static boolean removing() {
        return IN_REMOVE.get();
    }

    /** Forge's {@code canRiderInteract}: a rider may hit and use things around it. */
    public static Boolean riderInteract(Entity legacy) {
        return declares(legacy, "canRiderInteract") ? (Boolean) run(legacy, "canRiderInteract", legacy::canRiderInteract) : null;
    }

    /** {@code shouldDismountInWater(rider)}: whether the rider is thrown off under water. */
    public static Boolean dismountsUnderwater(Entity legacy, net.minecraft.world.entity.Entity passenger) {
        if (!declares(legacy, "shouldDismountInWater", Entity.class)) return null;
        Entity rider = passenger == null ? null : EntityBridge1122.wrap(passenger);
        return (Boolean) run(legacy, "shouldDismountInWater", () -> legacy.mcc$shouldDismountInWater(rider));
    }

    /** {@code isEntityInvulnerable(source)}. */
    public static boolean invulnerable(Entity legacy, net.minecraft.world.damagesource.DamageSource source) {
        if (!declares(legacy, "isEntityInvulnerable", legacyconnector.v1_12_2.net.minecraft.util.DamageSource.class)) return false;
        var legacySource = legacyconnector.v1_12_2.net.minecraft.util.DamageSource.mcc$of(source);
        return legacySource != null && Boolean.TRUE.equals(run(legacy, "isEntityInvulnerable", () -> legacy.isEntityInvulnerable(legacySource)));
    }

    /** {@code isMovementBlocked} of a living entity (growing, stuck, ridden). */
    public static Boolean movementBlocked(Entity legacy) {
        if (!(legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living) || !declares(legacy, "isMovementBlocked")) return null;
        return (Boolean) run(legacy, "isMovementBlocked", living::mcc$isMovementBlocked);
    }

    /**
     * The hooks below are answered by the legacy defaults through the modern method (canBeAttackedWithItem asks isAttackable, ...): a mod's
     * override that calls its super method comes back here, and is then sent to the modern method instead of round again.
     */
    private static final ThreadLocal<java.util.ArrayList<Object>> ACTIVE = ThreadLocal.withInitial(java.util.ArrayList::new);

    private static Object guarded(Entity legacy, String what, java.util.function.Supplier<Object> call) {
        var active = ACTIVE.get();
        for (int i = 0; i < active.size(); i += 2) if (active.get(i) == legacy && active.get(i + 1) == what) return null;
        active.add(legacy);
        active.add(what);
        try {
            return run(legacy, what, call);
        } finally {
            active.remove(active.size() - 1);
            active.remove(active.size() - 1);
        }
    }

    /** {@code canBeAttackedWithItem}: whether a player's hit reaches the entity (the modern {@code isAttackable}). */
    public static Boolean attackable(Entity legacy) {
        return declares(legacy, "canBeAttackedWithItem") ? (Boolean) guarded(legacy, "canBeAttackedWithItem", legacy::canBeAttackedWithItem) : null;
    }

    /** {@code isImmuneToExplosions}: explosions neither hurt nor push the entity (the modern {@code ignoreExplosion}). */
    public static Boolean immuneToExplosions(Entity legacy) {
        return declares(legacy, "isImmuneToExplosions") ? (Boolean) guarded(legacy, "isImmuneToExplosions", legacy::isImmuneToExplosions) : null;
    }

    /**
     * {@code canExplosionDestroyBlock}: the exploding entity may spare a block (the modern {@code shouldBlockExplode}); the mod gets the
     * legacy view of the modern explosion.
     */
    public static Boolean explosionDestroys(Entity legacy, net.minecraft.world.level.Explosion explosion, net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state, float power) {
        if (!declares(legacy, "canExplosionDestroyBlock", legacyconnector.v1_12_2.net.minecraft.world.Explosion.class, legacyconnector.v1_12_2.net.minecraft.world.World.class,
                legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState.class, float.class)) return null;
        var old = org.kylepitcock.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(state);
        if (old == null) return null;
        var view = legacyconnector.v1_12_2.net.minecraft.world.Explosion.mcc$of(legacy.getEntityWorld(), legacy, explosion);
        return (Boolean) guarded(legacy, "canExplosionDestroyBlock",
                () -> legacy.canExplosionDestroyBlock(view, legacy.getEntityWorld(), legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos), old, power));
    }

    /** {@code getExplosionResistance}: the exploding entity's resistance of a block (the modern {@code getBlockExplosionResistance}; same units). */
    public static Float explosionResistance(Entity legacy, net.minecraft.world.level.Explosion explosion, net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state) {
        if (!declares(legacy, "getExplosionResistance", legacyconnector.v1_12_2.net.minecraft.world.Explosion.class, legacyconnector.v1_12_2.net.minecraft.world.World.class,
                legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState.class)) return null;
        var old = org.kylepitcock.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(state);
        if (old == null) return null;
        var view = legacyconnector.v1_12_2.net.minecraft.world.Explosion.mcc$of(legacy.getEntityWorld(), legacy, explosion);
        return (Float) guarded(legacy, "getExplosionResistance",
                () -> legacy.getExplosionResistance(view, legacy.getEntityWorld(), legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos), old));
    }

    /** {@code canPassengerSteer}: this side moves the entity (its rider steers it here); the modern {@code isControlledByLocalInstance}. */
    public static Boolean steeredHere(Entity legacy) {
        return declares(legacy, "canPassengerSteer") ? (Boolean) guarded(legacy, "canPassengerSteer", legacy::canPassengerSteer) : null;
    }

    /** {@code isEntityEqual(other)}: a part of a multi-part entity counts as the entity (the modern {@code is}); true or null. */
    public static boolean sameEntity(Entity legacy, net.minecraft.world.entity.Entity other) {
        if (other == null || !declares(legacy, "isEntityEqual", Entity.class)) return false;
        Entity wrapped = EntityBridge1122.wrap(other);
        return wrapped != null && Boolean.TRUE.equals(guarded(legacy, "isEntityEqual", () -> legacy.isEntityEqual(wrapped)));
    }

    /** {@code getIsInvulnerable}: the entity's own invulnerable flag (the modern {@code isInvulnerable}). */
    public static Boolean invulnerableFlag(Entity legacy) {
        return declares(legacy, "getIsInvulnerable") ? (Boolean) guarded(legacy, "getIsInvulnerable", legacy::getIsInvulnerable) : null;
    }

    /** {@code getPushReaction}: what a piston does to the entity (the modern {@code getPistonPushReaction}). */
    public static net.minecraft.world.level.material.PushReaction pushReaction(Entity legacy) {
        if (!declares(legacy, "getPushReaction")) return null;
        Object r = guarded(legacy, "getPushReaction", legacy::getPushReaction);
        if (!(r instanceof Enum<?> e)) return null;
        try {
            return net.minecraft.world.level.material.PushReaction.valueOf(e.name());
        } catch (IllegalArgumentException unknown) {
            return null;
        }
    }

    /**
     * {@code getCollisionBox(other)}: a box of {@code other} this entity bumps into although {@code other} is not solid by itself (boats
     * and carts against pushable entities); the modern {@code canCollideWith}.
     */
    public static boolean collidesWith(Entity legacy, net.minecraft.world.entity.Entity other) {
        if (other == null || !declares(legacy, "getCollisionBox", Entity.class)) return false;
        Entity view = EntityBridge1122.wrap(other);
        return view != null && guarded(legacy, "getCollisionBox", () -> legacy.getCollisionBox(view)) != null;
    }

    /** {@code canDropLoot} of a living entity (the modern {@code shouldDropLoot}). */
    public static Boolean dropsLoot(Entity legacy) {
        if (!(legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living) || !declares(legacy, "canDropLoot")) return null;
        return (Boolean) guarded(legacy, "canDropLoot", living::mcc$canDropLoot);
    }

    /** {@code canBeHitWithPotion} of a living entity (the modern {@code isAffectedByPotions}). */
    public static Boolean hitByPotions(Entity legacy) {
        if (!(legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living) || !declares(legacy, "canBeHitWithPotion")) return null;
        return (Boolean) guarded(legacy, "canBeHitWithPotion", living::canBeHitWithPotion);
    }

    /** {@code collideWithNearbyEntities} of a living entity: true when the mod's method ran in place of the modern {@code pushEntities}. */
    public static boolean pushesEntities(Entity legacy) {
        if (!(legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living) || !declares(legacy, "collideWithNearbyEntities")) return false;
        return guarded(legacy, "collideWithNearbyEntities", () -> {
            living.mcc$collideWithNearbyEntities();
            return Boolean.TRUE;
        }) != null;
    }

    /** {@code getControllingPassenger}, when the mod's class names its steering rider. */
    public static net.minecraft.world.entity.LivingEntity controller(Entity legacy, net.minecraft.world.entity.LivingEntity fallback) {
        if (!declares(legacy, "getControllingPassenger")) return fallback;
        Object rider = run(legacy, "getControllingPassenger", legacy::getControllingPassenger);
        return rider instanceof Entity r && r.mcc$entity instanceof net.minecraft.world.entity.LivingEntity living ? living : null;
    }
}
