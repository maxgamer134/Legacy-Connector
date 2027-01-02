package legacyconnector.v1_12_2.net.minecraft.entity.boss.dragon.phase;

import legacyconnector.v1_12_2.net.minecraft.entity.boss.EntityDragon;

/** The dragon shoots fireballs at a player. */
public class PhaseStrafePlayer extends PhaseBase {
    public PhaseStrafePlayer(EntityDragon dragonIn) {
        this(dragonIn, mcc$instance(dragonIn, PhaseList.STRAFE_PLAYER));
    }

    PhaseStrafePlayer(EntityDragon dragon, net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance modern) {
        super(dragon, modern);
    }
}
