package legacyconnector.v1_12_2.net.minecraft.entity.boss.dragon.phase;

import legacyconnector.v1_12_2.net.minecraft.entity.boss.EntityDragon;

/** The sitting dragon breathes. */
public class PhaseSittingFlaming extends PhaseSittingBase {
    public PhaseSittingFlaming(EntityDragon dragonIn) {
        this(dragonIn, mcc$instance(dragonIn, PhaseList.SITTING_FLAMING));
    }

    PhaseSittingFlaming(EntityDragon dragon, net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance modern) {
        super(dragon, modern);
    }
}
