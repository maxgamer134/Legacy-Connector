package org.kylebeep.legacyconnector.v1_10_2.bridge;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.ActionResult;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;

/**
 * What a Minecraft 1.10.2 mod needs that 1.11 and 1.12 changed under it, and the target of the loader's {@code transform.Forward1102} pass and of
 * {@code forward/1.10.2/*.tsv} (docs/wiki/Legacy-1.10.2.md).
 *
 * <p><b>The empty-stack rule.</b> 1.10.2 had no empty stack object: an empty slot, an absent held item and "nothing left over" were {@code null}
 * (and a stack whose size reached 0 was removed by the code that noticed). 1.11 introduced {@code ItemStack.EMPTY} and never-null stacks. A 1.10.2
 * jar is therefore translated with two views of the same stack at its boundaries with the shim: <b>inside the mod, empty is null</b> (the mod's own
 * null checks, arrays and fields keep working); <b>inside the shim, empty is {@code EMPTY}</b>. The loader pass converts at every crossing:
 * {@link #out} (shim to mod: an empty stack, and null, becomes null) on every value of type ItemStack a call into the shim returns, on shim fields
 * the mod reads and on the parameters of the mod's overrides of shim methods; {@link #in} (mod to shim: null becomes {@code EMPTY}) on the
 * ItemStack arguments of calls into the shim, on shim fields the mod writes and on the results of the mod's overrides of shim methods.
 * {@link #outResult}/{@link #inResult} do the same for the stack inside an {@code ActionResult}.</p>
 *
 * <p>A stack of size 0 that a mod made itself is not nothing: up to 1.10.2 it kept its item, and mods keep one as the kind of thing a store holds
 * ({@code proto = stack.copy(); proto.stackSize = 0}). It passes between the mod's own methods as it is ({@link #own}), and the stack's own methods answer
 * for it as they did ({@link #copy}, {@link #splitStack}, {@link #isItemEqual}, ...). There was no air item either ({@link #noAir}).</p>
 */
public final class Redirects1102 {
    private Redirects1102() {}

    // ------------------------------------------------------------------ the empty-stack rule

    /** Shim to mod: an empty stack is null. */
    public static ItemStack out(ItemStack stack) {
        return stack == null || stack.isEmpty() ? null : stack;
    }

    /** Mod to shim: null is {@code ItemStack.EMPTY}. */
    public static ItemStack in(ItemStack stack) {
        return stack == null ? ItemStack.EMPTY : stack;
    }

    /** Between two methods of the mod: only the shared empty stack is null, one of size 0 is the mod's own. */
    public static ItemStack own(ItemStack stack) {
        return stack == ItemStack.EMPTY ? null : stack;
    }

    /** The stack an item's own method is asked about: it has that item, so it is there whatever its size. */
    public static ItemStack asked(ItemStack stack) {
        return stack == null || stack == ItemStack.EMPTY || getItem(stack) == null ? null : stack;
    }

    /** The stack a renderer is given: up to 1.10.2 it drew the item without looking at the size, the game draws nothing for size 0. */
    public static ItemStack drawn(ItemStack stack) {
        return stack == null ? ItemStack.EMPTY : one(stack);
    }

    /** 1.11 added the air item: until then a stack without an item, an unknown id and a block without an item had null. */
    public static Item noAir(Item item) {
        return item == legacyconnector.v1_12_2.net.minecraft.init.Items.AIR ? null : item;
    }

    /** {@code stack.getItem()}: the item whatever the size, null for none; since 1.11 a used-up stack answers with air. */
    public static Item getItem(Object receiver) {
        return noAir(((ItemStack) receiver).mcc$item());
    }

    /** {@code stack.getEnchantmentTagList()}: null for a stack without a tag; since 1.11 it is an empty list. */
    public static legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList getEnchantmentTagList(Object receiver) {
        ItemStack stack = (ItemStack) receiver;
        return stack.getTagCompound() == null ? null : stack.getEnchantmentTagList();
    }

    /** The stack itself, or one of size 1 for a stack of size 0 that has an item. */
    private static ItemStack one(ItemStack stack) {
        if (!stack.isEmpty() || asked(stack) == null) return stack;
        ItemStack one = stack.mcc$copyOfAnySize();
        one.setCount(1);
        return one;
    }

    // The methods 1.11 made answer as air for a used-up stack: up to 1.10.2 they asked the item the stack still had. Those that only answer ask a copy of size 1,
    // those that change something get the stack itself.

    /** Whether the stack has an item but nothing is left of it. */
    public static boolean usedUp(ItemStack stack) {
        return stack.isEmpty() && asked(stack) != null;
    }

    public static legacyconnector.v1_12_2.net.minecraft.item.EnumRarity getRarity(Object receiver) {
        return one((ItemStack) receiver).getRarity();
    }

    public static boolean hasEffect(Object receiver) {
        return one((ItemStack) receiver).hasEffect();
    }

    public static boolean isItemEnchantable(Object receiver) {
        return one((ItemStack) receiver).isItemEnchantable();
    }

    public static int getMaxItemUseDuration(Object receiver) {
        return one((ItemStack) receiver).getMaxItemUseDuration();
    }

    public static legacyconnector.v1_12_2.net.minecraft.item.EnumAction getItemUseAction(Object receiver) {
        return one((ItemStack) receiver).getItemUseAction();
    }

    public static float getDestroySpeed(Object receiver, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
        return one((ItemStack) receiver).getDestroySpeed(state);
    }

    public static boolean canHarvestBlock(Object receiver, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
        return one((ItemStack) receiver).canHarvestBlock(state);
    }

    public static boolean getHasSubtypes(Object receiver) {
        return one((ItemStack) receiver).getHasSubtypes();
    }

    public static String getDisplayName(Object receiver) {
        return one((ItemStack) receiver).getDisplayName();
    }

    public static int getMaxStackSize(Object receiver) {
        return one((ItemStack) receiver).getMaxStackSize();
    }

    public static int getItemDamage(Object receiver) {
        return one((ItemStack) receiver).getItemDamage();
    }

    public static int getMetadata(Object receiver) {
        return one((ItemStack) receiver).getMetadata();
    }

    public static int getMaxDamage(Object receiver) {
        return one((ItemStack) receiver).getMaxDamage();
    }

    public static boolean isStackable(Object receiver) {
        return one((ItemStack) receiver).isStackable();
    }

    public static String getUnlocalizedName(Object receiver) {
        return one((ItemStack) receiver).getUnlocalizedName();
    }

    public static legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent getTextComponent(Object receiver) {
        return one((ItemStack) receiver).getTextComponent();
    }

    public static boolean canEditBlocks(Object receiver) {
        return one((ItemStack) receiver).canEditBlocks();
    }

    /** The boolean form: 1.12 made it a flag object. */
    public static List<String> getTooltip(Object receiver, EntityPlayer player, boolean advanced) {
        return one((ItemStack) receiver).getTooltip(player, advanced ? legacyconnector.v1_12_2.net.minecraft.client.util.ITooltipFlag.TooltipFlags.ADVANCED
                : legacyconnector.v1_12_2.net.minecraft.client.util.ITooltipFlag.TooltipFlags.NORMAL);
    }

    /** Whether the stack has a tag, whatever its size. */
    public static boolean hasTagCompound(Object receiver) {
        return ((ItemStack) receiver).getTagCompound() != null;
    }

    public static void setItemDamage(Object receiver, int damage) {
        ItemStack stack = (ItemStack) receiver;
        if (usedUp(stack)) getItem(stack).setDamage(stack, damage);
        else stack.setItemDamage(damage);
    }

    /** All of the saved stack, its item too; since 1.11 only the tag and the capability data. */
    public static void deserializeNBT(Object receiver, NBTTagCompound tag) {
        ((ItemStack) receiver).mcc$become(tag);
    }

    public static ActionResult useItemRightClick(Object receiver, legacyconnector.v1_12_2.net.minecraft.world.World world, EntityPlayer player, EnumHand hand) {
        ItemStack stack = (ItemStack) receiver;
        return outResult(usedUp(stack) ? getItem(stack).onItemRightClick(world, player, hand) : stack.useItemRightClick(world, player, hand));
    }

    public static legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult onItemUse(Object receiver, EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
            EnumHand hand, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing side, float x, float y, float z) {
        ItemStack stack = (ItemStack) receiver;
        return usedUp(stack) ? org.kylebeep.legacyconnector.v1_12_2.bridge.ItemUse1122.onBlock(stack, getItem(stack), player, world, pos, hand, side, x, y, z)
                : stack.onItemUse(player, world, pos, hand, side, x, y, z);
    }

    public static legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult onItemUseFirst(Object receiver, EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
            EnumHand hand, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing side, float x, float y, float z) {
        ItemStack stack = (ItemStack) receiver;
        return usedUp(stack) ? getItem(stack).onItemUseFirst(player, world, pos, side, x, y, z, hand) : stack.onItemUseFirst(player, world, pos, hand, side, x, y, z);
    }

    public static void onPlayerStoppedUsing(Object receiver, legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity, int left) {
        ItemStack stack = (ItemStack) receiver;
        if (usedUp(stack)) getItem(stack).onPlayerStoppedUsing(stack, world, entity, left);
        else stack.onPlayerStoppedUsing(world, entity, left);
    }

    public static ItemStack onItemUseFinish(Object receiver, legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity) {
        ItemStack stack = (ItemStack) receiver;
        return out(usedUp(stack) ? getItem(stack).onItemUseFinish(stack, world, entity) : stack.onItemUseFinish(world, entity));
    }

    public static void onBlockDestroyed(Object receiver, legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, EntityPlayer player) {
        ItemStack stack = (ItemStack) receiver;
        if (usedUp(stack)) getItem(stack).onBlockDestroyed(stack, world, state, pos, player);
        else stack.onBlockDestroyed(world, state, pos, player);
    }

    public static boolean interactWithEntity(Object receiver, EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase target, EnumHand hand) {
        ItemStack stack = (ItemStack) receiver;
        return usedUp(stack) ? getItem(stack).itemInteractionForEntity(stack, player, target, hand) : stack.interactWithEntity(player, target, hand);
    }

    public static void onCrafting(Object receiver, legacyconnector.v1_12_2.net.minecraft.world.World world, EntityPlayer player, int amount) {
        ItemStack stack = (ItemStack) receiver;
        if (usedUp(stack)) getItem(stack).onCreated(stack, world, player);
        else stack.onCrafting(world, player, amount);
    }

    public static com.google.common.collect.Multimap<String, legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier> getAttributeModifiers(Object receiver,
            legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot slot) {
        return one((ItemStack) receiver).getAttributeModifiers(slot);
    }

    // the methods of a stack that 1.11 taught to look at the size first

    public static ItemStack copy(Object receiver) {
        ItemStack stack = (ItemStack) receiver;
        return stack == ItemStack.EMPTY ? null : stack.mcc$copyOfAnySize();
    }

    /** {@code ItemStack.copyItemStack(stack)}: null for null. */
    public static ItemStack copyItemStack(ItemStack stack) {
        return stack == null ? null : copy(stack);
    }

    public static ItemStack splitStack(Object receiver, int amount) {
        ItemStack stack = (ItemStack) receiver;
        if (stack == ItemStack.EMPTY) return null;
        int n = Math.min(amount, stack.mcc$size());
        ItemStack part = stack.mcc$copyOfAnySize();
        part.setCount(n);
        var live = stack.mcc$backing();
        stack.shrink(n);
        keepSlot(live);
        return part;
    }

    /** A mod of 1.8 to 1.10 used {@code live} up, also one of the game's own items: the stack has its slot until the click is over. */
    private static void keepSlot(net.minecraft.world.item.ItemStack live) {
        if (live != null && live != net.minecraft.world.item.ItemStack.EMPTY && live.isEmpty()) org.kylebeep.legacyconnector.core.UsedUpHand.usedUp(live);
    }

    /** 1.10.2 counted a stack that breaks down by one in place. */
    public static void damageItem(Object receiver, int amount, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity) {
        ItemStack stack = (ItemStack) receiver;
        var live = stack.mcc$backing();
        boolean had = live != null && !live.isEmpty();
        stack.damageItem(amount, entity);
        if (had) keepSlot(live);
    }

    public static boolean isItemEqual(Object receiver, ItemStack other) {
        ItemStack stack = (ItemStack) receiver;
        if (other == null) return false;
        if (!stack.isEmpty() && !other.isEmpty()) return stack.isItemEqual(other);
        return getItem(stack) == getItem(other) && stack.mcc$rawDamage() == other.mcc$rawDamage();
    }

    public static boolean isItemEqualIgnoreDurability(Object receiver, ItemStack other) {
        ItemStack stack = (ItemStack) receiver;
        return !isItemStackDamageable(stack) ? isItemEqual(stack, other) : other != null && getItem(stack) == getItem(other);
    }

    /** {@code stack.isItemStackDamageable()}: the item is asked whatever the size; since 1.11 a used-up stack answers no. */
    public static boolean isItemStackDamageable(Object receiver) {
        ItemStack stack = (ItemStack) receiver;
        if (!stack.isEmpty()) return stack.isItemStackDamageable();
        Item item = getItem(stack);
        if (item == null || item.getMaxDamage(stack) <= 0) return false;
        return stack.getTagCompound() == null || !stack.getTagCompound().getBoolean("Unbreakable");
    }

    public static boolean isItemDamaged(Object receiver) {
        ItemStack stack = (ItemStack) receiver;
        return isItemStackDamageable(stack) && getItem(stack).isDamaged(stack);
    }

    public static boolean areItemsEqual(ItemStack a, ItemStack b) {
        return a == b || a != null && b != null && isItemEqual(a, b);
    }

    public static boolean areItemsEqualIgnoreDurability(ItemStack a, ItemStack b) {
        return a == b || a != null && b != null && isItemEqualIgnoreDurability(a, b);
    }

    public static boolean areItemStackTagsEqual(ItemStack a, ItemStack b) {
        if (a == null || b == null) return a == b;
        if (!a.isEmpty() && !b.isEmpty()) return ItemStack.areItemStackTagsEqual(a, b);
        return java.util.Objects.equals(a.getTagCompound(), b.getTagCompound());
    }

    public static boolean areItemStacksEqual(ItemStack a, ItemStack b) {
        if (a == null || b == null) return a == b;
        if (!a.isEmpty() && !b.isEmpty()) return ItemStack.areItemStacksEqual(a, b);
        return a.mcc$size() == b.mcc$size() && isItemEqual(a, b) && areItemStackTagsEqual(a, b);
    }

    /** {@code OreDictionary.getOreIDs(stack)} compared item and damage only. */
    public static int[] getOreIDs(ItemStack stack) {
        return legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary.getOreIDs(drawn(stack));
    }

    /** Shim to mod, for the stack of an ActionResult a call returned. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static ActionResult outResult(ActionResult result) {
        if (result == null || !(result.getResult() instanceof ItemStack s) || !s.isEmpty()) return result;
        return new ActionResult(result.getType(), null);
    }

    /** Mod to shim, for the stack of an ActionResult a 1.10 mod's override returns (null: nothing). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static ActionResult inResult(ActionResult result) {
        if (result == null || result.getResult() != null) return result;
        return new ActionResult(result.getType(), ItemStack.EMPTY);
    }

    /** The stack in the hand a 1.10 {@code onItemUse}/{@code onItemRightClick}/{@code onBlockActivated} was given: in 1.11 the hook reads it itself (mod side: null when empty). */
    public static ItemStack heldItem(EntityPlayer player, EnumHand hand) {
        return player == null || hand == null ? null : out(player.getHeldItem(hand));
    }

    /** {@code ItemStack.loadItemStackFromNBT(tag)}: 1.11 made it a constructor; a stack without an item was null, one of size 0 was not. */
    public static ItemStack loadItemStackFromNBT(NBTTagCompound tag) {
        return tag == null ? null : asked(new ItemStack(tag));
    }

    /** 1.10 read {@code mainInventory} and the like as an {@code ItemStack[]}: a snapshot of the slots, empty ones null. */
    public static ItemStack[] stackArray(NonNullList<ItemStack> list) {
        if (list == null) return null;
        ItemStack[] out = new ItemStack[list.size()];
        for (int i = 0; i < out.length; i++) out[i] = out(list.get(i));
        return out;
    }

    /** {@code stack.stackSize}: 1.11's {@code getCount} says 0 for a stack without an item or below 0, the field said what was written to it. */
    public static int getStackSize(ItemStack stack) {
        return stack.mcc$size();
    }

    /** {@code stack.stackSize = n}: 1.11 made the field private. */
    public static void setStackSize(ItemStack stack, int size) {
        var live = size <= 0 ? stack.mcc$backing() : null;
        stack.setCount(size);
        if (live != null) org.kylebeep.legacyconnector.core.UsedUpHand.usedUp(live); // since 1.11 its slot is free at once
    }

    public static ItemStack[] mainInventory(legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer inv) {
        return stackArray(legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer.mcc$get$mainInventory(inv));
    }

    public static ItemStack[] armorInventory(legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer inv) {
        return stackArray(legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer.mcc$get$armorInventory(inv));
    }

    public static ItemStack[] offHandInventory(legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer inv) {
        return stackArray(legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer.mcc$get$offHandInventory(inv));
    }

    // the same arrays for a method that assigns their elements (the loader's SlotArrayWrites): the assignment reaches the inventory's slot

    public static ItemStack[] mcc$live$mainInventory(legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer inv) {
        return liveArray(legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer.mcc$get$mainInventory(inv));
    }

    public static ItemStack[] mcc$live$armorInventory(legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer inv) {
        return liveArray(legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer.mcc$get$armorInventory(inv));
    }

    public static ItemStack[] mcc$live$offHandInventory(legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer inv) {
        return liveArray(legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer.mcc$get$offHandInventory(inv));
    }

    /** {@code handler.stacks} of an item handler, an {@code ItemStack[]} up to 1.10.2. */
    public static ItemStack[] handlerStacks(legacyconnector.v1_12_2.net.minecraftforge.items.ItemStackHandler handler) {
        return stackArray(handler.mcc$stacks());
    }

    public static ItemStack[] mcc$live$handlerStacks(legacyconnector.v1_12_2.net.minecraftforge.items.ItemStackHandler handler) {
        return liveArray(handler.mcc$stacks());
    }

    /** {@code handler.stacks = array}: the handler's slots are the array's from now on. */
    public static void setHandlerStacks(legacyconnector.v1_12_2.net.minecraftforge.items.ItemStackHandler handler, ItemStack[] stacks) {
        handler.mcc$stacks(stacks == null ? null : nonNullList(stacks));
    }

    /** {@code furnace.furnaceItemStacks}, an {@code ItemStack[]} up to 1.10.2. */
    public static ItemStack[] furnaceStacks(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFurnace furnace) {
        return stackArray(furnace.mcc$stacks());
    }

    public static ItemStack[] mcc$live$furnaceStacks(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFurnace furnace) {
        return liveArray(furnace.mcc$stacks());
    }

    /** {@code container.getInventory()}: a new list of the slots' stacks, null for an empty slot; the caller may change it, also to null. */
    public static List<ItemStack> containerInventory(legacyconnector.v1_12_2.net.minecraft.inventory.Container container) {
        List<ItemStack> list = new java.util.ArrayList<>();
        for (int i = 0; i < container.inventorySlots.size(); i++) list.add(out(container.inventorySlots.get(i).getStack()));
        return list;
    }

    static ItemStack[] liveArray(NonNullList<ItemStack> list) {
        return org.kylebeep.legacyconnector.core.SnapshotArrays.remember(stackArray(list), list);
    }

    /** {@code array[index] = stack} on a slot array; null empties the slot. */
    @SuppressWarnings("unchecked")
    public static void mcc$storeSlot(ItemStack[] array, int index, ItemStack stack) {
        array[index] = stack;
        if (org.kylebeep.legacyconnector.core.SnapshotArrays.owner(array) instanceof NonNullList<?> list) ((NonNullList<ItemStack>) list).set(index, in(stack));
    }

    /** The other way: a 1.10 array of stacks (null for empty) as the list 1.11 asks for (e.g. {@code IRecipe.getRemainingItems}). */
    public static NonNullList<ItemStack> nonNullList(ItemStack[] stacks) {
        if (stacks == null) return NonNullList.create();
        NonNullList<ItemStack> list = NonNullList.withSize(stacks.length, ItemStack.EMPTY);
        for (int i = 0; i < stacks.length; i++) list.set(i, in(stacks[i]));
        return list;
    }

    // ------------------------------------------------------------------ list parameters of 1.10 hooks

    /** {@code super.getSubItems(item, tab, list)} of a 1.10 item (the list is a plain {@code List}): the sub-items of the game's class above it. */
    public static void superSubItems(Object item, Item ignoredItem, CreativeTabs tab, List<ItemStack> list) {
        NonNullList<ItemStack> target = list instanceof NonNullList<ItemStack> n ? n : NonNullList.create();
        org.kylebeep.legacyconnector.v1_11_2.bridge.SuperCalls1112.subItems((Item) item, tab, target);
        if (target != list) list.addAll(target);
    }

    /** {@code super.getSubBlocks(item, tab, list)} of a 1.10 block: the sub-blocks of the game's class above it. */
    public static void superSubBlocks(Object block, Item ignoredItem, CreativeTabs tab, List<ItemStack> list) {
        NonNullList<ItemStack> target = list instanceof NonNullList<ItemStack> n ? n : NonNullList.create();
        org.kylebeep.legacyconnector.v1_11_2.bridge.SuperCalls1112.subBlocks((Block) block, tab, target);
        if (target != list) list.addAll(target);
    }

    /** A call {@code item.getSubItems(item, tab, list)} on a shim item: 1.11 dropped the item argument and wants a NonNullList. */
    public static void callSubItems(Object item, Item ignoredItem, CreativeTabs tab, List<ItemStack> list) {
        NonNullList<ItemStack> target = list instanceof NonNullList<ItemStack> n ? n : NonNullList.create();
        ((Item) item).mcc$subItemsAnyTab(tab, target);
        if (target != list) list.addAll(target);
    }

    /** A call {@code block.getSubBlocks(item, tab, list)} on a shim block. */
    public static void callSubBlocks(Object block, Item ignoredItem, CreativeTabs tab, List<ItemStack> list) {
        NonNullList<ItemStack> target = list instanceof NonNullList<ItemStack> n ? n : NonNullList.create();
        ((Block) block).getSubBlocks(tab, target);
        if (target != list) list.addAll(target);
    }

    // ------------------------------------------------------------------ World

    /** {@code world.canBlockBePlaced(block, pos, skipCollisionCheck, side, placer, stack)}: 1.11's {@code mayPlace} without the stack. */
    public static boolean canBlockBePlaced(Object world, Block block, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, boolean skipCollisionCheck,
            legacyconnector.v1_12_2.net.minecraft.util.EnumFacing side, legacyconnector.v1_12_2.net.minecraft.entity.Entity placer, ItemStack ignored) {
        return ((legacyconnector.v1_12_2.net.minecraft.world.World) world).mayPlace(block, pos, skipCollisionCheck, side, placer);
    }

    /** {@code world.notifyBlockOfStateChange(pos, block)}: tells the block at the position that a neighbour changed (1.11: {@code neighborChanged(pos, block, fromPos)}). */
    public static void notifyBlockOfStateChange(Object world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, Block block) {
        ((legacyconnector.v1_12_2.net.minecraft.world.World) world).neighborChanged(pos, block, pos);
    }

    // ------------------------------------------------------------------ other calls 1.11 reshaped

    /** 1.11 renamed ENTITY_EXPERIENCE_ORB_TOUCH to ..._PICKUP. */
    public static final legacyconnector.v1_12_2.net.minecraft.util.SoundEvent ENTITY_EXPERIENCE_ORB_TOUCH = legacyconnector.v1_12_2.net.minecraft.init.SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP;

    /** The stack in the hand of any living entity (a block placer is an entity, not always a player). */
    public static ItemStack heldItem(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity, EnumHand hand) {
        return entity == null || hand == null ? null : out(entity.getHeldItem(hand));
    }

    /** 1.10 {@code sendStatusMessage(message)}: a message above the hotbar. */
    public static void sendStatusMessage(Object player, legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent message) {
        ((EntityPlayer) player).sendStatusMessage(message, true);
    }

    /** {@code ShapelessOreRecipe.getInput()} was an {@code ArrayList<Object>} (a copy: the recipe's ingredients are the shim's). */
    public static java.util.ArrayList<Object> shapelessInput(Object recipe) {
        return new java.util.ArrayList<>(((legacyconnector.v1_12_2.net.minecraftforge.oredict.ShapelessOreRecipe) recipe).getInput());
    }

    /** {@code tab.displayAllRelevantItems(List)}: the list form of 1.11's NonNullList. */
    public static void displayAllRelevantItems(Object tab, List<ItemStack> list) {
        NonNullList<ItemStack> target = list instanceof NonNullList<ItemStack> n ? n : NonNullList.create();
        ((CreativeTabs) tab).displayAllRelevantItems(target);
        if (target != list) list.addAll(target);
    }

    /** {@code stack.getSubCompound(key, create)}. */
    public static NBTTagCompound getSubCompound(Object stack, String key, boolean create) {
        ItemStack s = (ItemStack) stack;
        return create ? s.getOrCreateSubCompound(key) : s.getSubCompound(key);
    }

    public static boolean isShowAdvancedItemTooltips(Object event) {
        return ((legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.ItemTooltipEvent) event).getFlags().isAdvanced();
    }

    /** {@code ForgeHooks.defaultRecipeGetRemainingItems(inventory)}: an array, null where nothing remains. */
    public static ItemStack[] defaultRecipeGetRemainingItems(legacyconnector.v1_12_2.net.minecraft.inventory.InventoryCrafting inventory) {
        return stackArray(legacyconnector.v1_12_2.net.minecraftforge.common.ForgeHooks.defaultRecipeGetRemainingItems(inventory));
    }

    /** {@code BiomeDictionary.registerBiomeType(biome, types)}: 1.11 named it addTypes. */
    public static boolean registerBiomeType(legacyconnector.v1_12_2.net.minecraft.world.biome.Biome biome, legacyconnector.v1_12_2.net.minecraftforge.common.BiomeDictionary.Type[] types) {
        legacyconnector.v1_12_2.net.minecraftforge.common.BiomeDictionary.addTypes(biome, types);
        return true;
    }

    public static legacyconnector.v1_12_2.net.minecraft.world.biome.Biome[] getBiomesForType(legacyconnector.v1_12_2.net.minecraftforge.common.BiomeDictionary.Type type) {
        return legacyconnector.v1_12_2.net.minecraftforge.common.BiomeDictionary.getBiomes(type).toArray(new legacyconnector.v1_12_2.net.minecraft.world.biome.Biome[0]);
    }

    public static legacyconnector.v1_12_2.net.minecraftforge.common.BiomeDictionary.Type[] getTypesForBiome(legacyconnector.v1_12_2.net.minecraft.world.biome.Biome biome) {
        return legacyconnector.v1_12_2.net.minecraftforge.common.BiomeDictionary.getTypes(biome).toArray(new legacyconnector.v1_12_2.net.minecraftforge.common.BiomeDictionary.Type[0]);
    }

    // ------------------------------------------------------------------ skeleton, zombie and guardian types (1.11 split them into classes)

    private static final String MONSTER = "legacyconnector.v1_12_2.net.minecraft.entity.monster.";

    /** {@code skeleton.getSkeletonType()}: derived from the entity class. */
    public static legacyconnector.v1_12_2.net.minecraft.entity.monster.SkeletonType getSkeletonType(Object skeleton) {
        var type = modernType(skeleton);
        if (type == net.minecraft.world.entity.EntityType.WITHER_SKELETON) return legacyconnector.v1_12_2.net.minecraft.entity.monster.SkeletonType.WITHER;
        if (type == net.minecraft.world.entity.EntityType.STRAY) return legacyconnector.v1_12_2.net.minecraft.entity.monster.SkeletonType.STRAY;
        if (skeleton instanceof legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityWitherSkeleton) return legacyconnector.v1_12_2.net.minecraft.entity.monster.SkeletonType.WITHER;
        if (skeleton instanceof legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityStray) return legacyconnector.v1_12_2.net.minecraft.entity.monster.SkeletonType.STRAY;
        return legacyconnector.v1_12_2.net.minecraft.entity.monster.SkeletonType.NORMAL;
    }

    /** {@code skeleton.setSkeletonType(type)}: a vanilla skeleton becomes the modern entity of that type (a mod's own skeleton stays what it is). */
    public static void setSkeletonType(Object skeleton, legacyconnector.v1_12_2.net.minecraft.entity.monster.SkeletonType type) {
        if (type == null || type == getSkeletonType(skeleton)) return;
        become(skeleton, switch (type) {
            case WITHER -> net.minecraft.world.entity.EntityType.WITHER_SKELETON;
            case STRAY -> net.minecraft.world.entity.EntityType.STRAY;
            case NORMAL -> net.minecraft.world.entity.EntityType.SKELETON;
        });
    }

    /** The modern type of a vanilla mob (the one it is about to get when a change is pending); null for a mod's own entity. */
    private static net.minecraft.world.entity.EntityType<?> modernType(Object legacy) {
        return legacy instanceof legacyconnector.v1_12_2.net.minecraft.entity.Entity e && e.mcc$entity != null && !e.mcc$hosted()
                ? org.kylebeep.legacyconnector.core.EntityKinds.typeOf(e.mcc$entity) : null;
    }

    private static void become(Object any, net.minecraft.world.entity.EntityType<? extends net.minecraft.world.entity.Mob> type) {
        Object legacy = legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityHorse.mcc$ownView(any);
        if (modernType(legacy) == null) return;
        var e = (legacyconnector.v1_12_2.net.minecraft.entity.Entity) legacy;
        org.kylebeep.legacyconnector.core.EntityKinds.become(e.mcc$entity, type, fresh -> {
            if (fresh != e.mcc$entity) org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.bind(e, fresh);
            if (e instanceof legacyconnector.v1_12_2.net.minecraft.entity.passive.AbstractHorse h) h.mcc$rebound();
        });
    }

    public static legacyconnector.v1_12_2.net.minecraft.entity.monster.ZombieType getZombieType(Object zombie) {
        if (modernType(zombie) == net.minecraft.world.entity.EntityType.HUSK) return legacyconnector.v1_12_2.net.minecraft.entity.monster.ZombieType.HUSK;
        if (zombie instanceof legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombie z && z.isVillager()) return legacyconnector.v1_12_2.net.minecraft.entity.monster.ZombieType.ofProfession(z.getVillagerType());
        if (zombie instanceof legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityHusk) return legacyconnector.v1_12_2.net.minecraft.entity.monster.ZombieType.HUSK;
        if (zombie instanceof legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombieVillager v)
            return legacyconnector.v1_12_2.net.minecraft.entity.monster.ZombieType.ofProfession(v.getProfession());
        return legacyconnector.v1_12_2.net.minecraft.entity.monster.ZombieType.NORMAL;
    }

    public static void setZombieType(Object zombie, legacyconnector.v1_12_2.net.minecraft.entity.monster.ZombieType type) {
        if (type == null || type == getZombieType(zombie)) return;
        if (type.isVillager()) {
            if (zombie instanceof legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombie z) z.setVillagerType(type.getVillagerCareer());
        } else {
            become(zombie, type == legacyconnector.v1_12_2.net.minecraft.entity.monster.ZombieType.HUSK ? net.minecraft.world.entity.EntityType.HUSK
                    : net.minecraft.world.entity.EntityType.ZOMBIE);
        }
    }

    /** {@code isVillager()} of a zombie, or of 1.10's {@code ZombieType}. */
    public static boolean isZombieVillager(Object zombie) {
        if (zombie instanceof legacyconnector.v1_12_2.net.minecraft.entity.monster.ZombieType type) return type.isVillager();
        return zombie instanceof legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombieVillager
                || zombie instanceof legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombie z && z.isVillager();
    }

    public static boolean isElder(Object guardian) {
        return guardian instanceof legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityElderGuardian
                || modernType(guardian) == net.minecraft.world.entity.EntityType.ELDER_GUARDIAN;
    }

    public static void setElder(Object guardian, boolean elder) {
        if (elder != isElder(guardian)) become(guardian, elder ? net.minecraft.world.entity.EntityType.ELDER_GUARDIAN : net.minecraft.world.entity.EntityType.GUARDIAN);
    }

    /** {@code guardian.setElder()}: the client's form. */
    public static void setElder(Object guardian) {
        setElder(guardian, true);
    }

    /** The horses by their old number; made on use, as no static initialiser of a helper may touch a game class. */
    private static java.util.List<net.minecraft.world.entity.EntityType<? extends net.minecraft.world.entity.animal.horse.AbstractHorse>> horses() {
        return java.util.List.of(net.minecraft.world.entity.EntityType.HORSE, net.minecraft.world.entity.EntityType.DONKEY,
                net.minecraft.world.entity.EntityType.MULE, net.minecraft.world.entity.EntityType.ZOMBIE_HORSE,
                net.minecraft.world.entity.EntityType.SKELETON_HORSE);
    }

    /** 1.8's {@code horse.getHorseType()}: 0 horse, 1 donkey (and llama), 2 mule, 3 zombie horse, 4 skeleton horse. */
    public static int getHorseType(Object horse) {
        var type = modernType(horse);
        if (type == net.minecraft.world.entity.EntityType.LLAMA) return 1;
        int known = type == null ? -1 : horses().indexOf(type);
        return Math.max(known, 0);
    }

    /** {@code horse.setHorseType(type)}: a vanilla horse becomes the modern animal of that kind. */
    public static void setHorseType(Object horse, int type) {
        if (type >= 0 && type < horses().size() && type != getHorseType(horse)) become(horse, horses().get(type));
    }

    /** 1.9 and 1.10: {@code horse.getType()}. */
    public static legacyconnector.v1_12_2.net.minecraft.entity.passive.HorseType horseType(Object horse) {
        return legacyconnector.v1_12_2.net.minecraft.entity.passive.HorseType.getArmorType(getHorseType(horse));
    }

    public static void setHorseType(Object horse, legacyconnector.v1_12_2.net.minecraft.entity.passive.HorseType type) {
        if (type != null) setHorseType(horse, type.getOrdinal());
    }

    /** {@code horse.isChested()}: a donkey or mule that carries a chest (1.11 moved it to the chested horses as hasChest). */
    public static boolean isChested(Object horse) {
        if (horse instanceof legacyconnector.v1_12_2.net.minecraft.entity.passive.AbstractChestHorse c) return c.hasChest();
        return chested(horse) instanceof net.minecraft.world.entity.animal.horse.AbstractChestedHorse c && c.hasChest();
    }

    /** {@code horse.setChested(chested)}: 1.10.2 kept the flag of a horse that cannot carry a chest too, but never showed it. */
    public static void setChested(Object horse, boolean chested) {
        if (horse instanceof legacyconnector.v1_12_2.net.minecraft.entity.passive.AbstractChestHorse c) c.setChested(chested);
        else if (chested(horse) instanceof net.minecraft.world.entity.animal.horse.AbstractChestedHorse c) c.setChest(chested);
    }

    private static net.minecraft.world.entity.Entity chested(Object horse) {
        return horse instanceof legacyconnector.v1_12_2.net.minecraft.entity.Entity e && !e.mcc$hosted() ? e.mcc$entity : null;
    }

    // ------------------------------------------------------------------ banners

    /** {@code EnumBannerPattern.getPatternID()}: the short pattern hash, 1.11's {@code BannerPattern.getHashname()}. */
    public static String bannerPatternId(Object pattern) {
        return ((legacyconnector.v1_12_2.net.minecraft.tileentity.BannerPattern) pattern).getHashname();
    }

    /** {@code banner.setItemValues(stack)}: the 1.10 form without the "is the item a pattern" flag. */
    public static void bannerSetItemValues(Object banner, ItemStack stack) {
        ((legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityBanner) banner).setItemValues(stack, false);
    }

    /** {@code TileEntityBanner.setBaseColorAndPatterns(tag, baseColor, patterns)}: writes the banner NBT (Base, Patterns). */
    public static void setBaseColorAndPatterns(NBTTagCompound tag, int baseColor, legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList patterns) {
        tag.setInteger("Base", baseColor);
        if (patterns != null) tag.setTag("Patterns", patterns);
    }

    // ------------------------------------------------------------------ world providers

    /** {@code provider.hasNoSky = value}: one field until 1.11 split it into {@code nether} (the old field's id) and {@code hasSkyLight}. */
    public static void setNoSky(legacyconnector.v1_12_2.net.minecraft.world.WorldProvider provider, boolean noSky) {
        provider.mcc$setNoSky(noSky);
    }

    // ------------------------------------------------------------------ FluidUtil (a stack, null for "nothing", where 1.11 has a FluidActionResult)

    private static ItemStack resultOf(legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidActionResult result) {
        return result.isSuccess() ? out(result.getResult()) : null;
    }

    /** 1.10 changed the given stack itself. */
    private static void become(ItemStack stack, ItemStack now) {
        if (now == stack) return;
        if (now == null || now.isEmpty()) stack.setCount(0);
        else stack.mcc$become(now.serializeNBT());
    }

    /** {@code FluidUtil.getFluidHandler(stack)}: a handler that works on the stack itself (1.11: on a copy it hands back as the container). */
    public static legacyconnector.v1_12_2.net.minecraftforge.fluids.capability.IFluidHandler fluidHandlerOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        var cap = legacyconnector.v1_12_2.net.minecraftforge.fluids.capability.CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY;
        if (cap != null && stack.hasCapability(cap, null)) {
            var own = stack.getCapability(cap, null);
            if (own != null) return own;
        }
        return legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidUtil.getFluidHandler(stack) == null ? null : new StackFluidHandler(stack);
    }

    private record StackFluidHandler(ItemStack stack) implements legacyconnector.v1_12_2.net.minecraftforge.fluids.capability.IFluidHandler {
        private legacyconnector.v1_12_2.net.minecraftforge.fluids.capability.IFluidHandlerItem handler() {
            // on a copy: what it did reaches the stack through become, once
            return stack.isEmpty() ? null : legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidUtil.getFluidHandler(
                    legacyconnector.v1_12_2.net.minecraftforge.items.ItemHandlerHelper.copyStackWithSize(stack, 1));
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraftforge.fluids.capability.IFluidTankProperties[] getTankProperties() {
            var h = handler();
            return h == null ? new legacyconnector.v1_12_2.net.minecraftforge.fluids.capability.IFluidTankProperties[0] : h.getTankProperties();
        }

        @Override
        public int fill(legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack resource, boolean doFill) {
            var h = stack.getCount() == 1 ? handler() : null;
            if (h == null) return 0;
            int filled = h.fill(resource, doFill);
            if (doFill && filled > 0) become(stack, h.getContainer());
            return filled;
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack drain(legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack resource, boolean doDrain) {
            var h = stack.getCount() == 1 ? handler() : null;
            if (h == null) return null;
            var drained = h.drain(resource, doDrain);
            if (doDrain && drained != null) become(stack, h.getContainer());
            return drained;
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack drain(int maxDrain, boolean doDrain) {
            var h = stack.getCount() == 1 ? handler() : null;
            if (h == null) return null;
            var drained = h.drain(maxDrain, doDrain);
            if (doDrain && drained != null) become(stack, h.getContainer());
            return drained;
        }
    }

    public static ItemStack tryFillContainer(ItemStack container, legacyconnector.v1_12_2.net.minecraftforge.fluids.capability.IFluidHandler source, int max, EntityPlayer player, boolean doFill) {
        return resultOf(legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidUtil.tryFillContainer(in(container), source, max, player, doFill));
    }

    public static ItemStack tryEmptyContainer(ItemStack container, legacyconnector.v1_12_2.net.minecraftforge.fluids.capability.IFluidHandler target, int max, EntityPlayer player, boolean doDrain) {
        return resultOf(legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidUtil.tryEmptyContainer(in(container), target, max, player, doDrain));
    }

    public static boolean tryFillContainerAndStow(ItemStack container, legacyconnector.v1_12_2.net.minecraftforge.fluids.capability.IFluidHandler source,
            legacyconnector.v1_12_2.net.minecraftforge.items.IItemHandler inventory, int max, EntityPlayer player) {
        return stowed(container, legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidUtil.tryFillContainerAndStow(in(container), source, inventory, max, player));
    }

    public static boolean tryEmptyContainerAndStow(ItemStack container, legacyconnector.v1_12_2.net.minecraftforge.fluids.capability.IFluidHandler target,
            legacyconnector.v1_12_2.net.minecraftforge.items.IItemHandler inventory, int max, EntityPlayer player) {
        return stowed(container, legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidUtil.tryEmptyContainerAndStow(in(container), target, inventory, max, player));
    }

    public static boolean interactWithFluidHandler(ItemStack container, legacyconnector.v1_12_2.net.minecraftforge.fluids.capability.IFluidHandler handler, EntityPlayer player) {
        return stowed(container, legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidUtil.interactWithFluidHandler(in(container), handler, player));
    }

    private static boolean stowed(ItemStack container, legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidActionResult result) {
        if (!result.isSuccess()) return false;
        become(container, result.getResult());
        return true;
    }

    public static ItemStack tryPickUpFluid(ItemStack container, EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
            legacyconnector.v1_12_2.net.minecraft.util.EnumFacing side) {
        return resultOf(legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidUtil.tryPickUpFluid(in(container), player, world, pos, side));
    }

    /** The fluid's block was placed; the caller drained its container itself. */
    public static boolean tryPlaceFluid(EntityPlayer player, legacyconnector.v1_12_2.net.minecraft.world.World world, legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack fluid, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        if (fluid == null || fluid.amount <= 0) return false;
        return legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidUtil.tryPlaceFluid(player, world, pos, new legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidTank(fluid.copy(), fluid.amount), fluid);
    }

    /**
     * {@code player.interact(entity, stack, hand)}: the click was made with the stack passed, 1.12's {@code interactOn} takes the held one. A stack that is not
     * the held one is in the hand for the call; what the entity put there instead (a filled bucket) stays, what it gave to the inventory goes beside the held stack ({@code LentHand}). Unlike 1.10.2, listeners see the passed stack as the held one,
     * and in creative its count is restored too. The game's stacks are compared, not the legacy objects: one stack may have several of those (an item hook's and the slot's),
     * and the hosted mob that is clicked writes the slots back, after which the hand answers a new one. The passed object stands for the stack in the hand
     * during the call, so it holds what the click left of it.
     */
    public static legacyconnector.v1_12_2.net.minecraft.util.EnumActionResult interact(Object player, legacyconnector.v1_12_2.net.minecraft.entity.Entity entity, ItemStack stack, EnumHand hand) {
        EntityPlayer p = (EntityPlayer) player;
        ItemStack used = in(stack);
        if (used == p.getHeldItem(hand)) return p.interactOn(entity, hand);
        var modern = p.mcc$player();
        var side = hand == EnumHand.OFF_HAND ? net.minecraft.world.InteractionHand.OFF_HAND : net.minecraft.world.InteractionHand.MAIN_HAND;
        org.kylebeep.legacyconnector.v1_12_2.entity.LiveStacks1122.flushAll(); // what the mod changed in the held stack is in the slot
        var held = modern.getItemInHand(side);
        var passed = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModernLive(used);
        if (passed == held || passed.isEmpty() && held.isEmpty()) return p.interactOn(entity, hand);
        if (!passed.isEmpty() && used.mcc$backing() != passed) org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.bind(used, passed);
        modern.setItemInHand(side, passed);
        var slot = side == net.minecraft.world.InteractionHand.OFF_HAND ? net.minecraft.world.entity.EquipmentSlot.OFFHAND : net.minecraft.world.entity.EquipmentSlot.MAINHAND;
        Runnable back = org.kylebeep.legacyconnector.v1_12_2.entity.LiveStacks1122.lend(modern, slot,
                new org.kylebeep.legacyconnector.v1_12_2.entity.LiveStacks1122.Equipment(modern, slot), used, passed);
        var loan = org.kylebeep.legacyconnector.v1_12_2.entity.LentHand.of(modern, side, held, passed);
        try {
            return p.interactOn(entity, hand);
        } finally {
            loan.close();
            org.kylebeep.legacyconnector.v1_12_2.entity.LiveStacks1122.flushAll();
            var after = modern.getItemInHand(side);
            if (after == passed || after.isEmpty()) {
                modern.setItemInHand(side, loan.held());
                back.run();
            }
        }
    }

    /** The name function of an {@code ItemMultiTexture}, a Guava one up to 1.10.2. */
    public static legacyconnector.v1_12_2.net.minecraft.item.ItemMultiTexture.Mapper mapper(com.google.common.base.Function<ItemStack, String> names) {
        return stack -> names.apply(stack);
    }

    /** {@code CreativeTabs.getTabIconItem()} answered the item up to 1.10.2, 1.11 a stack of it. */
    public static legacyconnector.v1_12_2.net.minecraft.item.Item tabIconItem(legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs tab) {
        legacyconnector.v1_12_2.net.minecraft.item.ItemStack icon = tab.createIcon();
        return icon == null || icon.isEmpty() ? null : icon.getItem();
    }
}
