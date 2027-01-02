package legacyconnector.v1_12_2.net.minecraft.entity.boss.dragon.phase;

import legacyconnector.v1_12_2.net.minecraft.entity.boss.EntityDragon;

/** The dragon flies in to land. */
public class PhaseLandingApproach extends PhaseBase {
    public PhaseLandingApproach(EntityDragon dragonIn) {
        this(dragonIn, mcc$instance(dragonIn, PhaseList.LANDING_APPROACH));
    }

    PhaseLandingApproach(EntityDragon dragon, net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance modern) {
        super(dragon, modern);
    }
}
