package legacyconnector.v1_12_2.net.minecraft.entity.boss.dragon.phase;

import legacyconnector.v1_12_2.net.minecraft.entity.boss.EntityDragon;

/** The sitting dragon roars before it breathes. */
public class PhaseSittingAttacking extends PhaseSittingBase {
    public PhaseSittingAttacking(EntityDragon dragonIn) {
        this(dragonIn, mcc$instance(dragonIn, PhaseList.SITTING_ATTACKING));
    }

    PhaseSittingAttacking(EntityDragon dragon, net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance modern) {
        super(dragon, modern);
    }
}
