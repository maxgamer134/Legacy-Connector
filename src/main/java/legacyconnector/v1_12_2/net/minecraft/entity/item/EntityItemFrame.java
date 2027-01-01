package legacyconnector.v1_12_2.net.minecraft.entity.item;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityHanging;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;

/** 1.12.2 item frame: a view of the modern item frame (item, rotation); {@code new EntityItemFrame(world, pos, facing)} is a modern one. */
public class EntityItemFrame extends EntityHanging {
    /** What a mod's frame shows and how far it is turned: the clients learn it from here. */
    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<ItemStack> ITEM =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.stack(EntityItemFrame.class, net.minecraft.world.entity.decoration.ItemFrame.class, "DATA_ITEM", m -> m.getItem(),
                    (m, stack) -> m.setItem(stack, false));
    private static final legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<Integer> ROTATION =
            org.kylebeep.legacyconnector.v1_12_2.entity.VanillaDataKey1122.same(EntityItemFrame.class, legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT, net.minecraft.world.entity.decoration.ItemFrame.class, "DATA_ROTATION");
    private float itemDropChance = 1.0F;

    public EntityItemFrame(World world) {
        super(world);
    }

    public EntityItemFrame(World world, BlockPos pos, EnumFacing facing) {
        super(world, pos);
        updateFacingWithBoundingBox(facing);
    }

    protected EntityItemFrame(net.minecraft.world.entity.Entity modern) {
        super(modern);
    }

    private static final java.lang.reflect.Method MCC$REMOVE_MAP = mcc$method(net.minecraft.world.entity.decoration.ItemFrame.class, "removeFramedMap",
            net.minecraft.world.item.ItemStack.class);

    @Override
    protected void entityInit() {
        super.entityInit();
        getDataManager().register(ITEM, ItemStack.EMPTY);
        getDataManager().register(ROTATION, 0);
    }

    /** The stack that came from the server knows its frame too. */
    @Override
    public void notifyDataManagerChange(legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter<?> key) {
        super.notifyDataManagerChange(key);
        if (mcc$frame() != null || !ITEM.equals(key)) return;
        ItemStack shown = getDisplayedItem();
        if (!shown.isEmpty() && shown.getItemFrame() != this) shown.setItemFrame(this);
    }

    /** A hit takes the item out first; the empty frame, and any frame in an explosion, breaks. */
    @Override
    public boolean attackEntityFrom(legacyconnector.v1_12_2.net.minecraft.util.DamageSource source, float amount) {
        if (!mcc$hosted() || source == null || source.isExplosion() || getDisplayedItem().isEmpty()) return super.attackEntityFrom(source, amount);
        if (isEntityInvulnerable(source)) return false;
        if (!mcc$get$world(this).isRemote) {
            dropItemOrSelf(source.getTrueSource(), false);
            playSound(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_ITEMFRAME_REMOVE_ITEM, 1.0F, 1.0F);
            setDisplayedItem(ItemStack.EMPTY);
        }
        return true;
    }

    private void mcc$show(ItemStack stack) {
        getDataManager().set(ITEM, stack);
        getDataManager().setDirty(ITEM);
    }

    /** Takes the frame's marker off the map the stack shows (when a framed map is removed). */
    protected void removeFrameFromMap(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
        var f = mcc$frame();
        if (f == null || stack == null || stack.isEmpty() || MCC$REMOVE_MAP == null) return;
        try {
            MCC$REMOVE_MAP.invoke(f, org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(stack));
        } catch (ReflectiveOperationException e) {
            // the marker stays
        }
    }

    @Override
    public boolean isInRangeToRenderDist(double distance) {
        double range = 16.0D * 64.0D * getRenderDistanceWeight();
        return distance < range * range;
    }

    private net.minecraft.world.entity.decoration.ItemFrame mcc$frame() {
        return !mcc$hosted() && mcc$entity instanceof net.minecraft.world.entity.decoration.ItemFrame f ? f : null;
    }

    @Override
    public float getCollisionBorderSize() {
        return 0.0F;
    }

    @Override
    public int getWidthPixels() {
        return 12;
    }

    @Override
    public int getHeightPixels() {
        return 12;
    }

    public ItemStack getDisplayedItem() {
        var f = mcc$frame();
        return f != null ? Stacks1122.view(f.getItem()) : getDataManager().get(ITEM);
    }

    public void setDisplayedItem(ItemStack stack) {
        var f = mcc$frame();
        if (f != null) {
            // setItem(stack) updates the comparators around the frame through the real level; on a world generation thread (a village
            // building placing its frames) that waits for neighbouring chunks the same thread is still generating and hangs the server.
            // Only for a frame already in its world.
            var server = f.level().getServer();
            f.setItem(Stacks1122.toModern(stack), f.isAddedToLevel() && (server == null || server.isSameThread()));
            return;
        }
        ItemStack shown = stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
        if (!shown.isEmpty()) {
            shown.setCount(1);
            shown.setItemFrame(this);
        }
        mcc$show(shown);
        if (!shown.isEmpty()) {
            playSound(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_ITEMFRAME_ADD_ITEM, 1.0F, 1.0F);
        }
        mcc$updateComparators();
    }

    private void mcc$updateComparators() {
        var world = mcc$get$world(this);
        if (world != null && getHangingPosition() != null) world.updateComparatorOutputLevel(getHangingPosition(), legacyconnector.v1_12_2.net.minecraft.init.Blocks.AIR);
    }

    /** A click puts the held item in, or turns the one shown. */
    @Override
    public boolean processInitialInteract(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        ItemStack held = player.getHeldItem(hand);
        if (mcc$get$world(this).isRemote) return true;
        if (!getDisplayedItem().isEmpty()) {
            playSound(legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_ITEMFRAME_ROTATE_ITEM, 1.0F, 1.0F);
            setItemRotation(getRotation() + 1);
        } else if (!held.isEmpty()) {
            setDisplayedItem(held);
            if (!legacyconnector.v1_12_2.net.minecraft.entity.player.PlayerCapabilities.mcc$get$isCreativeMode(
                    legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.mcc$get$capabilities(player))) held.shrink(1);
        }
        return true;
    }

    public int getRotation() {
        var f = mcc$frame();
        return f != null ? f.getRotation() : getDataManager().get(ROTATION);
    }

    public void setItemRotation(int rotation) {
        var f = mcc$frame();
        if (f != null) f.setRotation(rotation);
        else {
            getDataManager().set(ROTATION, rotation % 8);
            mcc$updateComparators();
        }
    }

    @Override
    public void onBroken(Entity brokenEntity) {
        playSound(org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy(net.minecraft.sounds.SoundEvents.ITEM_FRAME_BREAK), 1.0F, 1.0F);
        dropItemOrSelf(brokenEntity, true);
    }

    public void dropItemOrSelf(Entity entity, boolean dropSelf) {
        if (mcc$entity == null || !mcc$entity.level().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOENTITYDROPS)) return;
        ItemStack item = getDisplayedItem();
        if (entity instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer p && p.isCreative()) {
            setDisplayedItem(ItemStack.EMPTY);
            return;
        }
        if (dropSelf) entityDropItem(new ItemStack(legacyconnector.v1_12_2.net.minecraft.item.Item.getByNameOrId("minecraft:item_frame")), 0.0F);
        if (!item.isEmpty() && rand.nextFloat() < itemDropChance) {
            entityDropItem(item.copy(), 0.0F);
        }
        setDisplayedItem(ItemStack.EMPTY);
    }

    @Override
    public void playPlaceSound() {
        playSound(org.kylebeep.legacyconnector.v1_12_2.entity.Sounds1122.legacy(net.minecraft.sounds.SoundEvents.ITEM_FRAME_PLACE), 1.0F, 1.0F);
    }

    public int getAnalogOutput() {
        return getDisplayedItem().isEmpty() ? 0 : getRotation() % 8 + 1;
    }

    @Override
    public boolean ignoreItemEntityData() {
        return true;
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound tag) {
        super.writeEntityToNBT(tag);
        if (mcc$frame() != null && mcc$ownTag(tag)) return;
        ItemStack item = getDisplayedItem();
        if (!item.isEmpty()) {
            var f = mcc$frame();
            tag.setTag("Item", item.writeToNBT(new NBTTagCompound()));
            tag.setByte("ItemRotation", (byte) getRotation());
            tag.setFloat("ItemDropChance", f != null ? org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.ITEM_FRAME_DROP_CHANCE.getFloat(f) : itemDropChance);
        }
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound tag) {
        super.readEntityFromNBT(tag);
        if (mcc$frame() != null && mcc$ownTag(tag)) return;
        var f = mcc$frame();
        if (f != null) {
            if (!tag.hasKey("Item", 10)) return;
            f.setItem(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(new ItemStack(tag.getCompoundTag("Item"))), false);
            f.setRotation(tag.getByte("ItemRotation"));
            if (tag.hasKey("ItemDropChance", 99)) org.kylebeep.legacyconnector.v1_12_2.entity.VanillaFields1122.ITEM_FRAME_DROP_CHANCE.set(f, tag.getFloat("ItemDropChance"));
            return;
        }
        if (tag.hasKey("Item", 10)) {
            ItemStack shown = new ItemStack(tag.getCompoundTag("Item"));
            if (!shown.isEmpty()) shown.setItemFrame(this);
            mcc$show(shown);
            getDataManager().set(ROTATION, tag.getByte("ItemRotation") % 8);
            if (tag.hasKey("ItemDropChance", 99)) itemDropChance = tag.getFloat("ItemDropChance");
        }
    }
}
