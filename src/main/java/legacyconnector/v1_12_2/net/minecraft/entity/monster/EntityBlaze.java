package legacyconnector.v1_12_2.net.minecraft.entity.monster;

import legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper;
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

/** 1.12.2 blaze: fire immune, floats, hurt by water. */
public class EntityBlaze extends EntityMob {
    public EntityBlaze(World world) {
        super(world);
        mcc$kindSize(0.6F, 1.8F);
        if (mcc$hosted()) {
            setPathPriority(legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNodeType.WATER, -1.0F);
            setPathPriority(legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNodeType.LAVA, 8.0F);
            setPathPriority(legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNodeType.DANGER_FIRE, 0.0F);
            setPathPriority(legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNodeType.DAMAGE_FIRE, 0.0F);
        }
        experienceValue = 10;
    }

    protected EntityBlaze(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.monster.Blaze mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.monster.Blaze m ? m : null;
    }

    /** Phantom: how far above its target's eyes the blaze still flies up, and the ticks until it picks another height. */
    @Deprecated
    public float heightOffset;
    private float mcc$local_heightOffset = 0.5F;
    @Deprecated
    public int heightOffsetUpdateTime;
    private int mcc$local_heightOffsetUpdateTime;

    public static float mcc$get$heightOffset(EntityBlaze e) {
        var m = e.mcc$self();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.BLAZE_HEIGHT_OFFSET.getFloat(m) : e.mcc$local_heightOffset;
    }

    public static void mcc$set$heightOffset(EntityBlaze e, float v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.BLAZE_HEIGHT_OFFSET.set(m, v);
        else e.mcc$local_heightOffset = v;
    }

    public static int mcc$get$heightOffsetUpdateTime(EntityBlaze e) {
        var m = e.mcc$self();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.BLAZE_HEIGHT_OFFSET_UPDATE_TIME.getInt(m) : e.mcc$local_heightOffsetUpdateTime;
    }

    public static void mcc$set$heightOffsetUpdateTime(EntityBlaze e, int v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.BLAZE_HEIGHT_OFFSET_UPDATE_TIME.set(m, v);
        else e.mcc$local_heightOffsetUpdateTime = v;
    }

    private static final DataParameter<Byte> ON_FIRE =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityBlaze.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BYTE, net.minecraft.world.entity.monster.Blaze.class, "DATA_FLAGS_ID");

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(ON_FIRE, (byte) 0);
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE).setBaseValue(6.0D);
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.23000000417232513D);
        getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(48.0D);
    }

    public boolean isCharged() {
        Byte b = dataManager.get(ON_FIRE);
        return b != null && (b & 1) != 0;
    }

    public void setOnFire(boolean onFire) {
        Byte b = dataManager.get(ON_FIRE);
        byte v = b == null ? 0 : b;
        dataManager.set(ON_FIRE, (byte) (onFire ? v | 1 : v & -2));
    }

    @Override
    public boolean isImmuneToFire() {
        return true;
    }

    @Override
    public boolean isBurning() {
        return isCharged() || super.isBurning();
    }

    @Override
    public void fall(float distance, float damageMultiplier) {
    }

    @Override
    public float getBrightness() {
        return 1.0F;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return legacy(SoundEvents.BLAZE_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(SoundEvents.BLAZE_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(SoundEvents.BLAZE_DEATH);
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/blaze");
    }

    /** It glows. */
    @Override
    public int getBrightnessForRender() {
        return 15728880;
    }

    @Override
    protected void initEntityAI() {
        tasks.addTask(4, new AIFireballAttack(this));
        tasks.addTask(5, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIMoveTowardsRestriction(this, 1.0D));
        tasks.addTask(7, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWanderAvoidWater(this, 1.0D, 0.0F));
        tasks.addTask(8, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest(this, EntityPlayer.class, 8.0F));
        tasks.addTask(8, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAILookIdle(this));
        targetTasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIHurtByTarget(this, true));
        targetTasks.addTask(2, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget<>(this, EntityPlayer.class, true));
    }

    /** The light does not keep it from spawning. */
    @Override
    protected boolean isValidLightLevel() {
        return true;
    }

    /** Sinks slowly, crackling and smoking. */
    @Override
    public void onLivingUpdate() {
        if (mcc$hosted()) {
            if (!mcc$get$onGround(this) && mcc$get$motionY(this) < 0.0D) mcc$set$motionY(this, mcc$get$motionY(this) * 0.6D);
            World world = mcc$get$world(this);
            if (world.isRemote) {
                double x = mcc$get$posX(this), y = mcc$get$posY(this), z = mcc$get$posZ(this);
                if (rand.nextInt(24) == 0 && !isSilent()) {
                    world.playSound(x + 0.5D, y + 0.5D, z + 0.5D, legacy(SoundEvents.BLAZE_BURN), getSoundCategory(), 1.0F + rand.nextFloat(), rand.nextFloat() * 0.7F + 0.3F, false);
                }
                for (int i = 0; i < 2; ++i) {
                    world.spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.SMOKE_LARGE, x + (rand.nextDouble() - 0.5D) * mcc$get$width(this),
                            y + rand.nextDouble() * mcc$get$height(this), z + (rand.nextDouble() - 0.5D) * mcc$get$width(this), 0.0D, 0.0D, 0.0D);
                }
            }
        }
        super.onLivingUpdate();
    }

    /** Water hurts it; it rises above the eyes of its target. */
    @Override
    protected void updateAITasks() {
        if (mcc$hosted()) {
            if (isWet()) attackEntityFrom(DamageSource.DROWN, 1.0F);
            mcc$set$heightOffsetUpdateTime(this, mcc$get$heightOffsetUpdateTime(this) - 1);
            if (mcc$get$heightOffsetUpdateTime(this) <= 0) {
                mcc$set$heightOffsetUpdateTime(this, 100);
                mcc$set$heightOffset(this, 0.5F + (float) rand.nextGaussian() * 3.0F);
            }
            var target = getAttackTarget();
            if (target != null && mcc$get$posY(target) + target.getEyeHeight() > mcc$get$posY(this) + getEyeHeight() + mcc$get$heightOffset(this)) {
                mcc$set$motionY(this, mcc$get$motionY(this) + (0.30000001192092896D - mcc$get$motionY(this)) * 0.30000001192092896D);
                mcc$set$isAirBorne(this, true);
            }
        }
        super.updateAITasks();
    }

    /** Glows for three seconds, shoots three small fireballs and rests for five; near by it hits. */
    static class AIFireballAttack extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIBase {
        private final EntityBlaze blaze;
        private int attackStep;
        private int attackTime;

        public AIFireballAttack(EntityBlaze blaze) {
            this.blaze = blaze;
            setMutexBits(3);
        }

        @Override
        public boolean shouldExecute() {
            var target = blaze.getAttackTarget();
            return target != null && target.isEntityAlive();
        }

        @Override
        public void startExecuting() {
            attackStep = 0;
        }

        @Override
        public void resetTask() {
            blaze.setOnFire(false);
        }

        @Override
        public void updateTask() {
            --attackTime;
            var target = blaze.getAttackTarget();
            double distance = blaze.getDistanceSq(target);
            double follow = getFollowDistance();
            if (distance < 4.0D) {
                if (attackTime <= 0) {
                    attackTime = 20;
                    blaze.attackEntityAsMob(target);
                }
                blaze.getMoveHelper().setMoveTo(mcc$get$posX(target), mcc$get$posY(target), mcc$get$posZ(target), 1.0D);
            } else if (distance < follow * follow) {
                double dx = mcc$get$posX(target) - mcc$get$posX(blaze);
                double dy = target.getEntityBoundingBox().minY + mcc$get$height(target) / 2.0F - (mcc$get$posY(blaze) + mcc$get$height(blaze) / 2.0F);
                double dz = mcc$get$posZ(target) - mcc$get$posZ(blaze);
                if (attackTime <= 0) {
                    ++attackStep;
                    if (attackStep == 1) {
                        attackTime = 60;
                        blaze.setOnFire(true);
                    } else if (attackStep <= 4) {
                        attackTime = 6;
                    } else {
                        attackTime = 100;
                        attackStep = 0;
                        blaze.setOnFire(false);
                    }
                    if (attackStep > 1) {
                        float spread = MathHelper.sqrt(MathHelper.sqrt(distance)) * 0.5F;
                        World world = mcc$get$world(blaze);
                        world.playEvent(null, 1018, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos((int) mcc$get$posX(blaze), (int) mcc$get$posY(blaze),
                                (int) mcc$get$posZ(blaze)), 0);
                        var fireball = new legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntitySmallFireball(world, blaze, dx + blaze.getRNG().nextGaussian() * spread, dy,
                                dz + blaze.getRNG().nextGaussian() * spread);
                        mcc$set$posY(fireball, mcc$get$posY(blaze) + mcc$get$height(blaze) / 2.0F + 0.5D);
                        world.spawnEntity(fireball);
                    }
                }
                blaze.getLookHelper().setLookPositionWithEntity(target, 10.0F, 10.0F);
            } else {
                blaze.getNavigator().clearPath();
                blaze.getMoveHelper().setMoveTo(mcc$get$posX(target), mcc$get$posY(target), mcc$get$posZ(target), 1.0D);
            }
            super.updateTask();
        }

        private double getFollowDistance() {
            var follow = blaze.getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE);
            return follow == null ? 16.0D : follow.getAttributeValue();
        }
    }
}
