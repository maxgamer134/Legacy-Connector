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

/** 1.12.2 rabbit (a view reads the modern rabbit's type). */
public class EntityRabbit extends EntityAnimal {
    public EntityRabbit(World world) {
        super(world);
        mcc$kindSize(0.4F, 0.5F);
        jumpHelper = new RabbitJumpHelper(this);
        moveHelper = new RabbitMoveHelper(this);
        if (!mcc$existingNativeView()) setMovementSpeed(0.0D);
    }

    protected EntityRabbit(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.animal.Rabbit mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.animal.Rabbit m ? m : null;
    }

    /** Phantom: the length of the hop, the ticks until the next one, and the ticks until the rabbit wants another carrot. */
    @Deprecated
    public int jumpDuration;
    private int mcc$local_jumpDuration;
    @Deprecated
    public int currentMoveTypeDuration;
    private int mcc$local_currentMoveTypeDuration;
    @Deprecated
    public int carrotTicks;
    private int mcc$local_carrotTicks;

    public static int mcc$get$jumpDuration(EntityRabbit e) {
        var m = e.mcc$self();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.RABBIT_JUMP_DURATION.getInt(m) : e.mcc$local_jumpDuration;
    }

    public static void mcc$set$jumpDuration(EntityRabbit e, int v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.RABBIT_JUMP_DURATION.set(m, v);
        else e.mcc$local_jumpDuration = v;
    }

    public static int mcc$get$currentMoveTypeDuration(EntityRabbit e) {
        var m = e.mcc$self();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.RABBIT_CURRENT_MOVE_TYPE_DURATION.getInt(m) : e.mcc$local_currentMoveTypeDuration;
    }

    public static void mcc$set$currentMoveTypeDuration(EntityRabbit e, int v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.RABBIT_CURRENT_MOVE_TYPE_DURATION.set(m, v);
        else e.mcc$local_currentMoveTypeDuration = v;
    }

    public static int mcc$get$carrotTicks(EntityRabbit e) {
        var m = e.mcc$self();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.RABBIT_CARROT_TICKS.getInt(m) : e.mcc$local_carrotTicks;
    }

    public static void mcc$set$carrotTicks(EntityRabbit e, int v) {
        var m = e.mcc$self();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.RABBIT_CARROT_TICKS.set(m, v);
        else e.mcc$local_carrotTicks = v;
    }

    private static final DataParameter<Integer> RABBIT_TYPE =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityRabbit.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.animal.Rabbit.class, "DATA_TYPE_ID");

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(RABBIT_TYPE, 0);
    }

    @Override
    protected void initEntityAI() {
        tasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAISwimming(this));
        tasks.addTask(1, new AIPanic(this, 2.2D));
        tasks.addTask(2, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIMate(this, 0.8D));
        tasks.addTask(3, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAITempt(this, 1.0D, legacyconnector.v1_12_2.net.minecraft.init.Items.CARROT, false));
        tasks.addTask(3, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAITempt(this, 1.0D, legacyconnector.v1_12_2.net.minecraft.init.Items.GOLDEN_CARROT, false));
        tasks.addTask(3, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAITempt(this, 1.0D, legacyconnector.v1_12_2.net.minecraft.item.Item.getItemFromBlock(legacyconnector.v1_12_2.net.minecraft.init.Blocks.YELLOW_FLOWER), false));
        tasks.addTask(4, new AIAvoidEntity(this, EntityPlayer.class, 8.0F, 2.2D, 2.2D));
        tasks.addTask(4, new AIAvoidEntity(this, EntityWolf.class, 10.0F, 2.2D, 2.2D));
        tasks.addTask(4, new AIAvoidEntity(this, legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityMob.class, 4.0F, 2.2D, 2.2D));
        tasks.addTask(5, new AIRaidFarm(this));
        tasks.addTask(6, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWanderAvoidWater(this, 0.6D));
        tasks.addTask(11, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest(this, EntityPlayer.class, 10.0F));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(3.0D);
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.30000001192092896D);
    }

    public int getRabbitType() {
        var m = mcc$self();
        if (m != null) return m.getVariant().id();
        Integer t = dataManager.get(RABBIT_TYPE);
        return t == null ? 0 : t;
    }

    public void setRabbitType(int type) {
        var m = mcc$self();
        if (m != null) {
            m.setVariant(net.minecraft.world.entity.animal.Rabbit.Variant.byId(type));
            return;
        }
        if (type == 99) {
            getEntityAttribute(SharedMonsterAttributes.ARMOR).setBaseValue(8.0D);
            tasks.addTask(4, new AIEvilAttack(this));
            targetTasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIHurtByTarget(this, false));
            targetTasks.addTask(2, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget<>(this, EntityPlayer.class, true));
            targetTasks.addTask(2, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAINearestAttackableTarget<>(this, EntityWolf.class, true));
            if (!hasCustomName()) setCustomNameTag(legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n.translateToLocal("entity.KillerBunny.name"));
        }
        dataManager.set(RABBIT_TYPE, type);
    }

    private int mcc$jumpTicks;

    /** How far through its hop the rabbit is (0 on the ground, 1 at the end of the hop): the modern rabbit's own hop animation. */
    public float getJumpCompletion(float partialTicks) {
        var m = mcc$self();
        if (m != null) return m.getJumpCompletion(partialTicks);
        return mcc$local_jumpDuration == 0 ? 0.0F : ((float) mcc$jumpTicks + partialTicks) / (float) mcc$local_jumpDuration;
    }

    /** Starts a hop (1.12: sets jumping and a ten tick hop animation). */
    public void startJumping() {
        var m = mcc$self();
        if (m != null) {
            m.startJumping();
            return;
        }
        setJumping(true);
        mcc$local_jumpDuration = 10;
        mcc$jumpTicks = 0;
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$self() != null && mcc$ownTag(tag)) return;
        tag.setInteger("RabbitType", getRabbitType());
        tag.setInteger("MoreCarrotTicks", mcc$get$carrotTicks(this));
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$self() != null && mcc$ownTag(tag)) return;
        setRabbitType(tag.getInteger("RabbitType"));
        mcc$set$carrotTicks(this, tag.getInteger("MoreCarrotTicks"));
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return legacy(SoundEvents.RABBIT_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(SoundEvents.RABBIT_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(SoundEvents.RABBIT_DEATH);
    }

    @Override
    public boolean isBreedingItem(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        if (!mcc$hosted()) return super.isBreedingItem(stack);
        return stack.getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.CARROT || stack.getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.GOLDEN_CARROT
                || stack.getItem() == legacyconnector.v1_12_2.net.minecraft.item.Item.getItemFromBlock(legacyconnector.v1_12_2.net.minecraft.init.Blocks.YELLOW_FLOWER);
    }

    @Override
    public EntityRabbit createChild(legacyconnector.v1_12_2.net.minecraft.entity.EntityAgeable ageable) {
        EntityRabbit child = new EntityRabbit(mcc$get$world(this));
        int type = getRandomRabbitType();
        if (rand.nextInt(20) != 0) type = ageable instanceof EntityRabbit other && rand.nextBoolean() ? other.getRabbitType() : getRabbitType();
        child.setRabbitType(type);
        return child;
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/rabbit");
    }

    private boolean wasOnGround;

    /** Higher hops up a step than on the flat, lower ones at a walk. */
    @Override
    protected float getJumpUpwardsMotion() {
        if (!mcc$hosted()) return super.getJumpUpwardsMotion();
        if (mcc$get$collidedHorizontally(this) || moveHelper.isUpdating() && moveHelper.getY() > mcc$y() + 0.5D) return 0.5F;
        var path = getNavigator().getPath();
        if (path != null && path.getCurrentPathIndex() < path.getCurrentPathLength() && path.getPosition(this).y > mcc$y() + 0.5D) return 0.5F;
        return moveHelper.getSpeed() <= 0.6D ? 0.2F : 0.3F;
    }

    @Override
    protected void jump() {
        super.jump();
        if (!mcc$hosted()) return;
        if (moveHelper.getSpeed() > 0.0D) {
            double mx = mcc$get$motionX(this), mz = mcc$get$motionZ(this);
            if (mx * mx + mz * mz < 0.010000000000000002D) moveRelative(0.0F, 0.0F, 1.0F, 0.1F);
        }
        World world = mcc$get$world(this);
        if (!world.isRemote) world.setEntityState(this, (byte) 1);
    }

    public void setMovementSpeed(double speed) {
        if (getNavigator() != null) getNavigator().setSpeed(speed);
        moveHelper.setMoveTo(moveHelper.getX(), moveHelper.getY(), moveHelper.getZ(), speed);
    }

    @Override
    public void setJumping(boolean jumping) {
        super.setJumping(jumping);
        if (jumping && mcc$hosted()) {
            playSound(getJumpSound(), getSoundVolume(), ((rand.nextFloat() - rand.nextFloat()) * 0.2F + 1.0F) * 0.8F);
        }
    }

    protected SoundEvent getJumpSound() {
        return legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_RABBIT_JUMP;
    }

    /** It moves in hops, with a pause after each. */
    @Override
    public void updateAITasks() {
        if (!mcc$hosted()) {
            super.updateAITasks();
            return;
        }
        if (mcc$local_currentMoveTypeDuration > 0) --mcc$local_currentMoveTypeDuration;
        if (mcc$local_carrotTicks > 0) mcc$local_carrotTicks = Math.max(0, mcc$local_carrotTicks - rand.nextInt(3));
        if (mcc$get$onGround(this)) {
            if (!wasOnGround) {
                setJumping(false);
                checkLandingDelay();
            }
            if (getRabbitType() == 99 && mcc$local_currentMoveTypeDuration == 0) {
                var target = getAttackTarget();
                if (target != null && getDistanceSq(target) < 16.0D) {
                    calculateRotationYaw(target.mcc$x(), target.mcc$z());
                    moveHelper.setMoveTo(target.mcc$x(), target.mcc$y(), target.mcc$z(), moveHelper.getSpeed());
                    startJumping();
                    wasOnGround = true;
                }
            }
            // a mod may have put its own jump helper in place
            if (jumpHelper instanceof RabbitJumpHelper hop) {
                if (!hop.getIsJumping()) {
                    if (moveHelper.isUpdating() && mcc$local_currentMoveTypeDuration == 0) {
                        var path = getNavigator().getPath();
                        double x = moveHelper.getX(), z = moveHelper.getZ();
                        if (path != null && path.getCurrentPathIndex() < path.getCurrentPathLength()) {
                            var next = path.getPosition(this);
                            x = next.x;
                            z = next.z;
                        }
                        calculateRotationYaw(x, z);
                        startJumping();
                    }
                } else if (!hop.canJump()) {
                    hop.setCanJump(true);
                }
            }
        }
        wasOnGround = mcc$get$onGround(this);
    }

    @Override
    public void spawnRunningParticles() {
        if (!mcc$hosted()) super.spawnRunningParticles();
    }

    private void calculateRotationYaw(double x, double z) {
        mcc$set$rotationYaw(this, (float) (legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.atan2(z - mcc$z(), x - mcc$x()) * 57.29577951308232D) - 90.0F);
    }

    private void checkLandingDelay() {
        mcc$local_currentMoveTypeDuration = moveHelper.getSpeed() < 2.2D ? 10 : 1;
        if (jumpHelper instanceof RabbitJumpHelper hop) hop.setCanJump(false);
    }

    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        if (!mcc$hosted()) return;
        if (mcc$jumpTicks != mcc$local_jumpDuration) {
            ++mcc$jumpTicks;
        } else if (mcc$local_jumpDuration != 0) {
            mcc$jumpTicks = 0;
            mcc$local_jumpDuration = 0;
            setJumping(false);
        }
    }

    @Override
    public boolean attackEntityAsMob(legacyconnector.v1_12_2.net.minecraft.entity.Entity target) {
        if (!mcc$hosted()) return super.attackEntityAsMob(target);
        if (getRabbitType() != 99) return target.attackEntityFrom(DamageSource.causeMobDamage(this), 3.0F);
        playSound(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_RABBIT_ATTACK, 1.0F, (rand.nextFloat() - rand.nextFloat()) * 0.2F + 1.0F);
        return target.attackEntityFrom(DamageSource.causeMobDamage(this), 8.0F);
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.SoundCategory getSoundCategory() {
        if (!mcc$hosted()) return super.getSoundCategory();
        return getRabbitType() == 99 ? legacyconnector.v1_12_2.net.minecraft.util.SoundCategory.HOSTILE : legacyconnector.v1_12_2.net.minecraft.util.SoundCategory.NEUTRAL;
    }

    /** The first rabbit of a group picks the fur, the others are its young. */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData onInitialSpawn(legacyconnector.v1_12_2.net.minecraft.world.DifficultyInstance difficulty,
            legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData livingdata) {
        livingdata = super.onInitialSpawn(difficulty, livingdata);
        if (!mcc$hosted()) return livingdata;
        int type = getRandomRabbitType();
        boolean young = false;
        if (livingdata instanceof RabbitTypeData group) {
            type = group.typeData;
            young = true;
        } else {
            livingdata = new RabbitTypeData(type);
        }
        setRabbitType(type);
        if (young) setGrowingAge(-24000);
        return livingdata;
    }

    private int getRandomRabbitType() {
        var biome = mcc$get$world(this).getBiome(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(this));
        int i = rand.nextInt(100);
        if (biome.isSnowyBiome()) return i < 80 ? 1 : 3;
        if (biome instanceof legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeDesert) return 4;
        return i < 50 ? 0 : i < 90 ? 5 : 2;
    }

    /** Crumbs of the carrot it nibbled at; it wants the next one in a while. */
    protected void createEatingParticles() {
        var carrots = (legacyconnector.v1_12_2.net.minecraft.block.BlockCrops) legacyconnector.v1_12_2.net.minecraft.init.Blocks.CARROTS;
        float width = mcc$get$width(this);
        mcc$get$world(this).spawnParticle(legacyconnector.v1_12_2.net.minecraft.util.EnumParticleTypes.BLOCK_DUST, mcc$x() + rand.nextFloat() * width * 2.0F - width,
                mcc$y() + 0.5D + rand.nextFloat() * mcc$get$height(this), mcc$z() + rand.nextFloat() * width * 2.0F - width, 0.0D, 0.0D, 0.0D,
                legacyconnector.v1_12_2.net.minecraft.block.Block.getStateId(carrots.withAge(carrots.getMaxAge())));
        mcc$set$carrotTicks(this, 40);
    }

    /** 1: a hop begins. */
    @Override
    public void handleStatusUpdate(byte id) {
        if (mcc$hosted() && id == 1) {
            createRunningParticles();
            mcc$local_jumpDuration = 10;
            mcc$jumpTicks = 0;
        } else {
            super.handleStatusUpdate(id);
        }
    }

    public static class RabbitTypeData implements legacyconnector.v1_12_2.net.minecraft.entity.IEntityLivingData {
        public int typeData;

        public RabbitTypeData(int type) {
            this.typeData = type;
        }
    }

    public class RabbitJumpHelper extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityJumpHelper {
        private final EntityRabbit rabbit;
        private boolean canJump;

        public RabbitJumpHelper(EntityRabbit rabbit) {
            super(rabbit);
            this.rabbit = rabbit;
        }

        public boolean getIsJumping() {
            return isJumping;
        }

        public boolean canJump() {
            return canJump;
        }

        public void setCanJump(boolean canJumpIn) {
            canJump = canJumpIn;
        }

        @Override
        public void doJump() {
            if (isJumping) {
                rabbit.startJumping();
                isJumping = false;
            }
        }
    }

    static class RabbitMoveHelper extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityMoveHelper {
        private final EntityRabbit rabbit;
        private double nextJumpSpeed;

        public RabbitMoveHelper(EntityRabbit rabbit) {
            super(rabbit);
            this.rabbit = rabbit;
        }

        /** It stands still between two hops. */
        @Override
        public void onUpdateMoveHelper() {
            if (mcc$get$onGround(rabbit) && !mcc$get$isJumping(rabbit) && !(rabbit.jumpHelper instanceof RabbitJumpHelper hop && hop.getIsJumping())) {
                rabbit.setMovementSpeed(0.0D);
            } else if (isUpdating()) {
                rabbit.setMovementSpeed(nextJumpSpeed);
            }
            super.onUpdateMoveHelper();
        }

        @Override
        public void setMoveTo(double x, double y, double z, double speedIn) {
            if (rabbit.isInWater()) speedIn = 1.5D;
            super.setMoveTo(x, y, z, speedIn);
            if (speedIn > 0.0D) nextJumpSpeed = speedIn;
        }
    }

    static class AIPanic extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIPanic {
        private final EntityRabbit rabbit;

        public AIPanic(EntityRabbit rabbit, double speedIn) {
            super(rabbit, speedIn);
            this.rabbit = rabbit;
        }

        @Override
        public void updateTask() {
            super.updateTask();
            rabbit.setMovementSpeed(speed);
        }
    }

    /** The killer bunny fears nobody. */
    static class AIAvoidEntity extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIAvoidEntity {
        private final EntityRabbit rabbit;

        public AIAvoidEntity(EntityRabbit rabbit, Class<?> type, float distance, double farSpeed, double nearSpeed) {
            super(rabbit, type, distance, farSpeed, nearSpeed);
            this.rabbit = rabbit;
        }

        @Override
        public boolean shouldExecute() {
            return rabbit.getRabbitType() != 99 && super.shouldExecute();
        }
    }

    static class AIEvilAttack extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIAttackMelee {
        public AIEvilAttack(EntityRabbit rabbit) {
            super(rabbit, 1.4D, true);
        }

        @Override
        protected double getAttackReachSqr(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target) {
            return 4.0F + mcc$get$width(target);
        }
    }

    /** Nibbles at ripe carrots: each visit takes one stage off, the last one the plant. */
    static class AIRaidFarm extends legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIMoveToBlock {
        private final EntityRabbit rabbit;
        private boolean wantsToRaid;
        private boolean canRaid;

        public AIRaidFarm(EntityRabbit rabbitIn) {
            super(rabbitIn, 0.699999988079071D, 16);
            this.rabbit = rabbitIn;
        }

        @Override
        public boolean shouldExecute() {
            if (runDelay <= 0) {
                if (!legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory.getMobGriefingEvent(mcc$get$world(rabbit), rabbit)) return false;
                canRaid = false;
                // 1.12.2 asks whether it is hungry and then overrules the answer
                wantsToRaid = true;
            }
            return super.shouldExecute();
        }

        @Override
        public boolean shouldContinueExecuting() {
            return canRaid && super.shouldContinueExecuting();
        }

        @Override
        public void updateTask() {
            super.updateTask();
            rabbit.getLookHelper().setLookPosition(destinationBlock.getX() + 0.5D, destinationBlock.getY() + 1, destinationBlock.getZ() + 0.5D, 10.0F,
                    rabbit.getVerticalFaceSpeed());
            if (!getIsAboveDestination()) return;
            World world = mcc$get$world(rabbit);
            var pos = destinationBlock.up();
            var state = world.getBlockState(pos);
            if (canRaid && state.getBlock() instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockCarrot) {
                int age = state.getValue(legacyconnector.v1_12_2.net.minecraft.block.BlockCrops.AGE);
                if (age == 0) {
                    world.setBlockState(pos, legacyconnector.v1_12_2.net.minecraft.init.Blocks.AIR.getDefaultState(), 2);
                    world.destroyBlock(pos, true);
                } else {
                    world.setBlockState(pos, state.withProperty(legacyconnector.v1_12_2.net.minecraft.block.BlockCrops.AGE, age - 1), 2);
                    world.playEvent(2001, pos, legacyconnector.v1_12_2.net.minecraft.block.Block.getStateId(state));
                }
                rabbit.createEatingParticles();
            }
            canRaid = false;
            runDelay = 10;
        }

        @Override
        protected boolean shouldMoveTo(World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
            if (world.getBlockState(pos).getBlock() != legacyconnector.v1_12_2.net.minecraft.init.Blocks.FARMLAND || !wantsToRaid || canRaid) return false;
            var state = world.getBlockState(pos.up());
            if (!(state.getBlock() instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockCarrot carrots) || !carrots.isMaxAge(state)) return false;
            canRaid = true;
            return true;
        }
    }
}
