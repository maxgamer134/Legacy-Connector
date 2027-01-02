package legacyconnector.v1_12_2.net.minecraft.entity.boss.dragon.phase;

import legacyconnector.v1_12_2.net.minecraft.entity.boss.EntityDragon;

/** The dragon dies. */
public class PhaseDying extends PhaseBase {
    public PhaseDying(EntityDragon dragonIn) {
        this(dragonIn, mcc$instance(dragonIn, PhaseList.DYING));
    }

    PhaseDying(EntityDragon dragon, net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance modern) {
        super(dragon, modern);
    }
}
