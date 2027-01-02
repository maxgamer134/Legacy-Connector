package legacyconnector.v1_12_2.net.minecraft.entity.boss.dragon.phase;

import legacyconnector.v1_12_2.net.minecraft.entity.boss.EntityDragon;

/** The dragon comes down on the fountain. */
public class PhaseLanding extends PhaseBase {
    public PhaseLanding(EntityDragon dragonIn) {
        this(dragonIn, mcc$instance(dragonIn, PhaseList.LANDING));
    }

    PhaseLanding(EntityDragon dragon, net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance modern) {
        super(dragon, modern);
    }
}
