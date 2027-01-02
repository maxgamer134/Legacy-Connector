package legacyconnector.v1_7_10.net.minecraft.entity.passive;

import legacyconnector.v1_7_10.net.minecraft.entity.EntityAgeable;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** 1.7.10 cow (and the base of mods' cattle). */
public class EntityCow extends EntityAnimal {
    /** View of a modern vanilla mob (mods test and cast vanilla mobs against this class). */
    public EntityCow(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    public EntityCow(World world) {
        super(world);
        mcc$kindSize(0.9F, 1.3F);
        mcc$avoidWater();
        mcc$vanillaTasks();
    }

    /** The AI of the 1.7.10 constructor: mods' subclasses inherit it (and some look the tasks up to replace them). */
    private void mcc$vanillaTasks() {
        tasks.addTask(0, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAISwimming(this));
        tasks.addTask(1, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIPanic(this, 2.0D));
        tasks.addTask(2, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIMate(this, 1.0D));
        tasks.addTask(3, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAITempt(this, 1.25D, legacyconnector.v1_7_10.net.minecraft.init.Items.wheat, false));
        tasks.addTask(4, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIFollowParent(this, 1.25D));
        tasks.addTask(5, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIWander(this, 1.0D));
        tasks.addTask(6, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIWatchClosest(this, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class, 6.0F));
        tasks.addTask(7, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAILookIdle(this));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.maxHealth).setBaseValue(10.0D);
        getEntityAttribute(legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.movementSpeed).setBaseValue(0.20000000298023224D);
    }

    @Override
    public EntityCow createChild(EntityAgeable mate) {
        return new EntityCow(mcc$world());
    }

    /** 1.7.10: the task AI (mods' subclasses inherit it: their walking speed follows the move helper). */
    @Override
    public boolean isAIEnabled() {
        return true;
    }

    /** An empty bucket is filled with milk (not a creative player's). */
    @Override
    protected boolean interact(EntityPlayer player) {
        if (!mcc$hosted()) return super.interact(player);
        ItemStack held = player.inventory.getCurrentItem();
        if (held == null || held.getItem() != Items.bucket
                || legacyconnector.v1_7_10.net.minecraft.entity.player.PlayerCapabilities.mcc$get$isCreativeMode(player.capabilities)) return super.interact(player);
        int count = ItemStack.mcc$get$stackSize(held);
        ItemStack.mcc$set$stackSize(held, count - 1);
        if (count == 1) mcc$setHeld(player, new ItemStack(Items.milk_bucket));
        else if (!player.inventory.addItemStackToInventory(new ItemStack(Items.milk_bucket))) player.dropPlayerItemWithRandomChoice(new ItemStack(Items.milk_bucket, 1, 0), false);
        return true;
    }

    @Override
    protected Item getDropItem() {
        return Items.leather;
    }

    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        int hides = rand.nextInt(3) + rand.nextInt(1 + looting);
        for (int i = 0; i < hides; i++) dropItem(Items.leather, 1);
        int meat = rand.nextInt(3) + 1 + rand.nextInt(1 + looting);
        for (int i = 0; i < meat; i++) dropItem(isBurning() ? Items.cooked_beef : Items.beef, 1);
    }

    @Override
    protected String getLivingSound() {
        return "mob.cow.say";
    }

    @Override
    protected String getHurtSound() {
        return "mob.cow.hurt";
    }

    @Override
    protected String getDeathSound() {
        return "mob.cow.hurt";
    }

    @Override
    protected float getSoundVolume() {
        return 0.4F;
    }

    @Override
    protected void playStepSound(int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.block.Block block) {
        playSound("mob.cow.step", 0.15F, 1.0F);
    }

    @Override
    public boolean mcc$answers(String method) {
        return method.equals("playStepSound") || super.mcc$answers(method);
    }
}
