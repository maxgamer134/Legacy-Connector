package testmod1710;

import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** Mods' monsters of 1.7.10 that answer the game's questions themselves. */
public final class Answering1710 {
    private Answering1710() {}

    public static class Own extends legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityZombie {
        public Own(World world) {
            super(world);
        }

        @Override
        public int getExperiencePoints(EntityPlayer player) {
            return player == null ? 0 : 7;
        }
    }
}
