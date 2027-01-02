package legacyconnector.v1_12_2.net.minecraft.entity.boss.dragon.phase;

import legacyconnector.v1_12_2.net.minecraft.entity.boss.EntityDragon;

/** The dragon hovers, as a summoned one does. */
public class PhaseHover extends PhaseBase {
    public PhaseHover(EntityDragon dragonIn) {
        this(dragonIn, mcc$instance(dragonIn, PhaseList.HOVER));
    }

    PhaseHover(EntityDragon dragon, net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance modern) {
        super(dragon, modern);
    }
}
