package testmod1710;

import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityFireball;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityLargeFireball;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityThrowable;
import legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** A mod's fireballs and thrown thing, none with a renderer. */
public final class Thrown1710 {
    public static class Ball extends EntityFireball {
        public Ball(World world) {
            super(world);
        }

        @Override
        public void onImpact(MovingObjectPosition position) {}
    }

    public static class Large extends EntityLargeFireball {
        public Large(World world) {
            super(world);
        }
    }

    public static class Letter extends EntityThrowable {
        public Letter(World world) {
            super(world);
        }

        @Override
        public void onImpact(MovingObjectPosition hit) {}
    }
}
