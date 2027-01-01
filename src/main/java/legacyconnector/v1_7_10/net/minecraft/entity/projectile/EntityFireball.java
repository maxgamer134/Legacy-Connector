package legacyconnector.v1_7_10.net.minecraft.entity.projectile;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition;
import legacyconnector.v1_7_10.net.minecraft.util.Vec3;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.core.entity.OldFireball;

/**
 * 1.7.10 EntityFireball (ghast and blaze fireballs, wither skulls and many mods' bolts): flies straight, adding its acceleration to its motion every
 * tick, ray traces blocks and entities along its path and calls {@link #onImpact} on the first hit. It runs on both sides as in 1.7.10, so the client
 * flies it between the server's position updates. The acceleration and the exact motion go with the spawn data (1.7.10 sent the acceleration;
 * the velocity packets clamp to 3.9 blocks a tick, which mods' fast fireballs exceed).
 */
public abstract class EntityFireball extends Entity {
    private int field_145795_e = -1;
    private int field_145793_f = -1;
    private int field_145794_g = -1;
    private Block field_145796_h;
    private boolean inGround;
    /** Phantom: who shot it (the owner of the game's own fireball). */
    @Deprecated
    public EntityLivingBase shootingEntity;
    private EntityLivingBase mcc$shooter;
    private int ticksAlive;
    private int ticksInAir;
    /** Phantoms: what is added to the motion each tick; the game's own fireball speeds up along its motion ({@link OldFireball}). */
    @Deprecated
    public double accelerationX;
    @Deprecated
    public double accelerationY;
    @Deprecated
    public double accelerationZ;
    private final OldFireball mcc$push = new OldFireball();

    private net.minecraft.world.entity.projectile.AbstractHurtingProjectile mcc$games() {
        return mcc$standsForGames() && mcc$entity instanceof net.minecraft.world.entity.projectile.AbstractHurtingProjectile p ? p : null;
    }

    public static EntityLivingBase mcc$get$shootingEntity(EntityFireball f) {
        var m = f.mcc$games();
        if (m != null) return org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(m.getOwner()) instanceof EntityLivingBase living ? living : null;
        return f.mcc$shooter;
    }

    public static void mcc$set$shootingEntity(EntityFireball f, EntityLivingBase shooter) {
        f.mcc$shooter = shooter;
        var m = f.mcc$games();
        if (m != null) org.kylebeep.legacyconnector.core.entity.ProjectileOwner.set(m, shooter == null ? null : shooter.mcc$entity);
    }

    public static double mcc$get$accelerationX(EntityFireball f) {
        return f.mcc$push.x(f.mcc$games());
    }

    public static double mcc$get$accelerationY(EntityFireball f) {
        return f.mcc$push.y(f.mcc$games());
    }

    public static double mcc$get$accelerationZ(EntityFireball f) {
        return f.mcc$push.z(f.mcc$games());
    }

    public static void mcc$set$accelerationX(EntityFireball f, double v) {
        f.mcc$push.x(f.mcc$games(), v);
    }

    public static void mcc$set$accelerationY(EntityFireball f, double v) {
        f.mcc$push.y(f.mcc$games(), v);
    }

    public static void mcc$set$accelerationZ(EntityFireball f, double v) {
        f.mcc$push.z(f.mcc$games(), v);
    }


    public EntityFireball(World world) {
        super(world);
        mcc$unpushed();
        mcc$kindSize(1.0F, 1.0F);
    }

    /** A new one is pushed by nothing until its acceleration is set; today's starts with a push of 0.1 along its motion. */
    private void mcc$unpushed() {
        var m = mcc$games();
        if (m != null && !mcc$existingNativeView()) m.accelerationPower = 0.0D;
    }

    public EntityFireball(World world, double x, double y, double z, double ax, double ay, double az) {
        super(world);
        mcc$unpushed();
        mcc$kindSize(1.0F, 1.0F);
        setLocationAndAngles(x, y, z, mcc$get$rotationYaw(this), mcc$get$rotationPitch(this));
        setPosition(x, y, z);
        double length = MathHelper.sqrt_double(ax * ax + ay * ay + az * az);
        if (length > 0) {
            mcc$set$accelerationX(this, ax / length * 0.1D);
            mcc$set$accelerationY(this, ay / length * 0.1D);
            mcc$set$accelerationZ(this, az / length * 0.1D);
        }
    }

    public EntityFireball(World world, EntityLivingBase shooter, double ax, double ay, double az) {
        super(world);
        mcc$unpushed();
        mcc$set$shootingEntity(this, shooter);
        mcc$kindSize(1.0F, 1.0F);
        setLocationAndAngles(mcc$get$posX(shooter), mcc$get$posY(shooter), mcc$get$posZ(shooter), mcc$get$rotationYaw(shooter), mcc$get$rotationPitch(shooter));
        setPosition(mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this));
        yOffset = 0.0F;
        mcc$set$motionX(this, 0.0D);
        mcc$set$motionY(this, 0.0D);
        mcc$set$motionZ(this, 0.0D);
        ax += rand.nextGaussian() * 0.4D;
        ay += rand.nextGaussian() * 0.4D;
        az += rand.nextGaussian() * 0.4D;
        double length = MathHelper.sqrt_double(ax * ax + ay * ay + az * az);
        if (length > 0) {
            mcc$set$accelerationX(this, ax / length * 0.1D);
            mcc$set$accelerationY(this, ay / length * 0.1D);
            mcc$set$accelerationZ(this, az / length * 0.1D);
        }
    }

    @Override
    protected void entityInit() {
    }

    public boolean isInRangeToRenderDist(double distance) {
        double d = mcc$get$boundingBox(this).getAverageEdgeLength() * 4.0D * 64.0D;
        return distance < d * d;
    }

    protected abstract void onImpact(MovingObjectPosition position);

    @Override
    public boolean mcc$impact(MovingObjectPosition hit) {
        onImpact(hit);
        return true;
    }

    protected float getMotionFactor() {
        return 0.95F;
    }

    protected boolean isFireballFiery() {
        return true;
    }

    @Override
    public void onUpdate() {
        if (mcc$standsForGames()) { // the game flies its own
            super.onUpdate();
            return;
        }
        World world = mcc$world();
        if (!world.isRemote && (mcc$get$shootingEntity(this) != null && mcc$get$isDead(mcc$get$shootingEntity(this))
                || !world.blockExists((int) mcc$get$posX(this), (int) mcc$get$posY(this), (int) mcc$get$posZ(this)))) {
            setDead();
            return;
        }
        super.onUpdate();
        if (isFireballFiery()) setFire(1);
        if (inGround) {
            if (world.getBlock(field_145795_e, field_145793_f, field_145794_g) == field_145796_h) {
                if (++ticksAlive == 600) setDead();
                return;
            }
            inGround = false;
            mcc$set$motionX(this, mcc$get$motionX(this) * (rand.nextFloat() * 0.2F));
            mcc$set$motionY(this, mcc$get$motionY(this) * (rand.nextFloat() * 0.2F));
            mcc$set$motionZ(this, mcc$get$motionZ(this) * (rand.nextFloat() * 0.2F));
            ticksAlive = 0;
            ticksInAir = 0;
        } else {
            ++ticksInAir;
        }
        double px = mcc$get$posX(this), py = mcc$get$posY(this), pz = mcc$get$posZ(this);
        double mx = mcc$get$motionX(this), my = mcc$get$motionY(this), mz = mcc$get$motionZ(this);
        Vec3 from = Vec3.createVectorHelper(px, py, pz);
        Vec3 to = Vec3.createVectorHelper(px + mx, py + my, pz + mz);
        MovingObjectPosition hit = world.rayTraceBlocks(from, to);
        from = Vec3.createVectorHelper(px, py, pz);
        to = hit != null ? Vec3.createVectorHelper(hit.hitVec.xCoord, hit.hitVec.yCoord, hit.hitVec.zCoord) : Vec3.createVectorHelper(px + mx, py + my, pz + mz);
        Entity struck = null;
        List<?> list = world.getEntitiesWithinAABBExcludingEntity(this, mcc$get$boundingBox(this).addCoord(mx, my, mz).expand(1.0D, 1.0D, 1.0D));
        double nearest = 0.0D;
        for (Object o : list) {
            Entity candidate = (Entity) o;
            if (!candidate.canBeCollidedWith() || (candidate.isEntityEqual(mcc$get$shootingEntity(this)) && ticksInAir < 25)) continue;
            AxisAlignedBB box = mcc$get$boundingBox(candidate).expand(0.3D, 0.3D, 0.3D);
            MovingObjectPosition intercept = box.calculateIntercept(from, to);
            if (intercept == null) continue;
            double d = from.distanceTo(intercept.hitVec);
            if (d < nearest || nearest == 0.0D) {
                struck = candidate;
                nearest = d;
            }
        }
        if (struck != null) hit = new MovingObjectPosition(struck);
        if (hit != null) onImpact(hit);
        if (mcc$get$isDead(this)) return;
        px += mx;
        py += my;
        pz += mz;
        mcc$set$posX(this, px);
        mcc$set$posY(this, py);
        mcc$set$posZ(this, pz);
        float horizontal = MathHelper.sqrt_double(mx * mx + mz * mz);
        mcc$set$rotationYaw(this, (float) (Math.atan2(mz, mx) * 180.0D / Math.PI) + 90.0F);
        mcc$set$rotationPitch(this, (float) (Math.atan2(horizontal, my) * 180.0D / Math.PI) - 90.0F);
        while (mcc$get$rotationPitch(this) - mcc$get$prevRotationPitch(this) < -180.0F) mcc$set$prevRotationPitch(this, mcc$get$prevRotationPitch(this) - 360.0F);
        while (mcc$get$rotationPitch(this) - mcc$get$prevRotationPitch(this) >= 180.0F) mcc$set$prevRotationPitch(this, mcc$get$prevRotationPitch(this) + 360.0F);
        while (mcc$get$rotationYaw(this) - mcc$get$prevRotationYaw(this) < -180.0F) mcc$set$prevRotationYaw(this, mcc$get$prevRotationYaw(this) - 360.0F);
        while (mcc$get$rotationYaw(this) - mcc$get$prevRotationYaw(this) >= 180.0F) mcc$set$prevRotationYaw(this, mcc$get$prevRotationYaw(this) + 360.0F);
        mcc$set$rotationPitch(this, mcc$get$prevRotationPitch(this) + (mcc$get$rotationPitch(this) - mcc$get$prevRotationPitch(this)) * 0.2F);
        mcc$set$rotationYaw(this, mcc$get$prevRotationYaw(this) + (mcc$get$rotationYaw(this) - mcc$get$prevRotationYaw(this)) * 0.2F);
        float factor = getMotionFactor();
        if (isInWater()) {
            for (int i = 0; i < 4; ++i) {
                world.spawnParticle("bubble", px - mx * 0.25D, py - my * 0.25D, pz - mz * 0.25D, mx, my, mz);
            }
            factor = 0.8F;
        }
        mcc$set$motionX(this, (mx + mcc$get$accelerationX(this)) * factor);
        mcc$set$motionY(this, (my + mcc$get$accelerationY(this)) * factor);
        mcc$set$motionZ(this, (mz + mcc$get$accelerationZ(this)) * factor);
        world.spawnParticle("smoke", px, py + 0.5D, pz, 0.0D, 0.0D, 0.0D);
        setPosition(px, py, pz);
    }

    /**
     * Client: the server's velocity packet. 1.7.10 sent fireballs none (the client flew them from the spawn data); one inside the packet's range is
     * taken (a fireball hit back by a player), a clamped one (a component of 3.9) would slow a fast fireball down, so the client keeps its own.
     */
    @Override
    public void setVelocity(double x, double y, double z) {
        World world = mcc$world();
        if (world != null && world.isRemote && (Math.abs(x) >= 3.89D || Math.abs(y) >= 3.89D || Math.abs(z) >= 3.89D)) return;
        super.setVelocity(x, y, z);
    }

    @Override
    public void mcc$writeSpawnExtra(io.netty.buffer.ByteBuf buf) {
        buf.writeInt(mcc$get$shootingEntity(this) == null ? -1 : mcc$get$shootingEntity(this).getEntityId());
        buf.writeDouble(mcc$get$accelerationX(this));
        buf.writeDouble(mcc$get$accelerationY(this));
        buf.writeDouble(mcc$get$accelerationZ(this));
        buf.writeDouble(mcc$get$motionX(this));
        buf.writeDouble(mcc$get$motionY(this));
        buf.writeDouble(mcc$get$motionZ(this));
    }

    @Override
    public void mcc$readSpawnExtra(io.netty.buffer.ByteBuf buf) {
        int shooter = buf.readInt();
        mcc$set$accelerationX(this, buf.readDouble());
        mcc$set$accelerationY(this, buf.readDouble());
        mcc$set$accelerationZ(this, buf.readDouble());
        mcc$set$motionX(this, buf.readDouble());
        mcc$set$motionY(this, buf.readDouble());
        mcc$set$motionZ(this, buf.readDouble());
        if (shooter >= 0 && mcc$world() != null && mcc$world().getEntityByID(shooter) instanceof EntityLivingBase living) mcc$set$shootingEntity(this, living);
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        if (mcc$keepsOwn(tag)) return;
        tag.setShort("xTile", (short) field_145795_e);
        tag.setShort("yTile", (short) field_145793_f);
        tag.setShort("zTile", (short) field_145794_g);
        tag.setByte("inTile", (byte) Block.getIdFromBlock(field_145796_h));
        tag.setByte("inGround", (byte) (inGround ? 1 : 0));
        tag.setTag("direction", newDoubleNBTList(mcc$get$motionX(this), mcc$get$motionY(this), mcc$get$motionZ(this)));
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        if (mcc$keepsOwn(tag)) return;
        field_145795_e = tag.getShort("xTile");
        field_145793_f = tag.getShort("yTile");
        field_145794_g = tag.getShort("zTile");
        field_145796_h = Block.getBlockById(tag.getByte("inTile") & 255);
        inGround = tag.getByte("inGround") == 1;
        if (tag.hasKey("direction", 9)) {
            NBTTagList direction = tag.getTagList("direction", 6);
            mcc$set$motionX(this, direction.getDoubleAt(0));
            mcc$set$motionY(this, direction.getDoubleAt(1));
            mcc$set$motionZ(this, direction.getDoubleAt(2));
        } else {
            setDead();
        }
    }

    @Override
    public boolean canBeCollidedWith() {
        return true;
    }

    @Override
    public float getCollisionBorderSize() {
        return 1.0F;
    }

    /** Hit by an entity: flies off along the attacker's look, and the attacker becomes its shooter (fireballs hit back at ghasts). */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        if (isEntityInvulnerable()) return false;
        setBeenAttacked();
        Entity attacker = source.getEntity();
        if (attacker == null) return false;
        Vec3 look = attacker.getLookVec();
        if (look != null) {
            mcc$set$motionX(this, look.xCoord);
            mcc$set$motionY(this, look.yCoord);
            mcc$set$motionZ(this, look.zCoord);
            mcc$set$accelerationX(this, look.xCoord * 0.1D);
            mcc$set$accelerationY(this, look.yCoord * 0.1D);
            mcc$set$accelerationZ(this, look.zCoord * 0.1D);
        }
        if (attacker instanceof EntityLivingBase living) mcc$set$shootingEntity(this, living);
        return true;
    }

    @Override
    public float getShadowSize() {
        return 0.0F;
    }

    @Override
    public float getBrightness(float partial) {
        return 1.0F;
    }

    @Override
    public int getBrightnessForRender(float partial) {
        return 15728880;
    }

    @Override
    public boolean mcc$answers(String method) {
        return method.equals("isInRangeToRenderDist") || super.mcc$answers(method);
    }
}
