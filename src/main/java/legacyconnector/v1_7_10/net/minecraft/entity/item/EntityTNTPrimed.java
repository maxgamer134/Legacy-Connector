package legacyconnector.v1_7_10.net.minecraft.entity.item;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** Lit TNT. The plain one a mod makes is the game's of today; a mod's subclass counts its fuse down from 80 ticks and explodes by 1.7.10's rules. */
public class EntityTNTPrimed extends Entity {
    private net.minecraft.world.entity.item.PrimedTnt mcc$games() {
        return mcc$standsForGames() && mcc$entity instanceof net.minecraft.world.entity.item.PrimedTnt t ? t : null;
    }

    // 80 from the start: 1.7.10 made the client's copy with the constructor that sets it, the layer with the one that takes only the world
    /** Phantom: the ticks left. */
    @Deprecated
    public int fuse;
    private int mcc$local_fuse = 80;

    public static int mcc$get$fuse(EntityTNTPrimed e) {
        var m = e.mcc$games();
        return m != null ? m.getFuse() : e.mcc$local_fuse;
    }

    public static void mcc$set$fuse(EntityTNTPrimed e, int v) {
        var m = e.mcc$games();
        if (m != null) m.setFuse(v);
        else e.mcc$local_fuse = v;
    }

    private EntityLivingBase tntPlacedBy;

    public EntityTNTPrimed(World world) {
        super(world);
        mcc$set$preventEntitySpawning(this, true);
        mcc$kindSize(0.98F, 0.98F);
        yOffset = mcc$get$height(this) / 2.0F;
        if (mcc$standsForGames()) mcc$posYShift = 0.98F / 2.0F; // posY was the middle of the box, today it is the bottom
    }

    public EntityTNTPrimed(World world, double x, double y, double z, EntityLivingBase placedBy) {
        this(world);
        setPosition(x, y, z);
        float angle = (float) (Math.random() * 3.1415927410125732D * 2.0D);
        mcc$set$motionX(this, -((float) Math.sin(angle)) * 0.02F);
        mcc$set$motionY(this, 0.20000000298023224D);
        mcc$set$motionZ(this, -((float) Math.cos(angle)) * 0.02F);
        mcc$set$prevPosX(this, x);
        mcc$set$prevPosY(this, y);
        mcc$set$prevPosZ(this, z);
        mcc$local_fuse = 80;
        this.tntPlacedBy = placedBy;
        var m = mcc$games();
        if (m != null && placedBy != null && placedBy.mcc$entity instanceof net.minecraft.world.entity.LivingEntity igniter) m.owner = igniter; // gets the credit
    }

    public EntityLivingBase getTntPlacedBy() {
        var m = mcc$games();
        if (m != null) return org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(m.getOwner()) instanceof EntityLivingBase living ? living : null;
        return tntPlacedBy;
    }

    @Override
    protected void entityInit() {
    }

    @Override
    protected boolean canTriggerWalking() {
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return !mcc$get$isDead(this);
    }

    @Override
    public float getShadowSize() {
        return 0.0F;
    }

    /** Falls, bounces off the ground and burns down; like 1.7.10's it does without the ticks every entity has (no fire, no portals). */
    @Override
    public void onUpdate() {
        if (mcc$standsForGames()) { // the game burns its own down
            super.onUpdate();
            return;
        }
        mcc$set$prevPosX(this, mcc$get$posX(this));
        mcc$set$prevPosY(this, mcc$get$posY(this));
        mcc$set$prevPosZ(this, mcc$get$posZ(this));
        mcc$set$motionY(this, mcc$get$motionY(this) - org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.ownGravity(this, 0.03999999910593033D));
        moveEntity(mcc$get$motionX(this), mcc$get$motionY(this), mcc$get$motionZ(this));
        mcc$slow(0.9800000190734863D, 0.9800000190734863D);
        if (mcc$get$onGround(this)) mcc$slow(0.699999988079071D, -0.5D);
        if (mcc$local_fuse-- <= 0) {
            setDead();
            if (!mcc$world().isRemote) explode();
        } else {
            mcc$world().spawnParticle("smoke", mcc$get$posX(this), mcc$get$posY(this) + 0.5D, mcc$get$posZ(this), 0.0D, 0.0D, 0.0D);
        }
    }

    private void mcc$slow(double sideways, double upwards) {
        mcc$set$motionX(this, mcc$get$motionX(this) * sideways);
        mcc$set$motionY(this, mcc$get$motionY(this) * upwards);
        mcc$set$motionZ(this, mcc$get$motionZ(this) * sideways);
    }

    private void explode() {
        mcc$world().createExplosion(this, mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), 4.0F, true);
    }

    @Override
    protected void readEntityFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        boolean own = mcc$keepsOwn(tag);
        if (own && tag.hasKey("fuse")) return; // today's save
        if (own) mcc$readOldPlace();
        mcc$set$fuse(this, tag.getByte("Fuse"));
    }

    @Override
    protected void writeEntityToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        if (!mcc$keepsOwn(tag)) tag.setByte("Fuse", (byte) mcc$get$fuse(this));
    }

    // Members125 batch 2

    /** 1.2.5's constructor (the igniter did not exist before 1.4). */
    public EntityTNTPrimed(World world, double x, double y, double z) {
        this(world, x, y, z, null);
    }
}
