package legacyconnector.v1_12_2.net.minecraft.entity.projectile;

import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2 ghast fireball: explodes with its explosion power. */
public class EntityLargeFireball extends EntityFireball {
    public int explosionPower = 1;

    public EntityLargeFireball(World world) {
        super(world);
        mcc$kindSize(1.0F, 1.0F);
    }

    public EntityLargeFireball(World world, EntityLivingBase shooter, double accelX, double accelY, double accelZ) {
        super(world, shooter, accelX, accelY, accelZ);
        mcc$kindSize(1.0F, 1.0F);
    }

    public EntityLargeFireball(World world, double x, double y, double z, double accelX, double accelY, double accelZ) {
        super(world, x, y, z, accelX, accelY, accelZ);
        mcc$kindSize(1.0F, 1.0F);
    }

    protected EntityLargeFireball(net.minecraft.world.entity.Entity modern) {
        super(modern);
    }

    private boolean mcc$server() {
        return mcc$entity != null && !mcc$entity.level().isClientSide();
    }

    @Override
    protected void onImpact(RayTraceResult result) {
        if (!mcc$server()) return;
        if (result.entityHit != null) {
            result.entityHit.attackEntityFrom(DamageSource.causeFireballDamage(this, mcc$get$shootingEntity(this)), 6.0F);
            applyEnchantments(mcc$get$shootingEntity(this), result.entityHit);
        }
        var level = mcc$entity.level();
        boolean grief = org.kylebeep.legacyconnector.core.OldRules.of(level).get(net.minecraft.world.level.gamerules.GameRules.MOB_GRIEFING);
        level.explode(mcc$entity, mcc$x(), mcc$y(), mcc$z(), explosionPower, grief, grief ? net.minecraft.world.level.Level.ExplosionInteraction.MOB
                : net.minecraft.world.level.Level.ExplosionInteraction.NONE);
        setDead();
    }

    private net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball mcc$ball() {
        return !mcc$hosted() && mcc$entity instanceof net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball b ? b : null;
    }

    @Override
    protected void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$ball() != null && mcc$ownTag(tag)) return;
        if (mcc$ball() != null) {
            mcc$writeKept(tag, "ExplosionPower");
            tag.setInteger("ExplosionPower", tag.getInteger("ExplosionPower")); // the game saves a byte now, an int then
        } else tag.setInteger("ExplosionPower", explosionPower);
    }

    @Override
    protected void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$ball() != null && mcc$ownTag(tag)) return;
        if (!tag.hasKey("ExplosionPower", 99)) return;
        explosionPower = tag.getInteger("ExplosionPower");
        if (mcc$ball() != null) mcc$readKept(tag, "ExplosionPower");
    }
}
