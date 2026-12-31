package org.kylebeep.legacyconnector.v1_7_10.entity;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.world.damagesource.DamageSource;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/**
 * Per-host state of the modern hooks that are handed to the legacy object (the fall being processed) and the checks for
 * whether a legacy class changed a hook at all (otherwise the host keeps the vanilla behaviour).
 */
final class LegacyHookState {
    /** The vanilla causeFallDamage of the host. */
    interface FallFunction {
        boolean apply(float distance, float multiplier, DamageSource source);
    }

    /**
     * The fire an entity stands in burns it through its own {@code dealFireDamage} (1.7.10's moveEntity called it; fire-proof items and vehicles leave
     * it empty); true when the mod has one and it was asked.
     */
    static boolean ownFireDamage(Entity legacy, DamageSource source, float amount) {
        if (!source.is(net.minecraft.world.damagesource.DamageTypes.IN_FIRE) || !LegacyHosts.overrides(legacy.getClass(), "dealFireDamage", int.class)) return false;
        legacy.dealFireDamage(Math.max(1, Math.round(amount)));
        return true;
    }

    /** The lava an entity touches burns it through its own {@code setOnFireFromLava}; true when the mod has one and it was asked. */
    static boolean ownLavaDamage(Entity legacy) {
        if (legacy == null || !LegacyHosts.overrides(legacy.getClass(), "setOnFireFromLava")) return false;
        legacy.setOnFireFromLava();
        return true;
    }

    boolean inFall;
    private float fallMultiplier = 1.0F;
    private DamageSource fallSource;
    private boolean fallResult;

    /** Runs the legacy {@code fall} for a modern landing; its base hands it back through {@link #superFall}. */
    boolean fall(Entity legacy, float distance, float multiplier, DamageSource source) {
        fallMultiplier = multiplier;
        fallSource = source;
        fallResult = false;
        inFall = true;
        try {
            legacy.mcc$fall(distance);
        } finally {
            inFall = false;
            fallSource = null;
        }
        return fallResult;
    }

    void superFall(float distance, FallFunction vanilla, DamageSource fallback) {
        boolean was = inFall;
        inFall = true;
        try {
            fallResult = vanilla.apply(distance, fallMultiplier, fallSource != null ? fallSource : fallback);
        } finally {
            inFall = was;
        }
    }

    // ------------------------------------------------------------------ fall bookkeeping (updateFallState)

    /** The vanilla checkFallDamage of the host. */
    interface FallStateFunction {
        void apply(double y, boolean onGround, net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.BlockPos pos);
    }

    boolean inFallState;
    private net.minecraft.world.level.block.state.BlockState fallStateBlock;
    private net.minecraft.core.BlockPos fallStatePos;

    /** Runs the legacy {@code updateFallState} for a modern move; its base hands it back through {@link #superFallState}. */
    void fallState(Entity legacy, double y, boolean onGround, net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.BlockPos pos) {
        fallStateBlock = state;
        fallStatePos = pos;
        inFallState = true;
        try {
            legacy.mcc$updateFallState(y, onGround);
        } finally {
            inFallState = false;
            fallStateBlock = null;
            fallStatePos = null;
        }
    }

    void superFallState(double y, boolean onGround, FallStateFunction vanilla, net.minecraft.world.entity.Entity self) {
        var state = fallStateBlock;
        var pos = fallStatePos;
        if (state == null || pos == null) {
            pos = self.getOnPos();
            state = self.level().getBlockState(pos);
        }
        boolean was = inFallState;
        inFallState = true;
        try {
            vanilla.apply(y, onGround, state, pos);
        } finally {
            inFallState = was;
        }
    }

    // ------------------------------------------------------------------ pushOutOfBlocks, isOnLadder

    boolean inPushOut;
    boolean inLadder;

    void pushOut(Entity legacy, double x, double y, double z) {
        inPushOut = true;
        try {
            legacy.pushOutOfBlocks(x, y, z);
        } finally {
            inPushOut = false;
        }
    }

    void superPushOut(Runnable vanilla) {
        boolean was = inPushOut;
        inPushOut = true;
        try {
            vanilla.run();
        } finally {
            inPushOut = was;
        }
    }

    boolean ladder(Entity legacy) {
        inLadder = true;
        try {
            return ((legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase) legacy).isOnLadder();
        } finally {
            inLadder = false;
        }
    }

    // ------------------------------------------------------------------ which legacy hooks a mod class changed (cached per class)

    /** A legacy fishing hook on the server with no angler (reloaded from a save, or spawned without a cast): it can never reel in, so it goes. */
    static boolean anglerless(Entity legacy) {
        return legacy instanceof legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityFishHook h && legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityFishHook.mcc$get$angler(h) == null;
    }

    static boolean customFallState(Entity legacy) {
        return LegacyHosts.overrides(legacy.getClass(), "updateFallState", double.class, boolean.class) || legacy.mcc$answers("updateFallState");
    }

    static boolean customLadder(Entity legacy) {
        return LegacyHosts.overrides(legacy.getClass(), "isOnLadder") || legacy.mcc$answers("isOnLadder");
    }

    static boolean customAttackable(Entity legacy) {
        Class<?> c = legacy.getClass();
        return LegacyHosts.overrides(c, "canAttackWithItem") || LegacyHosts.overrides(c, "hitByEntity", Entity.class) || legacy.mcc$answers("canAttackWithItem");
    }

    static boolean customSolidBox(Entity legacy) {
        return LegacyHosts.overrides(legacy.getClass(), "getBoundingBox");
    }

    static boolean customCollisionBox(Entity legacy) {
        return LegacyHosts.overrides(legacy.getClass(), "getCollisionBox", Entity.class);
    }

    static boolean customPushOut(Entity legacy) {
        return LegacyHosts.overrides(legacy.getClass(), "pushOutOfBlocks", double.class, double.class, double.class);
    }

    /**
     * 1.7.10 {@code canAttackWithItem}/{@code hitByEntity}: a player's attack on this entity is dropped when the first says no or the second
     * says it handled the hit itself (modern {@code skipAttackInteraction}).
     */
    static boolean skipAttack(Entity legacy, net.minecraft.world.entity.Entity attacker) {
        if (!customAttackable(legacy)) return false;
        if (!legacy.canAttackWithItem()) return true;
        Entity wrapped = EntityBridge.wrap(attacker);
        return wrapped != null && legacy.hitByEntity(wrapped);
    }

    /**
     * Modern "solid" ({@code canBeCollidedWith}): 1.7.10 made an entity solid for everything that moves by returning a box from {@code getBoundingBox}
     * (boats, carts, a mod's platforms), not by {@code canBeCollidedWith} (which only meant "can be targeted").
     */
    static boolean solid(Entity legacy) {
        if (!(customSolidBox(legacy) || legacy instanceof legacyconnector.v1_7_10.net.minecraft.entity.item.EntityBoat)) return false;
        try {
            return legacy.getBoundingBox() != null;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** The box of a class with its own {@code getBoundingBox}: it is solid with that one, not with its whole body. */
    static net.minecraft.world.phys.AABB solidBox(Entity legacy) {
        if (legacy == null || !customSolidBox(legacy)) return null;
        try {
            var box = legacy.getBoundingBox();
            return box == null ? null : box.mcc$modern();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** Modern {@code canCollideWith(other)}: the mover collides with {@code other} when its {@code getCollisionBox(other)} gives a box. */
    static boolean collidesWith(Entity legacy, net.minecraft.world.entity.Entity other) {
        if (!(customCollisionBox(legacy) || legacy instanceof legacyconnector.v1_7_10.net.minecraft.entity.item.EntityBoat)) return false;
        Entity wrapped = EntityBridge.wrap(other);
        if (wrapped == null) return false;
        try {
            return legacy.getCollisionBox(wrapped) != null;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    static EntityLightningBolt wrapBolt(net.minecraft.world.entity.LightningBolt bolt) {
        return EntityBridge.wrap(bolt) instanceof EntityLightningBolt b ? b : null;
    }

    /**
     * Where a rider that answers {@code getYOffset} itself sits on {@code vehicle}: 1.7.10 put its feet at the vehicle's y plus the vehicle's mounted offset
     * plus the rider's own offset, whatever the vehicle was. The game takes this point off the seat. On a player this holds for every rider: it was around his
     * eyes, where he could hit it, and is on top of his head in the game.
     */
    static net.minecraft.world.phys.Vec3 seat(Entity legacy, net.minecraft.world.entity.Entity host, net.minecraft.world.entity.Entity vehicle,
            net.minecraft.world.phys.Vec3 modern) {
        if (legacy == null || vehicle == null || !(vehicle instanceof net.minecraft.world.entity.player.Player) && !(LegacyHosts.overrides(legacy.getClass(), "getYOffset") || legacy.mcc$answers("getYOffset"))) return modern;
        try {
            Entity mount = EntityBridge.wrap(vehicle);
            if (mount == null) return modern;
            double y = mount.getMountedYOffset() + legacy.getYOffset() - legacy.mcc$yShift();
            return new net.minecraft.world.phys.Vec3(modern.x, vehicle.getPassengerRidingPosition(host).y - vehicle.getY() - y, modern.z);
        } catch (RuntimeException | LinkageError e) {
            LegacyHosts.failed(legacy.getClass(), "getYOffset", e);
            return modern;
        }
    }

    /** Whether the legacy class places its rider itself (updateRiderPosition or getMountedYOffset changed). */
    static boolean customRider(Entity legacy) {
        Class<?> c = legacy.getClass();
        // legacy carts seat their rider by the 1.7.10 rule (the host's box sits lower than the legacy posY)
        if (legacy instanceof legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecart || legacy instanceof legacyconnector.v1_7_10.net.minecraft.entity.item.EntityBoat) return true;
        return LegacyHosts.overrides(c, "updateRiderPosition") || LegacyHosts.overrides(c, "getMountedYOffset") || legacy.mcc$answers("updateRiderPosition");
    }

    static boolean customStepSound(Entity legacy) {
        return LegacyHosts.overrides(legacy.getClass(), "playStepSound", int.class, int.class, int.class, legacyconnector.v1_7_10.net.minecraft.block.Block.class)
                || legacy.mcc$answers("playStepSound");
    }

    static boolean customLivingSound(Entity legacy) {
        return LegacyHosts.overrides(legacy.getClass(), "playLivingSound");
    }

    /** Legacy carts interpolate the server position themselves (EntityMinecart's turnProgress). */
    static boolean customLerp(Entity legacy) {
        if (legacy instanceof legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecart || legacy instanceof legacyconnector.v1_7_10.net.minecraft.entity.item.EntityBoat) return true;
        return LegacyHosts.overrides(legacy.getClass(), "setPositionAndRotation2", double.class, double.class, double.class, float.class, float.class, int.class);
    }
}
