package org.kylebeep.legacyconnector.v1_8_9.bridge;

import java.util.Arrays;
import legacyconnector.v1_12_2.net.minecraft.client.particle.Particle;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;

/**
 * A particle as the entity it was up to 1.8.9, for the time of one call that takes an entity (the loader's {@code ParticleEntities189}): it has the
 * particle's world, place, motion and size. What the call changed of it goes back to the particle. It is in no world and has no number.
 */
public final class ParticleEntity189 extends Entity {
    private final Particle particle;
    private double[] given;

    private ParticleEntity189(Particle particle) {
        super((net.minecraft.world.entity.Entity) null);
        this.particle = particle;
    }

    /** Before the call. */
    public static Entity of(Particle particle) {
        if (particle == null) return null;
        ParticleEntity189 entity = new ParticleEntity189(particle);
        particle.mcc$toEntity(entity);
        entity.given = entity.state();
        return entity;
    }

    /** Behind the call; only what the callee changed of the entity, as it may have changed the particle itself. */
    public static void back(Entity passed) {
        if (!(passed instanceof ParticleEntity189 entity)) return;
        double[] now = entity.state();
        if (!Arrays.equals(now, entity.given)) entity.particle.mcc$fromEntity(entity.given, now);
        entity.given = now;
    }

    /** Place, place before, motion, size, on the ground, dead: the order of {@code Particle.mcc$fromEntity}. */
    private double[] state() {
        return new double[] {mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), mcc$get$prevPosX(this), mcc$get$prevPosY(this), mcc$get$prevPosZ(this),
                mcc$get$motionX(this), mcc$get$motionY(this), mcc$get$motionZ(this), mcc$get$width(this), mcc$get$height(this),
                mcc$get$onGround(this) ? 1.0D : 0.0D, mcc$get$isDead(this) ? 1.0D : 0.0D};
    }

    @Override
    protected void entityInit() {}

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {}

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {}
}
