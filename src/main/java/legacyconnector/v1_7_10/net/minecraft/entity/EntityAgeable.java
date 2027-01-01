package legacyconnector.v1_7_10.net.minecraft.entity;

import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.PlayerCapabilities;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.entity.LivingEntity;

/** 1.7.10 EntityAgeable: growing age (negative = child) in watcher slot 12. */
public abstract class EntityAgeable extends EntityCreature {
    public EntityAgeable(World world) {
        super(world);
    }

    protected EntityAgeable(LivingEntity modern) {
        super(modern);
    }

    public abstract EntityAgeable createChild(EntityAgeable mate);

    @Override
    protected void entityInit() {
        super.entityInit();
        dataWatcher.addObject(12, Integer.valueOf(0));
    }

    public int getGrowingAge() {
        if (mcc$entity instanceof net.minecraft.world.entity.AgeableMob a && !mcc$hosted()) return a.getAge();
        return dataWatcher.getWatchableObjectInt(12);
    }

    public void addGrowth(int amount) {
        int age = getGrowingAge();
        age += amount * 20;
        if (age > 0) age = 0;
        setGrowingAge(age);
    }

    public void setGrowingAge(int age) {
        if (mcc$entity instanceof net.minecraft.world.entity.AgeableMob a && !mcc$hosted()) a.setAge(age);
        else {
            dataWatcher.updateObject(12, Integer.valueOf(age));
            setScaleForAge(isChild());
        }
    }

    @Override
    public boolean isChild() {
        return getGrowingAge() < 0;
    }

    /** The unscaled size (width, height) the entity set; {@link #setScale} multiplies it. */
    public float field_98056_d;
    public float field_98057_e;

    /** A child is drawn and collides at half size. */
    public void setScaleForAge(boolean child) {
        setScale(child ? 0.5F : 1.0F);
    }

    /** The scale last set (0: none yet, i.e. 1). */
    private float mcc$scale;

    /**
     * Records the unscaled size and applies it at the current scale (1.7.10 applied a later size only with the next
     * setScaleForAge, which its client tick called every tick).
     */
    @Override
    public void setSize(float width, float height) {
        field_98056_d = width;
        field_98057_e = height;
        setScale(mcc$scale > 0.0F ? mcc$scale : 1.0F);
    }

    /** Animals of mods for 1.4.7 and older: a child was drawn smaller, its box was the grown one's. */
    private static final ClassValue<Boolean> WHOLE = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> c) {
            return "1.4.7".equals(legacyconnector.v1_6_4.net.minecraft.util.Ids.versionOf(c));
        }
    };

    /** Sizes the entity to its unscaled size times {@code scale}. */
    protected void setScale(float scale) {
        if (WHOLE.get(getClass())) scale = 1.0F;
        mcc$scale = scale;
        if (field_98056_d == 0.0F && field_98057_e == 0.0F) return; // the game's own animal, which has its size and is half as big as a child already
        super.setSize(field_98056_d * scale, field_98057_e * scale);
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        tag.setInteger("Age", getGrowingAge());
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        setGrowingAge(tag.getInteger("Age"));
    }

    @Override
    public void onLivingUpdate() {
        super.onLivingUpdate();
        if (!mcc$hosted()) return;
        if (mcc$world().isRemote) {
            setScaleForAge(isChild()); // the age comes from the server
        } else {
            int age = getGrowingAge();
            if (age < 0) setGrowingAge(age + 1);
            else if (age > 0) setGrowingAge(age - 1);
        }
    }

    /** The game's spawn egg of this animal, or of what it is made from, gives it a child. */
    @Override
    protected boolean interact(EntityPlayer player) {
        if (!mcc$hosted()) return super.interact(player);
        ItemStack held = player.inventory.getCurrentItem();
        if (held == null || held.getItem() != Items.spawn_egg) return false;
        World world = mcc$world();
        if (world.isRemote) return true;
        Class<?> type = EntityList.getClassFromID(held.getItemDamage());
        if (type == null || !type.isAssignableFrom(getClass())) return true;
        EntityAgeable child = createChild(this);
        if (child == null) return true;
        child.setGrowingAge(-24000);
        child.setLocationAndAngles(mcc$get$posX(this), mcc$get$posY(this), mcc$get$posZ(this), 0.0F, 0.0F);
        world.spawnEntityInWorld(child);
        if (held.hasDisplayName()) child.setCustomNameTag(held.getDisplayName());
        mcc$useOne(player, held);
        return true;
    }

    /** Takes one of what the player holds; the last one empties the slot, a creative player keeps all. */
    protected static void mcc$useOne(EntityPlayer player, ItemStack held) {
        if (PlayerCapabilities.mcc$get$isCreativeMode(player.capabilities)) return;
        int left = ItemStack.mcc$get$stackSize(held) - 1;
        ItemStack.mcc$set$stackSize(held, left);
        if (left <= 0) mcc$setHeld(player, null);
    }

    protected static void mcc$setHeld(EntityPlayer player, ItemStack stack) {
        player.inventory.setInventorySlotContents(InventoryPlayer.mcc$get$currentItem(player.inventory), stack);
    }
}
