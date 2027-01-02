package legacyconnector.v1_12_2.net.minecraft.entity.boss.dragon.phase;

import legacyconnector.v1_12_2.net.minecraft.entity.boss.EntityDragon;

/** A phase in which the dragon sits on the fountain. */
public abstract class PhaseSittingBase extends PhaseBase {
    public PhaseSittingBase(EntityDragon dragonIn) {
        super(dragonIn);
    }

    PhaseSittingBase(EntityDragon dragon, net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance modern) {
        super(dragon, modern);
    }
}
