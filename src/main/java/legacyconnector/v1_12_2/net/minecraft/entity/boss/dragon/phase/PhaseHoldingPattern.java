package legacyconnector.v1_12_2.net.minecraft.entity.boss.dragon.phase;

import legacyconnector.v1_12_2.net.minecraft.entity.boss.EntityDragon;

/** The dragon circles the island. */
public class PhaseHoldingPattern extends PhaseBase {
    public PhaseHoldingPattern(EntityDragon dragonIn) {
        this(dragonIn, mcc$instance(dragonIn, PhaseList.HOLDING_PATTERN));
    }

    PhaseHoldingPattern(EntityDragon dragon, net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance modern) {
        super(dragon, modern);
    }
}
