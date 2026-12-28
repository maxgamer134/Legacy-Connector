package org.kylebeep.legacyconnector.compat.backport;

import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge;

/**
 * Et Futurum's shulker box is one block: its tile entity says whether it is the plain one or an iron, gold, ... one (Iron Chest), and its colour. The metal ones
 * are the mod's own and need its block, so the block stays registered; the plain one, in all colours, is the game's.
 */
public final class BackportBoxes {
    static final String NAME = "etfuturum:shulker_box", UPGRADE = "etfuturum:shulker_box_upgrade";
    private static final Identifier ID = Identifier.parse(NAME);
    /** The upgrades that fit a plain box, by their damage: iron and copper ({@code ItemShulkerBoxUpgrade}), as the box's type ({@code ShulkerBoxType}). */
    private static final int[] UPGRADES = {1, 4};

    private BackportBoxes() {}

    static boolean on() {
        return BackportSwitches.replaced("etfuturum", "enableShulkerBoxes");
    }

    private static Block block(int colour) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(BackportSwitches.box(colour)));
    }

    // ------------------------------------------------------------------ saved worlds

    /** The game's box for a saved tile entity, or null for a metal one, which stays. */
    static BlockState state(CompoundTag tile) {
        if (tile == null || !on() || tile.getByteOr("Type", (byte) 0) != 0) return null;
        return block(tile.getByteOr("Color", (byte) 0)).defaultBlockState().setValue(ShulkerBoxBlock.FACING, Direction.from3DDataValue(tile.getByteOr("Facing", (byte) 0)));
    }

    /** The game's item for a saved box with this tag, or null for a metal one. */
    static Identifier item(CompoundTag data) {
        return on() && data.getByteOr("Type", (byte) 0) == 0 ? BuiltInRegistries.ITEM.getKey(block(data.getByteOr("Color", (byte) 0)).asItem()) : null;
    }

    /** The contents of a box in the inventory go from the mod's tag to the game's component. */
    static void contents(CompoundTag components, CompoundTag data, HolderLookup.Provider registries) {
        ListTag old = BackportTiles.items(org.kylebeep.legacyconnector.core.OldNbt.list(data, "Items", Tag.TAG_COMPOUND), registries), out = new ListTag();
        for (int i = 0; i < old.size(); i++) {
            CompoundTag item = old.getCompoundOrEmpty(i), slot = new CompoundTag();
            slot.putInt("slot", item.getByteOr("Slot", (byte) 0));
            item.remove("Slot");
            slot.put("item", item);
            out.add(slot);
        }
        if (!out.isEmpty()) components.put("minecraft:container", out);
        for (String key : new String[] {"Type", "Color", "Items"}) data.remove(key);
    }

    // ------------------------------------------------------------------ in the game

    /** Whether this is the mod's plain box, which nothing hands out any more. */
    public static boolean plain(net.minecraft.world.item.ItemStack stack) {
        return on() && modBox(stack.getItem()) && data(stack).getByteOr("Type", (byte) 0) == 0;
    }

    private static CompoundTag data(net.minecraft.world.item.ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    /** What a recipe makes: the game's box in place of the mod's plain one. */
    public static net.minecraft.world.item.ItemStack result(net.minecraft.world.item.ItemStack stack) {
        return plain(stack) ? new net.minecraft.world.item.ItemStack(block(data(stack).getByteOr("Color", (byte) 0)), stack.getCount()) : stack;
    }

    private static boolean modBox(Item item) {
        return ID.equals(BuiltInRegistries.ITEM.getKey(item));
    }

    /** The mod lets no box into a box; the game asks the item, and a metal box is no box of the game's. */
    public static boolean fitsInBox(Item item) {
        return !(on() && modBox(item));
    }

    public static void register() {
        if (on()) NeoForge.EVENT_BUS.addListener(EventPriority.LOW, BackportBoxes::click);
    }

    /** {@code BlockShulkerBox.onBlockActivated} for a plain box, which is the game's now: an upgrade in the hand makes it an iron or copper one. */
    private static void click(PlayerInteractEvent.RightClickBlock e) {
        Player player = e.getEntity();
        if (e.isCanceled() || e.getUseBlock().isFalse() || e.getHand() != InteractionHand.MAIN_HAND || player.isShiftKeyDown() || player.isSpectator()) return;
        if (!(e.getLevel().getBlockState(e.getPos()).getBlock() instanceof ShulkerBoxBlock)) return;
        ItemStack held = ItemStack.mcc$wrap(player.getMainHandItem());
        if (held == null || !UPGRADE.equals(ItemBridge.nameOf(held.getItem()))) return;
        int damage = held.getItemDamage();
        if (damage < 0 || damage >= UPGRADES.length) return; // an upgrade for a metal box: the box opens
        if (e.getLevel() instanceof ServerLevel level) {
            if (!upgrade(level, e.getPos(), player, UPGRADES[damage])) return;
            if (!player.getAbilities().instabuild) player.getMainHandItem().shrink(1);
        }
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.SUCCESS);
    }

    private static boolean upgrade(ServerLevel level, BlockPos pos, Player player, int type) {
        if (!(level.getBlockEntity(pos) instanceof ShulkerBoxBlockEntity box) || !BuiltInRegistries.BLOCK.containsKey(ID)) return false;
        box.unpackLootTable(player);
        BlockState was = level.getBlockState(pos);
        CompoundTag saved = box.saveWithFullMetadata(level.registryAccess());
        net.minecraft.world.item.ItemStack[] items = new net.minecraft.world.item.ItemStack[box.getContainerSize()];
        for (int i = 0; i < items.length; i++) items[i] = box.getItem(i).copy();
        box.clearContent();
        level.setBlock(pos, BuiltInRegistries.BLOCK.getValue(ID).defaultBlockState(), Block.UPDATE_ALL);
        World world = World.mcc$wrap(level);
        TileEntity tile = world.getTileEntity(pos.getX(), pos.getY(), pos.getZ());
        if (!(tile instanceof IInventory inventory)) {
            level.setBlock(pos, was, Block.UPDATE_ALL);
            if (level.getBlockEntity(pos) instanceof ShulkerBoxBlockEntity back) back.loadWithComponents(saved, level.registryAccess());
            return false;
        }
        NBTTagCompound nbt = new NBTTagCompound();
        tile.writeToNBT(nbt);
        nbt.setByte("Type", (byte) type);
        nbt.setByte("Color", (byte) BackportSwitches.boxColour(BuiltInRegistries.BLOCK.getKey(was.getBlock()).getPath()));
        nbt.setByte("Facing", (byte) was.getValue(ShulkerBoxBlock.FACING).get3DDataValue());
        if (box.getCustomName() != null) nbt.setString("CustomName", box.getCustomName().getString());
        tile.readFromNBT(nbt);
        for (int i = 0; i < items.length; i++) if (!items[i].isEmpty()) inventory.setInventorySlotContents(i, ItemStack.mcc$wrap(items[i]));
        tile.markDirty();
        world.markBlockForUpdate(pos.getX(), pos.getY(), pos.getZ());
        return true;
    }
}
