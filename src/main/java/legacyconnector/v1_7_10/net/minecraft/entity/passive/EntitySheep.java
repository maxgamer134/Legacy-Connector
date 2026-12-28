package legacyconnector.v1_7_10.net.minecraft.entity.passive;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityAgeable;
import legacyconnector.v1_7_10.net.minecraft.entity.IEntityLivingData;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIEatGrass;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.CraftingManager;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/** 1.7.10 sheep state: fleece colour (low four bits) and the sheared flag (bit 16) in watcher slot 16. */
public class EntitySheep extends EntityAnimal implements legacyconnector.v1_7_10.net.minecraftforge.common.IShearable {
    public static final float[][] fleeceColorTable = {{1.0F, 1.0F, 1.0F}, {0.85F, 0.5F, 0.2F}, {0.7F, 0.3F, 0.85F}, {0.4F, 0.6F, 0.85F}, {0.9F, 0.9F, 0.2F},
            {0.5F, 0.8F, 0.1F}, {0.95F, 0.5F, 0.65F}, {0.3F, 0.3F, 0.3F}, {0.6F, 0.6F, 0.6F}, {0.3F, 0.5F, 0.6F}, {0.5F, 0.25F, 0.7F}, {0.2F, 0.3F, 0.7F},
            {0.4F, 0.3F, 0.2F}, {0.4F, 0.5F, 0.2F}, {0.6F, 0.2F, 0.2F}, {0.1F, 0.1F, 0.1F}};

    /** Ticks left of the grazing animation; the client counts its own down. */
    private int sheepTimer;
    private EntityAIEatGrass entityAIEatGrass;

    /** View of a modern vanilla mob (mods test and cast vanilla mobs against this class). */
    public EntitySheep(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    public EntitySheep(World world) {
        super(world);
        mcc$kindSize(0.9F, 1.3F);
        mcc$avoidWater();
        mcc$vanillaTasks();
    }

    /** The AI of the 1.7.10 constructor: mods' subclasses inherit it (and some look the tasks up to replace them). */
    private void mcc$vanillaTasks() {
        tasks.addTask(0, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAISwimming(this));
        tasks.addTask(1, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIPanic(this, 1.25D));
        tasks.addTask(2, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIMate(this, 1.0D));
        tasks.addTask(3, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAITempt(this, 1.1D, legacyconnector.v1_7_10.net.minecraft.init.Items.wheat, false));
        tasks.addTask(5, entityAIEatGrass = new EntityAIEatGrass(this));
        tasks.addTask(4, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIFollowParent(this, 1.1D));
        tasks.addTask(6, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIWander(this, 1.0D));
        tasks.addTask(7, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIWatchClosest(this, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class, 6.0F));
        tasks.addTask(8, new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAILookIdle(this));
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.maxHealth).setBaseValue(8.0D);
        getEntityAttribute(legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.movementSpeed).setBaseValue(0.23000000417232513D);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataWatcher.addObject(16, (byte) 0);
    }

    public int getFleeceColor() {
        if (mcc$entity instanceof net.minecraft.world.entity.animal.sheep.Sheep s && !mcc$hosted()) return s.getColor().getId();
        return dataWatcher.getWatchableObjectByte(16) & 15;
    }

    public void setFleeceColor(int color) {
        if (mcc$entity instanceof net.minecraft.world.entity.animal.sheep.Sheep s && !mcc$hosted()) {
            s.setColor(net.minecraft.world.item.DyeColor.byId(color & 15));
            return;
        }
        byte flags = dataWatcher.getWatchableObjectByte(16);
        dataWatcher.updateObject(16, (byte) (flags & 240 | color & 15));
    }

    public boolean getSheared() {
        if (mcc$entity instanceof net.minecraft.world.entity.animal.sheep.Sheep s && !mcc$hosted()) return s.isSheared();
        return (dataWatcher.getWatchableObjectByte(16) & 16) != 0;
    }

    public void setSheared(boolean sheared) {
        if (mcc$entity instanceof net.minecraft.world.entity.animal.sheep.Sheep s && !mcc$hosted()) {
            s.setSheared(sheared);
            return;
        }
        byte flags = dataWatcher.getWatchableObjectByte(16);
        dataWatcher.updateObject(16, (byte) (sheared ? flags | 16 : flags & -17));
    }

    /** Grazing: the fleece grows back, a lamb grows a little. */
    @Override
    public void eatGrassBonus() {
        if (mcc$entity instanceof net.minecraft.world.entity.animal.sheep.Sheep s && !mcc$hosted()) {
            s.ate();
            return;
        }
        setSheared(false);
        if (isChild()) addGrowth(60);
    }

    /** The colour of a newly spawned sheep: mostly white, a few dark, and rare pink or brown. */
    public static int getRandomSheepColor(Random random) {
        int roll = random.nextInt(100);
        return roll < 5 ? 15 : roll < 10 ? 7 : roll < 15 ? 8 : roll < 18 ? 12 : random.nextInt(500) == 0 ? 6 : 0;
    }

    /** 1.7.10's name of {@link #getRandomSheepColor}. */
    public static int getRandomFleeceColor(Random random) {
        return getRandomSheepColor(random);
    }

    @Override
    public EntityAgeable createChild(EntityAgeable mate) {
        EntitySheep child = new EntitySheep(worldObj());
        child.setFleeceColor(mate instanceof EntitySheep other ? mcc$mixedColor(other) : getFleeceColor());
        return child;
    }

    /** What the parents' two dyes make in the crafting grid, or else the colour of one of them. */
    private int mcc$mixedColor(EntitySheep other) {
        int own = 15 - getFleeceColor(), others = 15 - other.getFleeceColor();
        InventoryCrafting grid = new InventoryCrafting(new Container() {
            @Override
            public boolean canInteractWith(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
                return false;
            }

            @Override
            public void onCraftMatrixChanged(legacyconnector.v1_7_10.net.minecraft.inventory.IInventory inventory) {}
        }, 2, 1);
        grid.setInventorySlotContents(0, new ItemStack(Items.dye, 1, own));
        grid.setInventorySlotContents(1, new ItemStack(Items.dye, 1, others));
        ItemStack mixed = CraftingManager.getInstance().findMatchingRecipe(grid, other.worldObj());
        if (mixed != null && mixed.getItem() == Items.dye) return 15 - mixed.getItemDamage();
        return 15 - (worldObj().rand.nextBoolean() ? own : others);
    }

    @Override
    public int getTalkInterval() {
        return 120;
    }

    private World worldObj() {
        return mcc$world();
    }

    /** 1.7.10: the task AI (mods' subclasses inherit it: their walking speed follows the move helper). */
    @Override
    public boolean isAIEnabled() {
        return true;
    }

    /** How far the head is lowered while eating grass (0 up .. 1 down), for the sheep model. */
    public float getHeadRotationPointY(float partialTicks) {
        if (mcc$entity instanceof net.minecraft.world.entity.animal.sheep.Sheep s && !mcc$hosted()) return s.getHeadEatPositionScale(partialTicks);
        if (sheepTimer <= 0) return 0.0F;
        if (sheepTimer >= 4 && sheepTimer <= 36) return 1.0F;
        return sheepTimer < 4 ? (sheepTimer - partialTicks) / 4.0F : -(sheepTimer - 40 - partialTicks) / 4.0F;
    }

    /** The head's pitch (radians), nodding while eating grass. */
    public float getHeadRotationAngleX(float partialTicks) {
        if (mcc$entity instanceof net.minecraft.world.entity.animal.sheep.Sheep s && !mcc$hosted()) return s.getHeadEatAngleScale(partialTicks);
        if (sheepTimer > 4 && sheepTimer <= 36) return 0.62831855F + 0.2199115F * MathHelper.sin((sheepTimer - 4 - partialTicks) / 32.0F * 28.7F);
        if (sheepTimer > 0) return 0.62831855F;
        return legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$rotationPitch(this) / (180.0F / (float) Math.PI);
    }

    /** Forge: a fleeced adult sheep can be sheared. */
    @Override
    public boolean isShearable(legacyconnector.v1_7_10.net.minecraft.item.ItemStack item, legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y,
            int z) {
        if (mcc$entity instanceof net.minecraft.world.entity.animal.sheep.Sheep s && !mcc$hosted()) return s.readyForShearing();
        return !getSheared() && !isChild();
    }

    /** Forge: shearing drops 1-3 wool of the fleece colour (the modern sheep drops its own). */
    @Override
    public java.util.ArrayList<legacyconnector.v1_7_10.net.minecraft.item.ItemStack> onSheared(legacyconnector.v1_7_10.net.minecraft.item.ItemStack item,
            legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z, int fortune) {
        java.util.ArrayList<legacyconnector.v1_7_10.net.minecraft.item.ItemStack> drops = new java.util.ArrayList<>();
        if (mcc$entity instanceof net.minecraft.world.entity.animal.sheep.Sheep s && !mcc$hosted()) {
            s.shear(net.minecraft.sounds.SoundSource.PLAYERS);
            return drops;
        }
        setSheared(true);
        int n = 1 + rand.nextInt(3);
        drops.add(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Blocks.wool, n, getFleeceColor()));
        playSound("mob.sheep.shear", 1.0F, 1.0F);
        return drops;
    }

    @Override
    public void writeEntityToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$keepsOwn(tag)) return;
        tag.setBoolean("Sheared", getSheared());
        tag.setByte("Color", (byte) getFleeceColor());
    }

    @Override
    public void readEntityFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$keepsOwn(tag, "Color")) return;
        setSheared(tag.getBoolean("Sheared"));
        setFleeceColor(tag.getByte("Color"));
    }

    /** A colour by chance for one that spawns (1.5.2 and older: in initCreature, whose place a mod's own method took). */
    @Override
    public IEntityLivingData onSpawnWithEgg(IEntityLivingData data) {
        data = super.onSpawnWithEgg(data);
        if (mcc$hosted() && !legacyconnector.v1_6_4.net.minecraft.util.Ids.before16(getClass())) setFleeceColor(getRandomSheepColor(worldObj().rand));
        return data;
    }

    @Override
    public void initCreature() {
        if (mcc$hosted() && legacyconnector.v1_6_4.net.minecraft.util.Ids.before16(getClass())) setFleeceColor(getRandomSheepColor(worldObj().rand));
    }

    @Override
    protected void updateAITasks() {
        if (entityAIEatGrass != null) sheepTimer = entityAIEatGrass.getEatingGrassTimer();
        super.updateAITasks();
    }

    @Override
    public void onLivingUpdate() {
        if (mcc$hosted() && worldObj().isRemote) sheepTimer = Math.max(0, sheepTimer - 1);
        super.onLivingUpdate();
    }

    @Override
    public void handleHealthUpdate(byte state) {
        if (state == 10 && mcc$hosted()) sheepTimer = 40;
        else super.handleHealthUpdate(state);
    }

    @Override
    protected Item getDropItem() {
        return Item.getItemFromBlock(Blocks.wool);
    }

    /** One wool of its colour, unless it is shorn. */
    @Override
    protected void dropFewItems(boolean recentlyHit, int looting) {
        if (!getSheared()) entityDropItem(new ItemStack(Item.getItemFromBlock(Blocks.wool), 1, getFleeceColor()), 0.0F);
    }

    @Override
    protected String getLivingSound() {
        return "mob.sheep.say";
    }

    @Override
    protected String getHurtSound() {
        return "mob.sheep.say";
    }

    @Override
    protected String getDeathSound() {
        return "mob.sheep.say";
    }

    @Override
    protected void playStepSound(int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.block.Block block) {
        playSound("mob.sheep.step", 0.15F, 1.0F);
    }

    @Override
    public boolean mcc$answers(String method) {
        return method.equals("playStepSound") || super.mcc$answers(method);
    }
}
