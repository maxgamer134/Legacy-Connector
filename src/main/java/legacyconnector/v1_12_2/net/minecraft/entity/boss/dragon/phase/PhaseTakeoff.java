package legacyconnector.v1_12_2.net.minecraft.entity.boss.dragon.phase;

import legacyconnector.v1_12_2.net.minecraft.entity.boss.EntityDragon;

/** The dragon rises from the fountain. */
public class PhaseTakeoff extends PhaseBase {
    public PhaseTakeoff(EntityDragon dragonIn) {
        this(dragonIn, mcc$instance(dragonIn, PhaseList.TAKEOFF));
    }

    PhaseTakeoff(EntityDragon dragon, net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance modern) {
        super(dragon, modern);
    }
}
