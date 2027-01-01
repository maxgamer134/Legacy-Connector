package testmod1122;

import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import org.kylebeep.legacyconnector.core.swap.HudAsks;

/** Player classes a 1.12.2 coremod makes the game use: each override notes its call and asks the game through {@code super}. Made without their constructors. */
public final class SwappedPlayers1122 {
    public static List<String> log;

    private SwappedPlayers1122() {}

    public static class Mod1122 extends legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP {
        private Mod1122() {
            super((ServerPlayer) null);
        }

        @Override
        public void onUpdate() {
            log.add("mod tick");
            super.onUpdate();
        }

        @Override
        public void travel(float strafe, float vertical, float forward) {
            log.add("mod travel");
            super.travel(strafe, vertical, forward);
        }

        @Override
        public void jump() {
            log.add("mod jump");
            super.jump();
        }

        @Override
        public void updateEntityActionState() {
            log.add("mod action");
            super.updateEntityActionState();
        }

        @Override
        public void addExhaustion(float amount) {
            log.add("mod exhaustion");
            super.addExhaustion(amount);
        }

        @Override
        public void addMovementStat(double x, double y, double z) {
            log.add("mod moved");
            super.addMovementStat(x, y, z);
        }

        @Override
        public boolean isOnLadder() {
            return !super.isOnLadder();
        }

        @Override
        public boolean isSprinting() {
            return !super.isSprinting();
        }

        @Override
        public void updatePotionEffects() {
            log.add("mod effects");
            super.updatePotionEffects();
        }

        @Override
        public int getSleepTimer() {
            log.add("mod sleep, drawing " + (HudAsks.graphics() != null));
            return super.getSleepTimer() + 1;
        }

        @Override
        public boolean canTriggerWalking() {
            return !super.canTriggerWalking();
        }
    }

    public static class Push1122 extends legacyconnector.v1_12_2.net.minecraft.client.entity.EntityPlayerSP {
        private Push1122() {
            super(null);
        }

        @Override
        public boolean pushOutOfBlocks(double x, double y, double z) {
            log.add("mod push " + x + " " + y + " " + z);
            return super.pushOutOfBlocks(x, y, z);
        }
    }
}
