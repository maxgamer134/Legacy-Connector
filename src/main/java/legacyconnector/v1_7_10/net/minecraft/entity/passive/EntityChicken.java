package legacyconnector.v1_7_10.net.minecraft.entity.passive;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityAgeable;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemSeeds;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** 1.7.10 chicken: lays an egg every five to ten minutes. */
public class EntityChicken extends EntityAnimal {
    public float field_70886_e;
    public float destPos;
    public float field_70884_g;
    public float field_70888_h;
    public float field_70889_i = 1.0F;
    public int timeUntilNextEgg;
    private boolean mcc$jockey;

    /** MCP {@code func_152117_i}: sets the chicken-jockey flag. */
    public void func_152117_i(boolean jockey) {
        this.mcc$jockey = jockey;
        if (mcc$entity instanceof net.minecraft.world.entity.animal.chicken.Chicken c && !mcc$hosted()) c.setChickenJockey(jockey);
    }

    public boolean func_152116_bZ() {
        return mcc$entity instanceof net.minecraft.world.entity.animal.chicken.Chicken c && !mcc$hosted() ? c.isChickenJockey() : mcc$jockey;
    }

    /** View of a modern vanilla mob (mods test and cast vanilla mobs against this class). */
    public EntityChicken(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    public EntityChicken(World world) {
        super(world);
        mcc$kindSize(0.3F, 0.7F);
        this.timeUntilNextEgg = getRNG().nextInt(6000) + 6000;
        mcc$vanillaTasks();
    }

    /** The AI of the 1.7.10 constructor: mods' subclasses inherit it (and some look the tasks up to replace them). */
    private void mcc$vanillaTasks() {
        tasks.addTask(0, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAISwimming(this));
        tasks.addTask(1, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIPanic(this, 1.4D));
        tasks.addTask(2, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIMate(this, 1.0D));
        tasks.addTask(3, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAITempt(this, 1.0D, legacyconnector.v1_7_10.net.minecraft.init.Items.wheat_seeds, false));
        tasks.addTask(4, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIFollowParent(this, 1.1D));
        tasks.addTask(5, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIWander(this, 1.0D));
        tasks.addTask(6, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIWatchClosest(this, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class, 6.0F));
        tasks.addTask(7, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAILookIdle(this));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.maxHealth).setBaseValue(4.0D);
        getEntityAttribute(legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.movementSpeed).setBaseValue(0.25D);
    }

    @Override
    public EntityAgeable createChild(EntityAgeable mate) {
        return new EntityChicken(mcc$world());
    }

    /** 1.7.10: the task AI (mods' subclasses inherit it: their walking speed follows the move helper). */
    @Override
    public boolean isAIEnabled() {
        return true;
    }

    /** 1.7.10: only the mount of a chicken jockey, once it has lost its rider. */
    @Override
    protected boolean canDespawn() {
        return func_152116_bZ() && mcc$get$riddenByEntity(this) == null;
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        mcc$jockey = tag.getBoolean("IsChickenJockey");
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setBoolean("IsChickenJockey", mcc$jockey);
    }

    /** Beats its wings, sinks slowly, and lays an egg when the time has come. */
    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        if (!mcc$hosted()) return;
        field_70888_h = field_70886_e;
        field_70884_g = destPos;
        boolean onGround = mcc$get$onGround(this);
        destPos = MathHelper.clamp_float((float) (destPos + (onGround ? -1 : 4) * 0.3D), 0.0F, 1.0F);
        if (!onGround && field_70889_i < 1.0F) field_70889_i = 1.0F;
        field_70889_i = (float) (field_70889_i * 0.9D);
        if (!onGround && mcc$get$motionY(this) < 0.0D) mcc$set$motionY(this, mcc$get$motionY(this) * 0.6D);
        field_70886_e += field_70889_i * 2.0F;
        if (!mcc$world().isRemote && !isChild() && !func_152116_bZ() && --timeUntilNextEgg <= 0) {
            playSound("mob.chicken.plop", 1.0F, (rand.nextFloat() - rand.nextFloat()) * 0.2F + 1.0F);
            dropItem(Items.egg, 1);
            timeUntilNextEgg = rand.nextInt(6000) + 6000;
        }
    }

    @Override
    protected void fall(float distance) {
        if (!mcc$hosted()) super.fall(distance);
    }

    /** A rider sits a little behind the middle and turns with it (1.7, which had the chicken jockeys). */
    @Override
    public void updateRiderPosition() {
        super.updateRiderPosition();
        Entity rider = mcc$get$riddenByEntity(this);
        if (!mcc$hosted() || rider == null || legacyconnector.v1_6_4.net.minecraft.util.Ids.idEraClass(getClass())) return;
        float yaw = mcc$get$renderYawOffset(this) * (float) Math.PI / 180.0F;
        rider.setPosition(mcc$get$posX(this) + 0.1F * MathHelper.sin(yaw), mcc$get$posY(this) + mcc$get$height(this) * 0.5F + rider.getYOffset(),
                mcc$get$posZ(this) - 0.1F * MathHelper.cos(yaw));
        if (rider instanceof EntityLivingBase living) EntityLivingBase.mcc$set$renderYawOffset(living, mcc$get$renderYawOffset(this));
    }

    @Override
    protected int getExperiencePoints(EntityPlayer player) {
        return func_152116_bZ() ? 10 : super.getExperiencePoints(player);
    }

    @Override
    public boolean isBreedingItem(ItemStack stack) {
        return mcc$hosted() ? stack != null && stack.getItem() instanceof ItemSeeds : super.isBreedingItem(stack);
    }

    @Override
    protected Item getDropItem() {
        return Items.feather;
    }

    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        int feathers = rand.nextInt(3) + rand.nextInt(1 + looting);
        for (int i = 0; i < feathers; i++) dropItem(Items.feather, 1);
        dropItem(isBurning() ? Items.cooked_chicken : Items.chicken, 1);
    }

    @Override
    protected String getLivingSound() {
        return "mob.chicken.say";
    }

    @Override
    protected String getHurtSound() {
        return "mob.chicken.hurt";
    }

    @Override
    protected String getDeathSound() {
        return "mob.chicken.hurt";
    }

    @Override
    protected void playStepSound(int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.block.Block block) {
        playSound("mob.chicken.step", 0.15F, 1.0F);
    }

    @Override
    public boolean mcc$answers(String method) {
        return method.equals("playStepSound") || method.equals("updateRiderPosition") && !legacyconnector.v1_6_4.net.minecraft.util.Ids.idEraClass(getClass()) || super.mcc$answers(method);
    }
}
