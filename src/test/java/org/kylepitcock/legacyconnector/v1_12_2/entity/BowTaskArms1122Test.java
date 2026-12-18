package org.kylepitcock.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.IRangedAttackMob;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIAttackRangedBow;
import legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityMob;
import org.junit.jupiter.api.Test;

/** 1.12's bow task told its archer when it raised and lowered the bow (mods' models read the flag). */
class BowTaskArms1122Test {
    static final class Archer extends EntityMob implements IRangedAttackMob {
        final List<Boolean> arms = new ArrayList<>();

        Archer() {
            super((legacyconnector.v1_12_2.net.minecraft.world.World) null);
        }

        @Override
        public void attackEntityWithRangedAttack(EntityLivingBase target, float distanceFactor) {
        }

        @Override
        public void setSwingingArms(boolean swingingArms) {
            arms.add(swingingArms);
        }
    }

    @Test
    void theArcherRaisesItsArmWhileTheTaskRuns() {
        Archer archer = new Archer();
        EntityAIAttackRangedBow task = new EntityAIAttackRangedBow(archer, 1.0D, 20, 15.0F);
        task.startExecuting();
        task.resetTask();
        assertEquals(List.of(true, false), archer.arms);
    }

    /** 1.12: the server's position becomes the interpolation target mods read in their own movement code. */
    @Test
    void theServerPositionBecomesTheInterpolationTarget() {
        Archer archer = new Archer();
        archer.setPositionAndRotationDirect(1.5D, 64.0D, -3.25D, 90.0F, 10.0F, 3, false);
        assertEquals(1.5D, archer.interpTargetX);
        assertEquals(64.0D, archer.interpTargetY);
        assertEquals(-3.25D, archer.interpTargetZ);
        assertEquals(90.0D, archer.interpTargetYaw);
        assertEquals(10.0D, archer.interpTargetPitch);
        assertEquals(3, archer.newPosRotationIncrements);
    }
}
