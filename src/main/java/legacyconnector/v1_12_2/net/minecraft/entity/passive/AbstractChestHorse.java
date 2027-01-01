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

/** 1.12.2 horse that can carry a chest (donkeys, mules, llamas). */
public abstract class AbstractChestHorse extends AbstractHorse {
    private static final DataParameter<Boolean> DATA_ID_CHEST =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.game(AbstractChestHorse.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.BOOLEAN, net.minecraft.world.entity.animal.horse.AbstractChestedHorse.class,
                    (v, m) -> m.hasChest(), (v, m, value) -> v.setChested(value)); // with room in it

    public AbstractChestHorse(World world) {
        super(world);
        canGallop = false;
    }

    protected AbstractChestHorse(net.minecraft.world.entity.LivingEntity modern) {
        super(modern);
    }

    private net.minecraft.world.entity.animal.horse.AbstractChestedHorse mcc$chested() {
        return !mcc$hosted() && mcc$entity instanceof net.minecraft.world.entity.animal.horse.AbstractChestedHorse h ? h : null;
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(DATA_ID_CHEST, false);
    }

    @Override
    protected void applyEntityAttributes() {
        super.applyEntityAttributes();
        getEntityAttribute(SharedMonsterAttributes.MAX_HEALTH).setBaseValue(getModifiedMaxHealth());
        getEntityAttribute(SharedMonsterAttributes.MOVEMENT_SPEED).setBaseValue(0.17499999701976776D);
        getEntityAttribute(JUMP_STRENGTH).setBaseValue(0.5D);
    }

    public boolean hasChest() {
        var h = mcc$chested();
        return h != null ? h.hasChest() : Boolean.TRUE.equals(dataManager.get(DATA_ID_CHEST));
    }

    public void setChested(boolean chested) {
        var h = mcc$chested();
        // the game makes room for the chest's items when the chest is put on, not when they are: without it a mod's items for the horse were dropped
        if (h != null && chested) h.getSlot(499).set(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CHEST));
        else if (h != null) h.setChest(false);
        else dataManager.set(DATA_ID_CHEST, chested);
    }

    public int getInventoryColumns() {
        return 5;
    }

    /** Saddle and decor, plus 15 with a chest (a llama counts its columns). */
    @Override
    protected int getInventorySize() {
        return hasChest() ? 17 : super.getInventorySize();
    }

    @Override
    public double getMountedYOffset() {
        return super.getMountedYOffset() - 0.25D;
    }

    @Override
    protected SoundEvent getAngrySound() {
        super.getAngrySound();
        return legacy(SoundEvents.DONKEY_ANGRY);
    }

    @Override
    public void onDeath(DamageSource cause) {
        super.onDeath(cause);
        if (!mcc$hosted() || !hasChest()) return;
        if (!mcc$get$world(this).isRemote) dropItem(legacyconnector.v1_12_2.net.minecraft.item.Item.getItemFromBlock(legacyconnector.v1_12_2.net.minecraft.init.Blocks.CHEST), 1);
        setChested(false);
    }

    /** 499 is the chest itself. */
    @Override
    public boolean replaceItemInInventory(int slot, legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        if (mcc$hosted() && slot == 499) {
            boolean chest = !stack.isEmpty() && stack.getItem().mcc$modern == net.minecraft.world.item.Items.CHEST;
            if (hasChest() ? stack.isEmpty() : chest) {
                setChested(chest);
                initHorseChest();
                return true;
            }
        }
        return super.replaceItemInInventory(slot, stack);
    }

    /** Feeding, a chest, the inventory, or up on its back. */
    @Override
    public boolean processInteract(EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        var stack = player.getHeldItem(hand);
        if (!mcc$hosted() || mcc$spawnEgg(stack)) return super.processInteract(player, hand);
        if (!isChild()) {
            if (isTame() && player.isSneaking()) {
                openGUI(player);
                return true;
            }
            if (isBeingRidden()) return super.processInteract(player, hand);
        }
        if (!stack.isEmpty()) {
            boolean used = handleEating(player, stack);
            if (!used && !isTame()) {
                if (stack.interactWithEntity(player, this, hand)) return true;
                makeMad();
                return true;
            }
            if (!used && !hasChest() && stack.getItem().mcc$modern == net.minecraft.world.item.Items.CHEST) {
                setChested(true);
                playChestEquipSound();
                used = true;
                initHorseChest();
            }
            if (!used && !isChild() && !isHorseSaddled() && stack.getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.SADDLE) {
                openGUI(player);
                return true;
            }
            if (used) {
                if (!legacyconnector.v1_12_2.net.minecraft.entity.player.PlayerCapabilities.mcc$get$isCreativeMode(EntityPlayer.mcc$get$capabilities(player))) stack.shrink(1);
                return true;
            }
        }
        if (isChild()) return super.processInteract(player, hand);
        if (stack.interactWithEntity(player, this, hand)) return true;
        mountTo(player);
        return true;
    }

    protected void playChestEquipSound() {
        playSound(org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy(SoundEvents.DONKEY_CHEST), 1.0F,
                (getRNG().nextFloat() - getRNG().nextFloat()) * 0.2F + 1.0F);
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$chested() == null || !mcc$ownTag(tag)) tag.setBoolean("ChestedHorse", hasChest());
        if (mcc$chested() != null && mcc$ownTag(tag) || !hasChest()) return;
        var items = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList();
        for (int slot = 2, slots = mcc$chestSlots(getInventoryColumns()); slot < slots; slot++) {
            var stack = mcc$chestSlot(slot);
            if (stack.isEmpty()) continue;
            var item = new NBTTagCompound();
            item.setByte("Slot", (byte) slot);
            stack.writeToNBT(item);
            items.appendTag(item);
        }
        tag.setTag("Items", items);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$chested() == null || !mcc$ownTag(tag)) setChested(tag.getBoolean("ChestedHorse"));
        if (mcc$chested() != null && mcc$ownTag(tag)) return;
        if (hasChest()) {
            var items = tag.getTagList("Items", 10);
            initHorseChest();
            for (int i = 0; i < items.tagCount(); i++) {
                var item = items.getCompoundTagAt(i);
                int slot = org.kylebeep.legacyconnector.core.OldStackTags.chestSlot(item.mcc$modern());
                if (slot >= 2 && slot < mcc$chestSlots(getInventoryColumns())) mcc$chestSlot(slot, new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(item));
            }
        }
        updateHorseSlots();
    }
}
