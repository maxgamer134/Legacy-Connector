package legacyconnector.v1_12_2.net.minecraft.entity.boss.dragon.phase;

import legacyconnector.v1_12_2.net.minecraft.entity.MultiPartEntityPart;
import legacyconnector.v1_12_2.net.minecraft.entity.boss.EntityDragon;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;

/** The ender dragon's phase manager: a view of the modern dragon's (a dragon without one stays in its holding pattern). */
public class PhaseManager {
    private final EntityDragon dragon;

    public PhaseManager(EntityDragon dragon) {
        this.dragon = dragon;
    }

    private net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhaseManager mcc$modern() {
        return dragon != null && dragon.mcc$entity instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon d ? d.getPhaseManager() : null;
    }

    public void setPhase(PhaseList<?> phase) {
        var m = mcc$modern();
        if (m != null && phase != null) m.setPhase(phase.mcc$modern());
        else if (dragon != null && phase != null) dragon.mcc$ownPhase(phase);
    }

    public IPhase getCurrentPhase() {
        var m = mcc$modern();
        return m == null ? null : view(m.getCurrentPhase());
    }

    @SuppressWarnings("unchecked")
    public <T extends IPhase> T getPhase(PhaseList<T> phase) {
        var m = mcc$modern();
        return m == null || phase == null ? null : (T) view(m.getPhase(phase.mcc$modern()));
    }

    /** The modern instance seen as the 1.12.2 class of its phase. */
    private IPhase view(net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance p) {
        if (p == null) return null;
        var legacy = PhaseList.mcc$of(p.getPhase());
        if (legacy == PhaseList.HOVER) return new PhaseHover(dragon, p);
        if (legacy == PhaseList.LANDING) return new PhaseLanding(dragon, p);
        if (legacy == PhaseList.LANDING_APPROACH) return new PhaseLandingApproach(dragon, p);
        if (legacy == PhaseList.TAKEOFF) return new PhaseTakeoff(dragon, p);
        if (legacy == PhaseList.DYING) return new PhaseDying(dragon, p);
        if (legacy == PhaseList.HOLDING_PATTERN) return new PhaseHoldingPattern(dragon, p);
        if (legacy == PhaseList.STRAFE_PLAYER) return new PhaseStrafePlayer(dragon, p);
        if (legacy == PhaseList.SITTING_ATTACKING) return new PhaseSittingAttacking(dragon, p);
        if (legacy == PhaseList.SITTING_FLAMING) return new PhaseSittingFlaming(dragon, p);
        if (legacy == PhaseList.SITTING_SCANNING) return new PhaseSittingScanning(dragon, p);
        if (legacy == PhaseList.CHARGING_PLAYER) return new PhaseChargingPlayer(dragon, p);
        return new PhaseHoldingPattern(dragon, p); // a phase another mod added to the modern list
    }
}
