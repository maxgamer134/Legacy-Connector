package testmod1710;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityArrow;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityThrowable;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** A mod's entities that leave water to the game. */
public final class Drifters1710 {
    private Drifters1710() {}

    public static class Dart extends EntityArrow {
        public Dart(World world) {
            super(world);
        }
    }

    public static class Pebble extends EntityThrowable {
        public Pebble(World world) {
            super(world);
        }

        @Override
        public void onImpact(MovingObjectPosition hit) {}
    }

    public static class Loot extends EntityItem {
        public Loot(World world) {
            super(world);
        }
    }

    public static class Beast extends legacyconnector.v1_7_10.net.minecraft.entity.EntityCreature {
        public Beast(World world) {
            super(world);
        }
    }

    /** Counts its splashes. */
    public static class Crate extends Entity {
        public int splashes;

        public Crate(World world) {
            super(world);
        }

        @Override
        public String getSplashSound() {
            splashes++;
            return "game.neutral.swim.splash";
        }

        @Override
        public void entityInit() {}

        @Override
        public void readEntityFromNBT(NBTTagCompound tag) {}

        @Override
        public void writeEntityToNBT(NBTTagCompound tag) {}
    }
}
