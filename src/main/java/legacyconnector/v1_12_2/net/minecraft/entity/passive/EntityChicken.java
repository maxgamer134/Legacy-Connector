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

/** 1.12.2 chicken (lays eggs, falls slowly; a view is the modern chicken). */
public class EntityChicken extends EntityAnimal {
    public EntityChicken(World world) {
        super(world);
        mcc$kindSize(0.4F, 0.7F);
        timeUntilNextEgg = rand.nextInt(6000) + 6000;
        setPathPriority(legacyconnector.v1_12_2.net.minecraft.pathfinding.PathNodeType.WATER, 0.0F);
    }

    protected EntityChicken(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    protected net.minecraft.world.entity.animal.chicken.Chicken mcc$self() {
        return mcc$entity instanceof net.minecraft.world.entity.animal.chicken.Chicken m ? m : null;
    }

    public float wingRotation;
    public float destPos;
    public float oFlapSpeed;
    public float oFlap;
    public float wingRotDelta = 1.0F;
    public int timeUntilNextEgg;
    public boolean chickenJockey;

    @Override
    protected void initEntityAI() {
        tasks.addTask(0, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAISwimming(this));
        tasks.addTask(1, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIPanic(this, 1.4D));
        tasks.addTask(2, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIMate(this, 1.0D));
        tasks.addTask(3, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAITempt(this, 1.0D, false, TEMPTATION_ITEMS));
        tasks.addTask(4, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIFollowParent(this, 1.1D));
        tasks.addTask(5, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWanderAvoidWater(this, 1.0D));
        tasks.addTask(6, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIWatchClosest(this, EntityPlayer.class, 6.0F));
        tasks.addTask(7, new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAILookIdle(this));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(4.0D);
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.25D);
    }

    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        if (!mcc$hosted() || mcc$entity == null) return;
        boolean ground = mcc$get$onGround(this);
        oFlap = wingRotation;
        oFlapSpeed = destPos;
        destPos = (float) (destPos + (ground ? -1 : 4) * 0.3D);
        destPos = Math.max(0.0F, Math.min(1.0F, destPos));
        if (!ground && wingRotDelta < 1.0F) wingRotDelta = 1.0F;
        wingRotDelta = (float) (wingRotDelta * 0.9D);
        // it flutters down
        if (!ground && mcc$get$motionY(this) < 0.0D) mcc$set$motionY(this, mcc$get$motionY(this) * 0.6D);
        wingRotation += wingRotDelta * 2.0F;
        if (!mcc$entity.level().isClientSide() && !isChild() && !isChickenJockey() && --timeUntilNextEgg <= 0) {
            playSound(legacy(SoundEvents.CHICKEN_EGG), 1.0F, (rand.nextFloat() - rand.nextFloat()) * 0.2F + 1.0F);
            dropItem(legacyconnector.v1_12_2.net.minecraft.init.Items.EGG, 1);
            timeUntilNextEgg = rand.nextInt(6000) + 6000;
        }
    }

    @Override
    public void fall(float distance, float damageMultiplier) {
        if (!mcc$hosted()) super.fall(distance, damageMultiplier);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        chickenJockey = tag.getBoolean("IsChickenJockey");
        if (tag.hasKey("EggLayTime")) timeUntilNextEgg = tag.getInteger("EggLayTime");
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setBoolean("IsChickenJockey", chickenJockey);
        tag.setInteger("EggLayTime", timeUntilNextEgg);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return legacy(SoundEvents.CHICKEN_AMBIENT);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return legacy(SoundEvents.CHICKEN_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return legacy(SoundEvents.CHICKEN_DEATH);
    }

    @Override
    public boolean isBreedingItem(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        if (!mcc$hosted()) return super.isBreedingItem(stack);
        return TEMPTATION_ITEMS.contains(stack.getItem());
    }

    @Override
    public EntityChicken createChild(legacyconnector.v1_12_2.net.minecraft.entity.EntityAgeable ageable) {
        return new EntityChicken(mcc$get$world(this));
    }

    @Override
    protected ResourceLocation getLootTable() {
        return new ResourceLocation("minecraft", "entities/chicken");
    }

    /** What tempts a chicken (a mod adds its own seeds). */
    public static final java.util.Set<legacyconnector.v1_12_2.net.minecraft.item.Item> TEMPTATION_ITEMS = new java.util.HashSet<>(java.util.Arrays.asList(
            legacyconnector.v1_12_2.net.minecraft.init.Items.WHEAT_SEEDS, legacyconnector.v1_12_2.net.minecraft.init.Items.MELON_SEEDS,
            legacyconnector.v1_12_2.net.minecraft.init.Items.PUMPKIN_SEEDS, legacyconnector.v1_12_2.net.minecraft.init.Items.BEETROOT_SEEDS));

    /** Makes the chicken a jockey (spawned under a baby zombie's seat: it never despawns). */
    public void setChickenJockey(boolean jockey) {
        this.chickenJockey = jockey;
        var m = mcc$self();
        if (m != null) m.setChickenJockey(jockey);
    }

    /** The hosted legacy flag, or the backing vanilla chicken's live flag for a vanilla view. */
    public boolean isChickenJockey() {
        var m = mcc$self();
        return m == null ? chickenJockey : m.isChickenJockey();
    }

    /** 1.12.2: only the mount of a chicken jockey, once it has lost its rider. */
    @Override
    protected boolean canDespawn() {
        return isChickenJockey() && !isBeingRidden();
    }

    @Override
    protected void playStepSound(legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.block.Block block) {
        playSound(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_CHICKEN_STEP, 0.15F, 1.0F);
    }

    @Override
    public float getEyeHeight() {
        return mcc$get$height(this);
    }

    /** Ten for the mount of a chicken jockey. */
    @Override
    protected int getExperiencePoints(EntityPlayer player) {
        return isChickenJockey() ? 10 : super.getExperiencePoints(player);
    }

    /** The rider sits a little behind the middle and turns with the chicken's body. */
    @Override
    public void updatePassenger(legacyconnector.v1_12_2.net.minecraft.entity.Entity passenger) {
        super.updatePassenger(passenger);
        if (!mcc$hosted() || passenger == null) return;
        float yaw = mcc$get$renderYawOffset(this) * 0.017453292F;
        float sin = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.sin(yaw);
        float cos = legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.cos(yaw);
        passenger.setPosition(mcc$get$posX(this) + 0.1F * sin, mcc$get$posY(this) + mcc$get$height(this) * 0.5F + passenger.getYOffset(), mcc$get$posZ(this) - 0.1F * cos);
        if (passenger instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living) mcc$set$renderYawOffset(living, mcc$get$renderYawOffset(this));
    }
}
