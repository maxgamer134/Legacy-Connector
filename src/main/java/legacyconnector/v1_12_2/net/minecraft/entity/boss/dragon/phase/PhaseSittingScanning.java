package legacyconnector.v1_12_2.net.minecraft.entity.boss.dragon.phase;

import legacyconnector.v1_12_2.net.minecraft.entity.boss.EntityDragon;

/** The sitting dragon looks for a player. */
public class PhaseSittingScanning extends PhaseSittingBase {
    public PhaseSittingScanning(EntityDragon dragonIn) {
        this(dragonIn, mcc$instance(dragonIn, PhaseList.SITTING_SCANNING));
    }

    PhaseSittingScanning(EntityDragon dragon, net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance modern) {
        super(dragon, modern);
    }
}
