package testmod1710;

import legacyconnector.v1_7_10.net.minecraft.entity.EntityCreature;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** Mobs told by the server where to go. */
public final class OwnTarget1710 {
    private OwnTarget1710() {}

    /** Notes the target in the game's fields itself, without the super call: the game's onLivingUpdate walked there. */
    public static class Noting extends EntityCreature {
        public Noting(World world) {
            super(world);
        }

        @Override
        public void setPositionAndRotation2(double x, double y, double z, float yaw, float pitch, int increments) {
            newPosX = x;
            newPosY = y;
            newPosZ = z;
            newRotationYaw = yaw;
            newPosRotationIncrements = increments;
        }
    }

    public static class Plain extends EntityCreature {
        public Plain(World world) {
            super(world);
        }
    }
}
