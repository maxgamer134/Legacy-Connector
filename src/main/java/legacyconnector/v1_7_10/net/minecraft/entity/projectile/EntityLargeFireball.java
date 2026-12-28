package legacyconnector.v1_7_10.net.minecraft.entity.projectile;

import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** The ghast fireball: explodes where it lands with {@link #field_92057_e} strength. */
public class EntityLargeFireball extends EntityFireball {
    private static final org.kylebeep.legacyconnector.v1_12_2.entity.ModernField1122 POWER =
            new org.kylebeep.legacyconnector.v1_12_2.entity.ModernField1122(net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball.class, "explosionPower");

    private net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball mcc$games() {
        return mcc$standsForGames() && mcc$entity instanceof net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball b ? b : null;
    }

    /** Phantom: the strength of the explosion. */
    @Deprecated
    public int field_92057_e;
    private int mcc$local_field_92057_e = 1;

    public static int mcc$get$field_92057_e(EntityLargeFireball e) {
        var m = e.mcc$games();
        return m != null ? POWER.getInt(m) : e.mcc$local_field_92057_e;
    }

    public static void mcc$set$field_92057_e(EntityLargeFireball e, int v) {
        var m = e.mcc$games();
        if (m != null) POWER.set(m, v);
        else e.mcc$local_field_92057_e = v;
    }


    public EntityLargeFireball(World world) {
        super(world);
    }

    public EntityLargeFireball(World world, EntityLivingBase shooter, double ax, double ay, double az) {
        super(world, shooter, ax, ay, az);
    }

    public EntityLargeFireball(World world, double x, double y, double z, double ax, double ay, double az) {
        super(world, x, y, z, ax, ay, az);
    }

    @Override
    protected void onImpact(MovingObjectPosition position) {
        if (!mcc$world().isRemote) {
            if (position != null && position.entityHit != null) {
                position.entityHit.attackEntityFrom(legacyconnector.v1_7_10.net.minecraft.util.DamageSource.causeFireballDamage(this, mcc$get$shootingEntity(this)), 6.0F);
            }
            mcc$world().newExplosion(null, mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), mcc$get$field_92057_e(this), true,
                    mcc$world().getGameRules().getGameRuleBooleanValue("mobGriefing"));
            setDead();
        }
    }

    @Override
    public void writeEntityToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$keepsOwn(tag)) return;
        tag.setInteger("ExplosionPower", mcc$get$field_92057_e(this));
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$keepsOwn(tag)) return;
        if (tag.hasKey("ExplosionPower", 99)) mcc$set$field_92057_e(this, tag.getInteger("ExplosionPower"));
    }
}
