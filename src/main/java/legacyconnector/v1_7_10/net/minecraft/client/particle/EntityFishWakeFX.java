package legacyconnector.v1_7_10.net.minecraft.client.particle;

import legacyconnector.v1_7_10.net.minecraft.world.World;

/** "wake": the trail of a fish on its way to the hook. */
public class EntityFishWakeFX extends EntityFX {
    public EntityFishWakeFX(World world, double x, double y, double z, double vx, double vy, double vz) {
        super(world, x, y, z, 0.0D, 0.0D, 0.0D);
        this.particleRed = 1.0F;
        this.particleGreen = 1.0F;
        this.particleBlue = 1.0F;
        setParticleTextureIndex(19);
        setSize(0.01F, 0.01F);
        this.particleMaxAge = (int) (8.0D / (Math.random() * 0.8D + 0.2D));
        this.particleGravity = 0.0F;
        mcc$set$motionX(this, vx);
        mcc$set$motionY(this, vy);
        mcc$set$motionZ(this, vz);
    }

    @Override
    public void onUpdate() {
        mcc$savePrev();
        mcc$set$motionY(this, mcc$get$motionY(this) - particleGravity);
        moveEntity(mcc$get$motionX(this), mcc$get$motionY(this), mcc$get$motionZ(this));
        mcc$scaleMotion(0.9800000190734863D, 0.9800000190734863D, 0.9800000190734863D);
        int age = 60 - particleMaxAge;
        setSize(age * 0.001F, age * 0.001F);
        setParticleTextureIndex(19 + age % 4);
        if (particleMaxAge-- <= 0) setDead();
    }
}
