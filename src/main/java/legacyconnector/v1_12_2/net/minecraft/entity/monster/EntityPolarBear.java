package legacyconnector.v1_12_2.net.minecraft.entity.monster;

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

/** 1.12.2 polar bear: neutral, stands up to attack, defends its cubs. */
public class EntityPolarBear extends legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityAnimal {
    public EntityPolarBear(World world) {
        super(world);
        mcc$kindSize(1.3F, 1.4F);
    }

    protected EntityPolarBear(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.animal.PolarBear mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.animal.PolarBear m ? m : null;
    }

    /** Phantom: the standing animation (0 to 6 on the client; the one with the 0 is the tick before) and the ticks until the next warning growl. */
    @Deprecated
    public float clientSideStandAnimation0;
    private float mcc$local_clientSideStandAnimation0;
    @Deprecated
    public float clientSideStandAnimation;
    private float mcc$local_clientSideStandAnimation;
    @Deprecated
    public int warningSoundTicks;
    /** A mod's own bear: the tick the wait is over. */
    private int mcc$local_warningSoundTicks;

    public static float mcc$get$clientSideStandAnimation0(EntityPolarBear e) {
        var m = e.mcc$self();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.POLAR_BEAR_CLIENT_SIDE_STAND_ANIMATION_0.getFloat(m) : e.mcc$local_clientSideStandAnimation0;
    }

    public static void mcc$set$clientSideStandAnimation0(EntityPolarBear e, float v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.POLAR_BEAR_CLIENT_SIDE_STAND_ANIMATION_0.set(m, v);
        else e.mcc$local_clientSideStandAnimation0 = v;
    }

    public static float mcc$get$clientSideStandAnimation(EntityPolarBear e) {
        var m = e.mcc$self();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.POLAR_BEAR_CLIENT_SIDE_STAND_ANIMATION.getFloat(m) : e.mcc$local_clientSideStandAnimation;
    }

    public static void mcc$set$clientSideStandAnimation(EntityPolarBear e, float v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.POLAR_BEAR_CLIENT_SIDE_STAND_ANIMATION.set(m, v);
        else e.mcc$local_clientSideStandAnimation = v;
    }

    public static int mcc$get$warningSoundTicks(EntityPolarBear e) {
        var m = e.mcc$self();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.POLAR_BEAR_WARNING_SOUND_TICKS.getInt(m) : Math.max(0, e.mcc$local_warningSoundTicks - mcc$get$ticksExisted(e));
    }

    public static void mcc$set$warningSoundTicks(EntityPolarBear e, int v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.POLAR_BEAR_WARNING_SOUND_TICKS.set(m, v);
        else e.mcc$local_warningSoundTicks = mcc$get$ticksExisted(e) + v;
    }

    private static final DataParameter<Boolean> IS_STANDING =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityPolarBear.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BOOLEAN, net.minecraft.world.entity.animal.PolarBear.class, "DATA_STANDING_ID");

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(IS_STANDING, false);
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(30.0D);
        getEntityAttribute(SharedMonsterAttributes.FOLLOW_RANGE).setBaseValue(20.0D);
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.25D);
        getAttributeMap().registerAttribute(SharedMonsterAttributes.ATTACK_DAMAGE).setBaseValue(6.0D);
    }

    public boolean isStanding() {
        var m = mcc$self();
        return m != null ? m.isStanding() : Boolean.TRUE.equals(dataManager.get(IS_STANDING));
    }

    public void setStanding(boolean standing) {
        var m = mcc$self();
        if (m != null) m.setStanding(standing);
        else dataManager.set(IS_STANDING, standing);
    }

    public float getStandingAnimationScale(float partialTicks) {
        var m = mcc$self();
        return m != null ? m.getStandingAnimationScale(partialTicks)
                : (mcc$local_clientSideStandAnimation0 + (mcc$local_clientSideStandAnimation - mcc$local_clientSideStandAnimation0) * partialTicks) / 6.0F;
    }

    /** The growl that warns before the bear attacks, at most once every two seconds (the bear's tick counts the delay down). */
    protected void playWarningSound() {
        if (mcc$get$warningSoundTicks(this) > 0) return;
        playSound(legacy(SoundEvents.POLAR_BEAR_WARNING), 1.0F, 1.0F);
        mcc$set$warningSoundTicks(this, 40);
    }

    @Override
    public boolean attackEntityAsMob(legacyconnector.v1_12_2.net.minecraft.entity.Entity target) {
        var damage = getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE);
        boolean hit = target != null && target.attackEntityFrom(DamageSource.causeMobDamage(this), damage == null ? 6.0F : (int) damage.getAttributeValue());
        if (hit) applyEnchantments(this, target);
        return hit;
    }

    @Override
    public boolean isBreedingItem(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        return false;
    }

    @Override
    public EntityPolarBear createChild(legacyconnector.v1_12_2.net.minecraft.entity.EntityAgeable ageable) {
        return new EntityPolarBear(mcc$get$world(this));
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return legacy(isChild() ? SoundEvents.POLAR_BEAR_AMBIENT_BABY : SoundEvents.POLAR_BEAR_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(SoundEvents.POLAR_BEAR_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(SoundEvents.POLAR_BEAR_DEATH);
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/polar_bear");
    }

    @Override
    protected void initEntityAI() {
        super.initEntityAI();
        tasks.addTask(0, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAISwimming(this));
        tasks.addTask(1, new AIMeleeAttack());
        tasks.addTask(1, new AIPanic());
        tasks.addTask(4, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIFollowParent(this, 1.25D));
        tasks.addTask(5, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWander(this, 1.0D));
        tasks.addTask(6, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest(this, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.class, 6.0F));
        tasks.addTask(7, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAILookIdle(this));
        targetTasks.addTask(1, new AIHurtByTarget());
        targetTasks.addTask(2, new AIAttackPlayer());
    }

    /** The clients raise and lower a bear that stands up. */
    @Override
    public void onUpdate() {
        super.onUpdate();
        if (!mcc$hosted() || !mcc$get$world(this).isRemote) return;
        mcc$local_clientSideStandAnimation0 = mcc$local_clientSideStandAnimation;
        mcc$local_clientSideStandAnimation = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.clamp(mcc$local_clientSideStandAnimation + (isStanding() ? 1.0F : -1.0F), 0.0F, 6.0F);
    }

    @Override
    protected void playStepSound(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.Block block) {
        if (!mcc$hosted()) super.playStepSound(pos, block);
        else playSound(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_POLAR_BEAR_STEP, 0.15F, 1.0F);
    }

    @Override
    protected float getWaterSlowDown() {
        return mcc$hosted() ? 0.98F : super.getWaterSlowDown();
    }

    /** The first bear of a group is grown, the others are its cubs. */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData onInitialSpawn(legacyconnector.v1_12_2.net.minecraft.world.DifficultyInstance difficulty,
            legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData livingdata) {
        if (!mcc$hosted()) return super.onInitialSpawn(difficulty, livingdata);
        if (livingdata instanceof GroupData group) {
            if (group.madeParent) setGrowingAge(-24000);
            return livingdata;
        }
        GroupData group = new GroupData();
        group.madeParent = true;
        return group;
    }

    static class GroupData implements legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData {
        public boolean madeParent;

        private GroupData() {}
    }

    /** Stands up and growls when its target comes close, then strikes. */
    class AIMeleeAttack extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIAttackMelee {
        public AIMeleeAttack() {
            super(EntityPolarBear.this, 1.25D, true);
        }

        @Override
        protected void checkAndPerformAttack(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase enemy, double distance) {
            double reach = getAttackReachSqr(enemy);
            if (distance <= reach && attackTick <= 0) {
                attackTick = 20;
                attacker.attackEntityAsMob(enemy);
                setStanding(false);
            } else if (distance <= reach * 2.0D) {
                if (attackTick <= 0) {
                    setStanding(false);
                    attackTick = 20;
                }
                if (attackTick <= 10) {
                    setStanding(true);
                    playWarningSound();
                }
            } else {
                attackTick = 20;
                setStanding(false);
            }
        }

        @Override
        public void resetTask() {
            setStanding(false);
            super.resetTask();
        }

        @Override
        protected double getAttackReachSqr(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target) {
            return 4.0F + legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.mcc$get$width(target);
        }
    }

    /** Cubs flee, grown bears only from fire. */
    class AIPanic extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIPanic {
        public AIPanic() {
            super(EntityPolarBear.this, 2.0D);
        }

        @Override
        public boolean shouldExecute() {
            return (EntityPolarBear.this.isChild() || EntityPolarBear.this.isBurning()) && super.shouldExecute();
        }
    }

    /** A cub that is hurt calls the grown bears and does not fight itself. */
    class AIHurtByTarget extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIHurtByTarget {
        public AIHurtByTarget() {
            super(EntityPolarBear.this, false);
        }

        @Override
        public void startExecuting() {
            super.startExecuting();
            if (EntityPolarBear.this.isChild()) {
                alertOthers();
                resetTask();
            }
        }

        @Override
        protected void setEntityAttackTarget(legacyconnector.v1_12_2.net.minecraft.entity.EntityCreature creature, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target) {
            if (creature instanceof EntityPolarBear && !creature.isChild()) super.setEntityAttackTarget(creature, target);
        }
    }

    /** A grown bear with a cub near attacks players that come near. */
    class AIAttackPlayer extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget<legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer> {
        public AIAttackPlayer() {
            super(EntityPolarBear.this, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.class, 20, true, true, null);
        }

        @Override
        public boolean shouldExecute() {
            if (EntityPolarBear.this.isChild()) return false;
            if (super.shouldExecute()) {
                for (Object bear : mcc$get$world(EntityPolarBear.this).getEntitiesWithinAABB(EntityPolarBear.class,
                        getEntityBoundingBox().grow(8.0D, 4.0D, 8.0D))) {
                    if (((EntityPolarBear) bear).isChild()) return true;
                }
            }
            setAttackTarget(null);
            return false;
        }

        @Override
        protected double getTargetDistance() {
            return super.getTargetDistance() * 0.5D;
        }
    }
}
