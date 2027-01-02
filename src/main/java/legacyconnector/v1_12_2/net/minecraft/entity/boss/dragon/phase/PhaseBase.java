package legacyconnector.v1_12_2.net.minecraft.entity.boss.dragon.phase;

import legacyconnector.v1_12_2.net.minecraft.entity.MultiPartEntityPart;
import legacyconnector.v1_12_2.net.minecraft.entity.boss.EntityDragon;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;

/**
 * One of the dragon's phases: a view of the modern phase instance, of the class 1.12.2 had for it (mods ask which phase the dragon is in by class).
 * A mod's own phase has no modern instance and gets 1.12.2's defaults.
 */
public abstract class PhaseBase implements IPhase {
    protected final EntityDragon dragon;
    private final net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance modern;

    public PhaseBase(EntityDragon dragonIn) {
        this(dragonIn, (net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance) null);
    }

    PhaseBase(EntityDragon dragonIn, net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance modern) {
        this.dragon = dragonIn;
        this.modern = modern;
    }

    /** The dragon's own instance of the modern phase, or null for a dragon without phases. */
    static net.minecraft.world.entity.boss.enderdragon.phases.DragonPhaseInstance mcc$instance(EntityDragon dragon, PhaseList<?> phase) {
        return dragon != null && dragon.mcc$entity instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon d ? d.getPhaseManager().getPhase(phase.mcc$modern()) : null;
    }

    @Override
    public boolean getIsStationary() {
        return modern != null && modern.isSitting();
    }

    @Override
    public void doClientRenderEffects() {
        if (modern != null) modern.doClientTick();
    }

    @Override
    public void doLocalUpdate() {
        if (modern != null) modern.doServerTick();
    }

    @Override
    public void onCrystalDestroyed(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityEnderCrystal crystal,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, DamageSource source, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        if (modern == null || !(crystal != null && crystal.mcc$entity instanceof net.minecraft.world.entity.boss.enderdragon.EndCrystal c) || pos == null) return;
        var level = c.level();
        modern.onCrystalDestroyed(c, pos.mcc$modern(), source == null ? level.damageSources().generic() : source.mcc$modern(level),
                player == null ? null : player.mcc$player());
    }

    @Override
    public void initPhase() {
        if (modern != null) modern.begin();
    }

    @Override
    public void removeAreaEffect() {
        if (modern != null) modern.end();
    }

    @Override
    public float getMaxRiseOrFall() {
        return modern != null ? modern.getFlySpeed() : 0.6F;
    }

    @Override
    public float getYawFactor() {
        if (modern != null) return modern.getTurnSpeed();
        double x = dragon == null ? 0 : legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$motionX(dragon), z = dragon == null ? 0 : legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$motionZ(dragon);
        float speed = (float) Math.sqrt(x * x + z * z) + 1.0F;
        return 0.7F / Math.min(speed, 40.0F) / speed;
    }

    @Override
    public PhaseList<? extends IPhase> getType() {
        return modern != null ? PhaseList.mcc$of(modern.getPhase()) : null;
    }

    @Override
    public Vec3d getTargetLocation() {
        var v = modern != null ? modern.getFlyTargetLocation() : null;
        return v == null ? null : new Vec3d(v.x, v.y, v.z);
    }

    @Override
    public float getAdjustedDamage(MultiPartEntityPart part, DamageSource source, float damage) {
        var level = dragon == null || dragon.mcc$entity == null ? null : dragon.mcc$entity.level();
        return modern == null || source == null || level == null ? damage : modern.onHurt(source.mcc$modern(level), damage);
    }
}
