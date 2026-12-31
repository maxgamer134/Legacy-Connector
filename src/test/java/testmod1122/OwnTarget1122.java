package testmod1122;

import legacyconnector.v1_12_2.net.minecraft.entity.EntityCreature;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** Mobs told by the server where to go. */
public final class OwnTarget1122 {
    private OwnTarget1122() {}

    /** Notes the target in the game's fields itself, without the super call: the game's onLivingUpdate walked there. */
    public static class Noting extends EntityCreature {
        public Noting(World world) {
            super(world);
        }

        @Override
        public void setPositionAndRotationDirect(double x, double y, double z, float yaw, float pitch, int increments, boolean teleport) {
            mcc$set$interpTargetX(this, x);
            mcc$set$interpTargetY(this, y);
            mcc$set$interpTargetZ(this, z);
            mcc$set$interpTargetYaw(this, yaw);
            mcc$set$newPosRotationIncrements(this, increments);
        }
    }

    public static class Plain extends EntityCreature {
        public Plain(World world) {
            super(world);
        }
    }
}
