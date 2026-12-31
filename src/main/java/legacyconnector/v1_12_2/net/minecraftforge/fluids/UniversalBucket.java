package legacyconnector.v1_12_2.net.minecraftforge.fluids;

import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;

/**
 * Forge's bucket for any fluid. The modern game has no universal bucket item; mods that make their own subclass get the container
 * rules (capacity, empty container); filled buckets of vanilla fluids are the vanilla buckets.
 */
public class UniversalBucket extends Item {
    private final int capacity;
    private final ItemStack empty;
    private final boolean nbtSensitive;

    public UniversalBucket() {
        this(Fluid.BUCKET_VOLUME, new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.BUCKET), false);
    }

    public UniversalBucket(int capacity, ItemStack empty, boolean nbtSensitive) {
        this.capacity = capacity;
        this.empty = empty;
        this.nbtSensitive = nbtSensitive;
        setMaxStackSize(1);
        setCreativeTab(legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs.MISC);
        setHasSubtypes(true);
        legacyconnector.v1_12_2.net.minecraft.block.BlockDispenser.DISPENSE_BEHAVIOR_REGISTRY.putObject(this, DispenseFluidContainer.getInstance());
    }

    /**
     * A bucket filled with the fluid: Forge's universal bucket gives {@link FluidUtil#getFilledBucket} (vanilla's buckets for water and lava,
     * the fluid's modern bucket otherwise); a mod's own universal bucket keeps the fluid in its tag, as Forge did.
     */
    public static ItemStack getFilledBucket(UniversalBucket item, Fluid fluid) {
        if (item == null || item == legacyconnector.v1_12_2.net.minecraftforge.common.ForgeModContainer.mcc$get$universalBucket(null) || fluid == null
                || fluid == FluidRegistry.WATER || fluid == FluidRegistry.LAVA) {
            return FluidUtil.getFilledBucket(new FluidStack(fluid, item == null ? Fluid.BUCKET_VOLUME : item.getCapacity()));
        }
        ItemStack bucket = new ItemStack(item);
        var tag = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
        new FluidStack(fluid, item.getCapacity()).writeToNBT(tag);
        bucket.setTagCompound(tag);
        return bucket;
    }

    /** One filled bucket for each fluid that has Forge's bucket; the game's own buckets of water, lava and milk list themselves, and an empty one is not listed. */
    @Override
    public void getSubItems(legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs tab,
            legacyconnector.v1_12_2.net.minecraft.util.NonNullList<ItemStack> items) {
        if (!isInCreativeTab(tab) || !FluidRegistry.isUniversalBucketEnabled()) return;
        for (Fluid fluid : java.util.List.copyOf(FluidRegistry.getRegisteredFluids().values())) {
            if (fluid == FluidRegistry.WATER || fluid == FluidRegistry.LAVA || "milk".equals(fluid.getName()) || !FluidRegistry.hasBucket(fluid)) continue;
            var filled = new FluidStack(fluid, getCapacity());
            var handler = new legacyconnector.v1_12_2.net.minecraftforge.fluids.capability.wrappers.FluidBucketWrapper(new ItemStack(this));
            if (handler.fill(filled, true) == filled.amount) items.add(handler.getContainer());
        }
    }

    /** The fluid in the bucket's tag (Forge's format), or null. */
    public FluidStack getFluid(ItemStack container) {
        return container == null ? null : FluidStack.loadFluidStackFromNBT(container.getTagCompound());
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider initCapabilities(ItemStack stack,
            legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound nbt) {
        return new legacyconnector.v1_12_2.net.minecraftforge.fluids.capability.wrappers.FluidBucketWrapper(stack);
    }

    /**
     * The fluid's name in the item's own words ({@code <key>.name}, "%s Bucket" of Forge's), or the words for that fluid ({@code <key>.<fluid>}) where a
     * language has them. An empty one is called as the empty container.
     */
    @Override
    public String getItemStackDisplayName(ItemStack stack) {
        FluidStack fluidStack = getFluid(stack);
        if (fluidStack == null || fluidStack.getFluid() == null) {
            return getEmpty() != null && !getEmpty().isEmpty() ? getEmpty().getDisplayName() : super.getItemStackDisplayName(stack);
        }
        String key = getUnlocalizedNameInefficiently(stack), own = key + "." + fluidStack.getFluid().getName();
        return legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n.canTranslate(own)
                ? legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n.translateToLocal(own)
                : legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n.translateToLocalFormatted(key + ".name", fluidStack.getLocalizedName());
    }

    @Override
    public boolean hasContainerItem(ItemStack stack) {
        return getEmpty() != null && !getEmpty().isEmpty();
    }

    @Override
    public ItemStack getContainerItem(ItemStack stack) {
        return hasContainerItem(stack) ? getEmpty().copy() : super.getContainerItem(stack);
    }

    @Override
    public String getCreatorModId(ItemStack stack) {
        String owner = FluidRegistry.getModId(getFluid(stack));
        return owner != null ? owner : super.getCreatorModId(stack);
    }

    /** Fills the empty container from the fluid it is used on, for a bucket its mod put on the event bus (as Forge did with its own) or that calls this one. */
    @Deprecated
    @legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent(
            priority = legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.EventPriority.LOW)
    public void onFillBucket(legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.FillBucketEvent event) {
        if (event.getResult() != legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.DEFAULT) return;
        ItemStack held = event.getEmptyBucket();
        if (held.isEmpty() || !held.isItemEqual(getEmpty()) || isNbtSensitive() && ItemStack.areItemStackTagsEqual(held, getEmpty())) return;
        var target = event.getTarget();
        if (target == null || target.typeOfHit != legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult.Type.BLOCK) return;
        ItemStack single = held.copy();
        single.setCount(1);
        FluidActionResult filled = FluidUtil.tryPickUpFluid(single, event.getEntityPlayer(), event.getWorld(), target.getBlockPos(), target.sideHit);
        if (filled.isSuccess()) {
            event.setResult(legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event.Result.ALLOW);
            event.setFilledBucket(filled.getResult());
        } else {
            event.setCanceled(true); // the bucket did not fill, so nothing else may happen with it
        }
    }

    public int getCapacity() {
        return capacity;
    }

    public ItemStack getEmpty() {
        return empty;
    }

    public boolean isNbtSensitive() {
        return nbtSensitive;
    }

    /**
     * Forge 1.12's placing of a filled bucket: ray trace the block looked at, put the fluid on the side clicked (when the player may edit there) and
     * hand back the emptied container; a mod's bucket that calls {@code super.onItemRightClick} (Betweenlands' Weedwood bucket) relies on it.
     */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.util.ActionResult<ItemStack> onItemRightClick(legacyconnector.v1_12_2.net.minecraft.world.World world,
            legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.util.EnumHand hand) {
        var result = legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.PASS;
        ItemStack stack = player.getHeldItem(hand);
        FluidStack fluidStack = getFluid(stack);
        // an empty bucket is filled by the pick-up handling, not here
        if (fluidStack == null) return new legacyconnector.v1_12_2.net.minecraft.util.ActionResult<>(result, stack);
        var hit = rayTrace(world, player, false);
        if (hit == null || hit.typeOfHit != legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult.Type.BLOCK) {
            return new legacyconnector.v1_12_2.net.minecraft.util.ActionResult<>(result, stack);
        }
        var clickPos = hit.getBlockPos();
        if (world.isBlockModifiable(player, clickPos)) {
            var targetPos = clickPos.offset(hit.sideHit);
            if (player.canPlayerEdit(targetPos, hit.sideHit, stack)) {
                FluidActionResult placed = FluidUtil.tryPlaceFluid(player, world, targetPos, stack, fluidStack);
                if (placed.isSuccess()) {
                    boolean creative = player.mcc$player() != null && player.mcc$player().getAbilities().instabuild;
                    if (creative) return new legacyconnector.v1_12_2.net.minecraft.util.ActionResult<>(
                            legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.SUCCESS, stack);
                    stack.shrink(1);
                    ItemStack drained = placed.getResult();
                    ItemStack emptyStack = drained != null && !drained.isEmpty() ? drained.copy() : getEmpty().copy();
                    if (stack.isEmpty()) return new legacyconnector.v1_12_2.net.minecraft.util.ActionResult<>(
                            legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.SUCCESS, emptyStack);
                    legacyconnector.v1_12_2.net.minecraftforge.items.ItemHandlerHelper.giveItemToPlayer(player, emptyStack);
                    return new legacyconnector.v1_12_2.net.minecraft.util.ActionResult<>(
                            legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.SUCCESS, stack);
                }
            }
        }
        return new legacyconnector.v1_12_2.net.minecraft.util.ActionResult<>(legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult.FAIL, stack);
    }
}
