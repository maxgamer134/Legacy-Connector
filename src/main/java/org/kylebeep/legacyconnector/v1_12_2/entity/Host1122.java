package org.kylebeep.legacyconnector.v1_12_2.entity;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import net.minecraft.world.damagesource.DamageSource;

/**
 * A modern entity that runs a 1.12.2 mod entity. The host forwards its modern hooks (tick, damage, saving, interaction, ...) to the
 * legacy object; the shim's legacy base classes, reached through {@code super}, call back into the host's vanilla implementations
 * ({@code mcc$super*}) so behaviour composes as it did on 1.12.2.
 */
public interface Host1122 extends org.kylebeep.legacyconnector.core.SolidBoxes.Owner, org.kylebeep.legacyconnector.core.LegacyMobRules.Shoved,
        org.kylebeep.legacyconnector.core.UnreadHosted.Unmade, org.kylebeep.legacyconnector.core.degraded.GapSubject {
    @Override
    default Object gapSubject() {
        return mcc$legacy();
    }

    /** The legacy object (null on a client until its spawn data arrived). */
    Entity mcc$legacy();

    @Override
    default boolean legacyconnector$unmade() {
        return mcc$legacy() == null;
    }

    /** A push from another entity goes through the mod's own {@code addVelocity}, which may take none. */
    @Override
    default void mcc$shove(double x, double y, double z) {
        Entity legacy = mcc$legacy();
        if (legacy != null) legacy.addVelocity(x, y, z);
        else ((net.minecraft.world.entity.Entity) this).push(x, y, z);
    }

    void mcc$superTick();

    void mcc$superBaseTick();

    boolean mcc$superHurt(DamageSource source, float amount);

    void mcc$setSize(float width, float height);

    /** Vanilla landing (causeFallDamage, with the multiplier and source of the fall being processed). */
    void mcc$superFall(float distance, float multiplier);

    /** Vanilla ladder rule (LivingEntity.onClimbable); false for entities that are not living. */
    default boolean mcc$superOnClimbable() {
        return false;
    }

    /** Vanilla handling of being below the world (onBelowWorld). */
    void mcc$superOutOfWorld();

    /** Vanilla lightning hit (thunderHit). */
    void mcc$superThunderHit(net.minecraft.server.level.ServerLevel level, net.minecraft.world.entity.LightningBolt bolt);

    /** Vanilla push of two entities that touch (push). */
    void mcc$superPush(net.minecraft.world.entity.Entity other);

    /** Vanilla placement of a passenger (positionRider). */
    void mcc$superPositionRider(net.minecraft.world.entity.Entity passenger);

    /** Vanilla tick while riding (rideTick). */
    void mcc$superRideTick();

    /** Vanilla client position interpolation (lerpTo). */
    void mcc$superLerpTo(double x, double y, double z, float yaw, float pitch, int steps);

    /** Vanilla handling of the server's velocity packet (lerpMotion): what a mod's {@code setVelocity} reaches through {@code super}. */
    void mcc$superLerpMotion(double x, double y, double z);

    /** The vanilla middle-click stack (getPickResult). */
    net.minecraft.world.item.ItemStack mcc$superPickResult();

    /** The vanilla steering rider (getControllingPassenger). */
    net.minecraft.world.entity.LivingEntity mcc$superControllingPassenger();

    /** Vanilla handling of an entity event byte (handleEntityEvent). */
    void mcc$superHandleEntityEvent(byte id);

    /** The box of a class with its own {@code getCollisionBoundingBox}. */
    @Override
    default net.minecraft.world.phys.AABB mcc$solidBox() {
        Entity legacy = mcc$legacy();
        if (legacy == null || !Hosts1122.overrides(legacy.getClass(), "getCollisionBoundingBox")) return null;
        var box = legacy.getCollisionBoundingBox();
        return box == null ? null : box.mcc$modern();
    }

    default net.minecraft.world.entity.Entity mcc$self() {
        return (net.minecraft.world.entity.Entity) this;
    }
}
