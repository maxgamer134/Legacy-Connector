package legacyconnector.v1_12_2.net.minecraft.entity.projectile;

import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2 wither skull: withers and blows up what it hits. */
public class EntityWitherSkull extends EntityFireball {
    public EntityWitherSkull(World world) {
        super(world);
        mcc$kindSize(0.3125F, 0.3125F);
    }

    public EntityWitherSkull(World world, EntityLivingBase shooter, double accelX, double accelY, double accelZ) {
        super(world, shooter, accelX, accelY, accelZ);
        mcc$kindSize(0.3125F, 0.3125F);
    }

    public EntityWitherSkull(World world, double x, double y, double z, double accelX, double accelY, double accelZ) {
        super(world, x, y, z, accelX, accelY, accelZ);
        mcc$kindSize(0.3125F, 0.3125F);
    }

    protected EntityWitherSkull(net.minecraft.world.entity.Entity modern) {
        super(modern);
    }

    /** A mod's skull tells its client it is a blue one here. */
    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Boolean> INVULNERABLE =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityWitherSkull.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BOOLEAN, net.minecraft.world.entity.projectile.WitherSkull.class, "DATA_DANGEROUS");

    @Override
    protected void entityInit() {
        dataManager.register(INVULNERABLE, false);
    }

    /** A blue (dangerous) skull: breaks blast-resistant blocks and flies slower (the modern dangerous flag). */
    public boolean isInvulnerable() {
        return mcc$entity instanceof net.minecraft.world.entity.projectile.WitherSkull s ? s.isDangerous() : Boolean.TRUE.equals(dataManager.get(INVULNERABLE));
    }

    public void setInvulnerable(boolean invulnerable) {
        if (mcc$entity instanceof net.minecraft.world.entity.projectile.WitherSkull s) s.setDangerous(invulnerable);
        else dataManager.set(INVULNERABLE, invulnerable);
    }

    /** The blue skull is the slower one. */
    @Override
    protected float getMotionFactor() {
        return isInvulnerable() ? 0.73F : super.getMotionFactor();
    }

    @Override
    protected boolean isFireballFiery() {
        return false;
    }

    @Override
    public boolean isBurning() {
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    /** Nobody hits a skull back. */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        return false;
    }

    private boolean mcc$server() {
        return mcc$entity != null && !mcc$entity.level().isClientSide();
    }

    @Override
    protected void onImpact(RayTraceResult result) {
        if (!mcc$server()) return;
        EntityLivingBase shooter = mcc$get$shootingEntity(this);
        if (result.entityHit != null) {
            if (shooter != null) {
                if (result.entityHit.attackEntityFrom(DamageSource.causeMobDamage(shooter), 8.0F)) {
                    if (result.entityHit.isEntityAlive()) applyEnchantments(shooter, result.entityHit);
                    else shooter.heal(5.0F);
                }
            } else {
                result.entityHit.attackEntityFrom(DamageSource.MAGIC, 5.0F);
            }
            if (result.entityHit.mcc$entity instanceof net.minecraft.world.entity.LivingEntity l) {
                int seconds = switch (l.level().getDifficulty()) {
                    case NORMAL -> 10;
                    case HARD -> 40;
                    default -> 0;
                };
                if (seconds > 0) l.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.WITHER, 20 * seconds, 1), mcc$entity);
            }
        }
        mcc$entity.level().explode(mcc$entity, mcc$x(), mcc$y(), mcc$z(), 1.0F, false, net.minecraft.world.level.Level.ExplosionInteraction.MOB);
        setDead();
    }

    /** 1.12: a blue (dangerous) skull caps the resistance of blocks the wither may break at 0.8. */
    @Override
    public float getExplosionResistance(legacyconnector.v1_12_2.net.minecraft.world.Explosion explosion, legacyconnector.v1_12_2.net.minecraft.world.World world,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
        float f = super.getExplosionResistance(explosion, world, pos, state);
        if (state != null && isInvulnerable() && legacyconnector.v1_12_2.net.minecraft.entity.boss.EntityWither.canDestroyBlock(state.getBlock())) f = Math.min(0.8F, f);
        return f;
    }
}
