package legacyconnector.v1_12_2.net.minecraft.entity.boss.dragon.phase;

import legacyconnector.v1_12_2.net.minecraft.entity.boss.EntityDragon;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;

/** The dragon's charge at a player: a phase that also takes the point it rushes to (the modern charge phase's target). */
public class PhaseChargingPlayer extends PhaseBase {
    public PhaseChargingPlayer(EntityDragon dragonIn) {
        this(dragonIn, mcc$instance(dragonIn, PhaseList.CHARGING_PLAYER));
    }

    PhaseChargingPlayer(EntityDragon dragon, net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance modern) {
        super(dragon, modern);
    }

    /** Sets the point the dragon charges to. */
    public void setTarget(Vec3d target) {
        if (target != null && mcc$instance(dragon, PhaseList.CHARGING_PLAYER) instanceof net.minecraft.world.entity.boss.enderdragon.phases.DragonChargePlayerPhase charge) {
            charge.setTarget(new net.minecraft.world.phys.Vec3(target.x, target.y, target.z));
        }
    }
}
