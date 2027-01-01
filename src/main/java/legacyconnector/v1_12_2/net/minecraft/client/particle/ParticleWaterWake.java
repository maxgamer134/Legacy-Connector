package legacyconnector.v1_12_2.net.minecraft.client.particle;

import legacyconnector.v1_12_2.net.minecraft.world.World;

/** The trail of a fish on its way to the hook. */
public class ParticleWaterWake extends Particle {
    protected ParticleWaterWake(World worldIn, double xCoordIn, double yCoordIn, double zCoordIn, double xSpeedIn, double ySpeedIn, double zSpeedIn) {
        super(worldIn, xCoordIn, yCoordIn, zCoordIn, 0.0D, 0.0D, 0.0D);
        particleRed = 1.0F;
        particleGreen = 1.0F;
        particleBlue = 1.0F;
        setParticleTextureIndex(19);
        setSize(0.01F, 0.01F);
        particleMaxAge = (int) (8.0D / (Math.random() * 0.8D + 0.2D));
        particleGravity = 0.0F;
        motionX = xSpeedIn;
        motionY = ySpeedIn;
        motionZ = zSpeedIn;
    }

    @Override
    public void onUpdate() {
        prevPosX = posX;
        prevPosY = posY;
        prevPosZ = posZ;
        motionY -= particleGravity;
        move(motionX, motionY, motionZ);
        motionX *= 0.9800000190734863D;
        motionY *= 0.9800000190734863D;
        motionZ *= 0.9800000190734863D;
        int age = 60 - particleMaxAge;
        setSize(age * 0.001F, age * 0.001F);
        setParticleTextureIndex(19 + age % 4);
        if (particleMaxAge-- <= 0) setExpired();
    }

    public static class Factory implements IParticleFactory {
        @Override
        public Particle createParticle(int particleID, World worldIn, double xCoordIn, double yCoordIn, double zCoordIn, double xSpeedIn, double ySpeedIn,
                double zSpeedIn, int... p_178902_15_) {
            return new ParticleWaterWake(worldIn, xCoordIn, yCoordIn, zCoordIn, xSpeedIn, ySpeedIn, zSpeedIn);
        }
    }
}
