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

/** 1.12.2 pig: saddles and riding (a view reads the modern pig). */
public class EntityPig extends EntityAnimal {
    /** What tempts a pig (a mod adds its own crops, reading it by reflection). */
    public static final java.util.Set<legacyconnector.v1_12_2.net.minecraft.item.Item> TEMPTATION_ITEMS = new java.util.HashSet<>(java.util.Arrays.asList(
            legacyconnector.v1_12_2.net.minecraft.init.Items.CARROT, legacyconnector.v1_12_2.net.minecraft.init.Items.POTATO, legacyconnector.v1_12_2.net.minecraft.init.Items.BEETROOT));

    public EntityPig(World world) {
        super(world);
        mcc$kindSize(0.9F, 0.9F);
    }

    protected EntityPig(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.animal.Pig mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.animal.Pig m ? m : null;
    }

    /** Phantom: the ticks since the rider boosted the pig with a carrot on a stick, and how many the boost lasts. */
    @Deprecated
    public int boostTime;
    private int mcc$local_boostTime;

    public static int mcc$get$boostTime(EntityPig e) {
        var m = e.mcc$self() == null ? null : ((org.kylebeep.legacyconnector.mixin.PigSteeringAccess) e.mcc$self()).legacyconnector$steering();
        return m != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.PIG_STEERING_BOOST_TIME.getInt(m) : e.mcc$local_boostTime;
    }

    public static void mcc$set$boostTime(EntityPig e, int v) {
        var m = e.mcc$self() == null ? null : ((org.kylebeep.legacyconnector.mixin.PigSteeringAccess) e.mcc$self()).legacyconnector$steering();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.PIG_STEERING_BOOST_TIME.set(m, v);
        else e.mcc$local_boostTime = v;
    }

    @Deprecated
    public int totalBoostTime;
    private int mcc$local_totalBoostTime;

    public static int mcc$get$totalBoostTime(EntityPig e) {
        var m = e.mcc$self() == null ? null : ((org.kylebeep.legacyconnector.mixin.PigSteeringAccess) e.mcc$self()).legacyconnector$steering();
        return m != null ? m.boostTimeTotal() : e.mcc$local_totalBoostTime;
    }

    public static void mcc$set$totalBoostTime(EntityPig e, int v) {
        var m = e.mcc$self() == null ? null : ((org.kylebeep.legacyconnector.mixin.PigSteeringAccess) e.mcc$self()).legacyconnector$steering();
        if (m != null) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.setPigBoostTotal(e.mcc$self(), v);
        else e.mcc$local_totalBoostTime = v;
    }

    private static final DataParameter<Boolean> SADDLED =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityPig.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BOOLEAN, net.minecraft.world.entity.animal.Pig.class, "DATA_SADDLE_ID");
    private static final DataParameter<Integer> BOOST_TIME =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityPig.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.animal.Pig.class, "DATA_BOOST_TIME");

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(SADDLED, false);
        dataManager.register(BOOST_TIME, 0);
    }

    @Override
    protected void initEntityAI() {
        tasks.addTask(0, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAISwimming(this));
        tasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIPanic(this, 1.25D));
        tasks.addTask(3, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIMate(this, 1.0D));
        tasks.addTask(4, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAITempt(this, 1.2D, legacyconnector.v1_12_2.net.minecraft.init.Items.CARROT_ON_A_STICK, false));
        tasks.addTask(4, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAITempt(this, 1.2D, false, TEMPTATION_ITEMS));
        tasks.addTask(5, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIFollowParent(this, 1.1D));
        tasks.addTask(6, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWanderAvoidWater(this, 1.0D));
        tasks.addTask(7, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest(this, EntityPlayer.class, 6.0F));
        tasks.addTask(8, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAILookIdle(this));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(10.0D);
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.25D);
    }

    public boolean getSaddled() {
        var m = mcc$self();
        return m != null ? m.isSaddled() : Boolean.TRUE.equals(dataManager.get(SADDLED));
    }

    public void setSaddled(boolean saddled) {
        var m = mcc$self();
        if (m != null) {
            if (saddled != m.isSaddled()) org.kylebeep.legacyconnector.v1_7_10.entity.ModernAccess.setSaddled(m, saddled);
            return;
        }
        dataManager.set(SADDLED, saddled);
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$self() == null || !mcc$ownTag(tag)) tag.setBoolean("Saddle", getSaddled());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$self() == null || !mcc$ownTag(tag)) setSaddled(tag.getBoolean("Saddle"));
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return legacy(SoundEvents.PIG_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(SoundEvents.PIG_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(SoundEvents.PIG_DEATH);
    }

    @Override
    public boolean isBreedingItem(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        if (!mcc$hosted()) return super.isBreedingItem(stack);
        return TEMPTATION_ITEMS.contains(stack.getItem());
    }

    @Override
    public EntityPig createChild(legacyconnector.v1_12_2.net.minecraft.entity.EntityAgeable ageable) {
        return new EntityPig(mcc$get$world(this));
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/pig");
    }

    @Override
    protected void playStepSound(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.Block block) {
        playSound(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_PIG_STEP, 0.15F, 1.0F);
    }

    private boolean boosting;

    /** A carrot on a stick spurs the pig for 7 to 49 seconds; false while it still runs. */
    public boolean boost() {
        var m = mcc$self();
        if (m != null) return m.boost();
        if (boosting) return false;
        boosting = true;
        mcc$set$boostTime(this, 0);
        mcc$set$totalBoostTime(this, getRNG().nextInt(841) + 140);
        getDataManager().set(BOOST_TIME, mcc$get$totalBoostTime(this));
        return true;
    }

    @Override
    public void notifyDataManagerChange(DataParameter<?> key) {
        if (mcc$hosted() && BOOST_TIME.equals(key) && mcc$get$world(this).isRemote) {
            boosting = true;
            mcc$set$boostTime(this, 0);
            mcc$set$totalBoostTime(this, dataManager.get(BOOST_TIME));
        }
        super.notifyDataManagerChange(key);
    }

    /** Whoever sits on it; it goes where they look only with a carrot on a stick in one of their hands. */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.entity.Entity getControllingPassenger() {
        if (!mcc$hosted()) return super.getControllingPassenger();
        var riders = getPassengers();
        return riders.isEmpty() ? null : riders.get(0);
    }

    @Override
    public boolean canBeSteered() {
        return getControllingPassenger() instanceof EntityPlayer player
                && (player.getHeldItemMainhand().getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.CARROT_ON_A_STICK || player.getHeldItemOffhand().getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.CARROT_ON_A_STICK);
    }

    @Override
    protected boolean processInteract(EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        if (super.processInteract(player, hand)) return true;
        if (!mcc$hosted()) return false;
        var stack = player.getHeldItem(hand);
        if (stack.getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.NAME_TAG) {
            stack.interactWithEntity(player, this, hand);
            return true;
        }
        if (getSaddled() && !isBeingRidden()) {
            if (!mcc$get$world(this).isRemote) player.startRiding(this);
            return true;
        }
        if (stack.getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.SADDLE) {
            stack.interactWithEntity(player, this, hand);
            return true;
        }
        return false;
    }

    @Override
    public void onDeath(DamageSource cause) {
        super.onDeath(cause);
        if (mcc$hosted() && !mcc$get$world(this).isRemote && getSaddled()) dropItem(legacyconnector.v1_12_2.net.minecraft.init.Items.SADDLE, 1);
    }

    /** Lightning makes a pig zombie with a golden sword of it. */
    @Override
    public void onStruckByLightning(legacyconnector.v1_12_2.net.minecraft.entity.effect.EntityLightningBolt bolt) {
        if (!mcc$hosted()) {
            super.onStruckByLightning(bolt);
            return;
        }
        World world = mcc$get$world(this);
        if (world.isRemote || mcc$get$isDead(this)) return;
        var zombie = new legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityPigZombie(world);
        zombie.setItemStackToSlot(legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.MAINHAND,
                new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.GOLDEN_SWORD));
        zombie.setLocationAndAngles(mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), mcc$get$rotationYaw(this), mcc$get$rotationPitch(this));
        zombie.setNoAI(isAIDisabled());
        if (hasCustomName()) {
            zombie.setCustomNameTag(getCustomNameTag());
            zombie.setAlwaysRenderNameTag(getAlwaysRenderNameTag());
        }
        world.spawnEntity(zombie);
        setDead();
    }

    /** Steered, it always goes forward where its rider looks, faster while spurred. */
    @Override
    public void travel(float strafe, float vertical, float forward) {
        if (!mcc$hosted()) {
            super.travel(strafe, vertical, forward);
            return;
        }
        var riders = getPassengers();
        var rider = riders.isEmpty() ? null : riders.get(0);
        if (rider == null || !canBeSteered()) {
            mcc$set$stepHeight(this, 0.5F);
            mcc$set$jumpMovementFactor(this, 0.02F);
            super.travel(strafe, vertical, forward);
            return;
        }
        float yaw = mcc$get$rotationYaw(rider);
        mcc$set$rotationYaw(this, yaw);
        mcc$set$prevRotationYaw(this, yaw);
        mcc$set$rotationPitch(this, mcc$get$rotationPitch(rider) * 0.5F);
        setRotation(mcc$get$rotationYaw(this), mcc$get$rotationPitch(this));
        mcc$set$renderYawOffset(this, mcc$get$rotationYaw(this));
        mcc$set$rotationYawHead(this, mcc$get$rotationYaw(this));
        mcc$set$stepHeight(this, 1.0F);
        mcc$set$jumpMovementFactor(this, getAIMoveSpeed() * 0.1F);
        if (boosting) {
            int time = mcc$get$boostTime(this);
            mcc$set$boostTime(this, time + 1);
            if (time > mcc$get$totalBoostTime(this)) boosting = false;
        }
        if (canPassengerSteer()) {
            float speed = (float) getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).getAttributeValue() * 0.225F;
            if (boosting) {
                speed += speed * 1.15F * legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sin((float) mcc$get$boostTime(this) / (float) mcc$get$totalBoostTime(this) * (float) Math.PI);
            }
            setAIMoveSpeed(speed);
            super.travel(0.0F, 0.0F, 1.0F);
        } else {
            mcc$set$motionX(this, 0.0D);
            mcc$set$motionY(this, 0.0D);
            mcc$set$motionZ(this, 0.0D);
        }
        mcc$set$prevLimbSwingAmount(this, mcc$get$limbSwingAmount(this));
        double dx = mcc$get$posX(this) - mcc$get$prevPosX(this);
        double dz = mcc$get$posZ(this) - mcc$get$prevPosZ(this);
        float moved = Math.min(1.0F, legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sqrt(dx * dx + dz * dz) * 4.0F);
        mcc$set$limbSwingAmount(this, mcc$get$limbSwingAmount(this) + (moved - mcc$get$limbSwingAmount(this)) * 0.4F);
        mcc$set$limbSwing(this, mcc$get$limbSwing(this) + mcc$get$limbSwingAmount(this));
    }
}
