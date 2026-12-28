package legacyconnector.v1_12_2.net.minecraft.entity.passive;

import static org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy;

import legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.sounds.SoundEvents;

/** 1.12.2 squid: swims by its movement vector, inks when hurt. */
public class EntitySquid extends EntityWaterMob {
    public EntitySquid(World world) {
        super(world);
        mcc$kindSize(0.8F, 0.8F);
        rand.setSeed(1 + getEntityId());
        mcc$local_rotationVelocity = 1.0F / (rand.nextFloat() + 1.0F) * 0.2F;
    }

    protected EntitySquid(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.animal.squid.Squid mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.animal.squid.Squid m ? m : null;
    }

    /** Phantom: the strength of the squid's stroke, how fast its tentacles move and how fast it turns. */
    @Deprecated
    public float randomMotionSpeed;
    private float mcc$local_randomMotionSpeed;
    @Deprecated
    public float rotationVelocity;
    private float mcc$local_rotationVelocity;
    @Deprecated
    public float rotateSpeed;
    private float mcc$local_rotateSpeed;

    public static float mcc$get$randomMotionSpeed(EntitySquid e) {
        var m = e.mcc$self();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.SQUID_RANDOM_MOTION_SPEED.getFloat(m) : e.mcc$local_randomMotionSpeed;
    }

    public static void mcc$set$randomMotionSpeed(EntitySquid e, float v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.SQUID_RANDOM_MOTION_SPEED.set(m, v);
        else e.mcc$local_randomMotionSpeed = v;
    }

    public static float mcc$get$rotationVelocity(EntitySquid e) {
        var m = e.mcc$self();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.SQUID_ROTATION_VELOCITY.getFloat(m) : e.mcc$local_rotationVelocity;
    }

    public static void mcc$set$rotationVelocity(EntitySquid e, float v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.SQUID_ROTATION_VELOCITY.set(m, v);
        else e.mcc$local_rotationVelocity = v;
    }

    public static float mcc$get$rotateSpeed(EntitySquid e) {
        var m = e.mcc$self();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.SQUID_ROTATE_SPEED.getFloat(m) : e.mcc$local_rotateSpeed;
    }

    public static void mcc$set$rotateSpeed(EntitySquid e, float v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.SQUID_ROTATE_SPEED.set(m, v);
        else e.mcc$local_rotateSpeed = v;
    }

    public float squidPitch;
    public float prevSquidPitch;
    public float squidYaw;
    public float prevSquidYaw;
    public float squidRotation;
    public float prevSquidRotation;
    public float tentacleAngle;
    public float lastTentacleAngle;
    private float randomMotionVecX;
    private float randomMotionVecY;
    private float randomMotionVecZ;

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(10.0D);
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.7D);
    }

    /** The direction it swims in (the modern squid's movement vector for views). */
    public void setMovementVector(float x, float y, float z) {
        var m = mcc$self();
        if (m != null && !mcc$hosted()) m.setMovementVector(x, y, z);
        randomMotionVecX = x;
        randomMotionVecY = y;
        randomMotionVecZ = z;
    }

    public boolean hasMovementVector() {
        return randomMotionVecX != 0.0F || randomMotionVecY != 0.0F || randomMotionVecZ != 0.0F;
    }

    @Override
    public float getEyeHeight() {
        return mcc$get$height(this) * 0.5F;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return legacy(SoundEvents.SQUID_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(SoundEvents.SQUID_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(SoundEvents.SQUID_DEATH);
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/squid");
    }

    @Override
    protected void initEntityAI() {
        tasks.addTask(0, new AIMoveRandom());
    }

    /** It goes where its strokes carry it: no friction, no gravity here. */
    @Override
    public void travel(float strafe, float vertical, float forward) {
        if (!mcc$hosted()) super.travel(strafe, vertical, forward);
        else move(legacyconnector.v1_12_2.net.minecraft.entity.MoverType.SELF, mcc$get$motionX(this), mcc$get$motionY(this), mcc$get$motionZ(this));
    }

    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        if (!mcc$hosted()) return;
        final float pi = 3.1415927F;
        World world = mcc$get$world(this);
        prevSquidPitch = squidPitch;
        prevSquidYaw = squidYaw;
        prevSquidRotation = squidRotation;
        lastTentacleAngle = tentacleAngle;
        squidRotation += mcc$local_rotationVelocity;
        if (squidRotation > 6.283185307179586D) {
            if (world.isRemote) {
                squidRotation = 6.2831855F;
            } else {
                squidRotation = (float) (squidRotation - 6.283185307179586D);
                if (rand.nextInt(10) == 0) mcc$local_rotationVelocity = 1.0F / (rand.nextFloat() + 1.0F) * 0.2F;
                world.setEntityState(this, (byte) 19);
            }
        }
        if (mcc$get$inWater(this)) {
            if (squidRotation < pi) {
                float f = squidRotation / pi;
                tentacleAngle = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sin(f * f * pi) * pi * 0.25F;
                if (f > 0.75D) {
                    mcc$local_randomMotionSpeed = 1.0F;
                    mcc$local_rotateSpeed = 1.0F;
                } else {
                    mcc$local_rotateSpeed *= 0.8F;
                }
            } else {
                tentacleAngle = 0.0F;
                mcc$local_randomMotionSpeed *= 0.9F;
                mcc$local_rotateSpeed *= 0.99F;
            }
            if (!world.isRemote) {
                mcc$set$motionX(this, randomMotionVecX * mcc$local_randomMotionSpeed);
                mcc$set$motionY(this, randomMotionVecY * mcc$local_randomMotionSpeed);
                mcc$set$motionZ(this, randomMotionVecZ * mcc$local_randomMotionSpeed);
            }
            double mx = mcc$get$motionX(this), mz = mcc$get$motionZ(this);
            float flat = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sqrt(mx * mx + mz * mz);
            float body = mcc$get$renderYawOffset(this);
            body += (-((float) legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.atan2(mx, mz)) * 57.295776F - body) * 0.1F;
            mcc$set$renderYawOffset(this, body);
            mcc$set$rotationYaw(this, body);
            squidYaw = (float) (squidYaw + Math.PI * mcc$local_rotateSpeed * 1.5D);
            squidPitch += (-((float) legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.atan2(flat, mcc$get$motionY(this))) * 57.295776F - squidPitch) * 0.1F;
        } else {
            tentacleAngle = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.abs(legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sin(squidRotation)) * pi * 0.25F;
            if (!world.isRemote) {
                mcc$set$motionX(this, 0.0D);
                mcc$set$motionZ(this, 0.0D);
                double my = mcc$get$motionY(this);
                if (isPotionActive(legacyconnector.v1_12_2.net.minecraft.init.MobEffects.LEVITATION)) {
                    my += 0.05D * (getActivePotionEffect(legacyconnector.v1_12_2.net.minecraft.init.MobEffects.LEVITATION).getAmplifier() + 1) - my;
                } else if (!hasNoGravity()) {
                    my -= 0.08D;
                }
                mcc$set$motionY(this, my * 0.9800000190734863D);
            }
            squidPitch = (float) (squidPitch + (-90.0F - squidPitch) * 0.02D);
        }
    }

    /** 19: a new stroke begins. */
    @Override
    public void handleStatusUpdate(byte id) {
        if (mcc$hosted() && id == 19) squidRotation = 0.0F;
        else super.handleStatusUpdate(id);
    }

    @Override
    protected float getSoundVolume() {
        return mcc$hosted() ? 0.4F : super.getSoundVolume();
    }

    @Override
    protected boolean canTriggerWalking() {
        return !mcc$hosted() && super.canTriggerWalking();
    }

    @Override
    public boolean getCanSpawnHere() {
        if (!mcc$hosted()) return super.getCanSpawnHere();
        return mcc$y() > 45.0D && mcc$y() < mcc$get$world(this).getSeaLevel() && super.getCanSpawnHere();
    }

    /** Now and then a stroke in another direction; none while no player is near for long. */
    class AIMoveRandom extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIBase {
        @Override
        public boolean shouldExecute() {
            return true;
        }

        @Override
        public void updateTask() {
            if (getIdleTime() > 100) {
                setMovementVector(0.0F, 0.0F, 0.0F);
            } else if (getRNG().nextInt(50) == 0 || !mcc$get$inWater(EntitySquid.this) || !hasMovementVector()) {
                float turn = getRNG().nextFloat() * 6.2831855F;
                float x = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.cos(turn) * 0.2F;
                float y = -0.1F + getRNG().nextFloat() * 0.2F;
                float z = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sin(turn) * 0.2F;
                setMovementVector(x, y, z);
            }
        }
    }
}
