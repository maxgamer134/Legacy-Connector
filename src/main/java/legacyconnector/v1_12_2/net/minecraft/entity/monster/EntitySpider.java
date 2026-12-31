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

/** 1.12.2 spider: climbs walls (a view reads the modern spider), leaps at its target. */
public class EntitySpider extends EntityMob {
    public EntitySpider(World world) {
        super(world);
        mcc$kindSize(1.4F, 0.9F);
    }

    protected EntitySpider(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.monster.Spider mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.monster.Spider m ? m : null;
    }

    private static final DataParameter<Byte> CLIMBING =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntitySpider.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BYTE, net.minecraft.world.entity.monster.Spider.class, "DATA_FLAGS_ID");

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(CLIMBING, (byte) 0);
    }

    @Override
    protected void initEntityAI() {
        tasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAISwimming(this));
        tasks.addTask(3, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAILeapAtTarget(this, 0.4F));
        tasks.addTask(4, new AISpiderAttack(this));
        tasks.addTask(5, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWanderAvoidWater(this, 0.8D));
        tasks.addTask(6, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest(this, EntityPlayer.class, 8.0F));
        tasks.addTask(6, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAILookIdle(this));
        targetTasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIHurtByTarget(this, false));
        targetTasks.addTask(2, new AISpiderTarget<>(this, EntityPlayer.class));
        targetTasks.addTask(3, new AISpiderTarget<>(this, EntityIronGolem.class));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(16.0D);
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.30000001192092896D);
    }

    public boolean isBesideClimbableBlock() {
        var m = mcc$self();
        if (m != null) return m.isClimbing();
        Byte b = dataManager.get(CLIMBING);
        return b != null && (b & 1) != 0;
    }

    public void setBesideClimbableBlock(boolean climbing) {
        var m = mcc$self();
        if (m != null) {
            m.setClimbing(climbing);
            return;
        }
        Byte b = dataManager.get(CLIMBING);
        byte v = b == null ? 0 : b;
        dataManager.set(CLIMBING, (byte) (climbing ? v | 1 : v & -2));
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (mcc$hosted() && mcc$entity != null && !mcc$entity.level().isClientSide()) setBesideClimbableBlock(mcc$get$collidedHorizontally(this));
    }

    @Override
    public boolean isOnLadder() {
        return isBesideClimbableBlock();
    }

    @Override
    public void setInWeb() {
    }

    @Override
    public boolean isPotionApplicable(legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect effect) {
        if (effect != null && effect.getPotion() == legacyconnector.v1_12_2.net.minecraft.init.MobEffects.POISON) {
            var event = new legacyconnector.v1_12_2.net.minecraftforge.event.entity.living.PotionEvent.PotionApplicableEvent(this, effect);
            legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
            return event.getResult() == legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.ALLOW;
        }
        return super.isPotionApplicable(effect);
    }

    @Override
    public double getMountedYOffset() {
        return mcc$get$height(this) * 0.5F;
    }

    @Override
    public float getEyeHeight() {
        return 0.65F;
    }

    protected SoundEvent getStepSound() {
        return legacy(SoundEvents.SPIDER_STEP);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return legacy(SoundEvents.SPIDER_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(SoundEvents.SPIDER_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(SoundEvents.SPIDER_DEATH);
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureAttribute getCreatureAttribute() {
        return legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureAttribute.ARTHROPOD;
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/spider");
    }

    /** The spawn-group data of spiders: on hard difficulty a group may share one permanent effect (speed, strength, regeneration, invisibility). */
    public static class GroupData implements legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData {
        public legacyconnector.v1_12_2.net.minecraft.potion.Potion effect;

        /** Picks the effect: speed (2 in 5), strength, regeneration or invisibility. */
        public void setRandomEffect(java.util.Random rand) {
            int i = rand.nextInt(5);
            if (i <= 1) effect = legacyconnector.v1_12_2.net.minecraft.init.MobEffects.SPEED;
            else if (i <= 2) effect = legacyconnector.v1_12_2.net.minecraft.init.MobEffects.STRENGTH;
            else if (i <= 3) effect = legacyconnector.v1_12_2.net.minecraft.init.MobEffects.REGENERATION;
            else effect = legacyconnector.v1_12_2.net.minecraft.init.MobEffects.INVISIBILITY;
        }
    }

    @Override
    protected legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNavigate createNavigator(World world) {
        return new legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNavigateClimber(this, world);
    }

    @Override
    protected void playStepSound(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.Block block) {
        playSound(getStepSound(), 0.15F, 1.0F);
    }

    /** One in a hundred carries a skeleton; on hard difficulty a group may share an effect that never ends. */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData onInitialSpawn(legacyconnector.v1_12_2.net.minecraft.world.DifficultyInstance difficulty,
            legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData data) {
        data = super.onInitialSpawn(difficulty, data);
        if (!mcc$hosted()) return data;
        World world = mcc$get$world(this);
        if (world.rand.nextInt(100) == 0) {
            var rider = new EntitySkeleton(world);
            rider.setLocationAndAngles(mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), mcc$get$rotationYaw(this), 0.0F);
            rider.onInitialSpawn(difficulty, null);
            mcc$addRider(rider);
        }
        if (data == null) {
            var group = new GroupData();
            data = group;
            if (world.getDifficulty() == legacyconnector.v1_12_2.net.minecraft.world.EnumDifficulty.HARD && difficulty != null
                    && world.rand.nextFloat() < 0.1F * difficulty.getClampedAdditionalDifficulty()) group.setRandomEffect(world.rand);
        }
        if (data instanceof GroupData group && group.effect != null) {
            addPotionEffect(new legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect(group.effect, Integer.MAX_VALUE));
        }
        return data;
    }

    /** Lets go of its target in the light, by and by. */
    static class AISpiderAttack extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIAttackMelee {
        public AISpiderAttack(EntitySpider spider) {
            super(spider, 1.0D, true);
        }

        @Override
        public boolean shouldContinueExecuting() {
            if (attacker.getBrightness() >= 0.5F && attacker.getRNG().nextInt(100) == 0) {
                attacker.setAttackTarget(null);
                return false;
            }
            return super.shouldContinueExecuting();
        }

        @Override
        protected double getAttackReachSqr(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target) {
            return 4.0F + mcc$get$width(target);
        }
    }

    /** Looks for prey in the dark only. */
    static class AISpiderTarget<T extends legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase>
            extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget<T> {
        public AISpiderTarget(EntitySpider spider, Class<T> target) {
            super(spider, target, true);
        }

        @Override
        public boolean shouldExecute() {
            return taskOwner.getBrightness() < 0.5F && super.shouldExecute();
        }
    }
}
