package legacyconnector.v1_12_2.net.minecraftforge.items;

import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityDispenser;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityHopper;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** Forge's item handler hooks into vanilla's hoppers and droppers (mods' droppers call them to insert into item handlers). */
public class VanillaInventoryCodeHooks {
    /**
     * A dropper pushing one item of a slot into the item handler it faces: false when there is one (the item went in or stayed),
     * true when there is none and the dropper should drop the item instead.
     */
    public static boolean dropperInsertHook(World world, BlockPos pos, TileEntityDispenser dropper, int slot, ItemStack stack) {
        EnumFacing facing = EnumFacing.byIndex(dropper.getBlockMetadata() & 7);
        BlockPos targetPos = pos.offset(facing);
        TileEntity target = world.getTileEntity(targetPos);
        if (target == null) return true;
        EnumFacing side = facing.getOpposite();
        IItemHandler handler = target.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, side)
                ? target.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, side) : null;
        if (handler == null) return true;
        ItemStack dispensed = stack.copy();
        dispensed.setCount(1);
        ItemStack remainder = ItemHandlerHelper.insertItem(handler, dispensed, false);
        if (remainder.isEmpty()) {
            remainder = stack.copy();
            remainder.shrink(1);
        } else {
            remainder = stack.copy();
        }
        dropper.setInventorySlotContents(slot, remainder);
        return false;
    }

    /**
     * A hopper pushing one item into the item handler it faces: true when one went in. Without a handler, or when it took nothing, the hopper goes on to
     * the inventory there; a hopper of a mod up to 1.10.2 did not, see {@link #insertHook(legacyconnector.v1_12_2.net.minecraft.tileentity.IHopper, EnumFacing)}.
     */
    public static boolean insertHook(TileEntityHopper hopper) {
        EnumFacing facing = EnumFacing.byIndex(hopper.getBlockMetadata() & 7);
        if (org.kylebeep.legacyconnector.v1_12_2.bridge.HopperPush1122.handlerDecides(org.kylebeep.legacyconnector.util.LegacyCallers.sourceVersion(hopper.getClass()))) {
            return insertHook(hopper, facing);
        }
        var front = inFront(hopper, facing);
        if (front == null || isFull(front.getLeft())) return false;
        for (int i = 0; i < hopper.getSizeInventory(); i++) {
            if (hopper.getStackInSlot(i).isEmpty()) continue;
            ItemStack before = hopper.getStackInSlot(i).copy();
            if (put(hopper, front.getRight(), front.getLeft(), hopper.decrStackSize(i, 1)).isEmpty()) return true;
            hopper.setInventorySlotContents(i, before);
        }
        return false;
    }

    /** The form up to 1.10.2: true whenever there is a handler, whether it took an item or not. */
    public static boolean insertHook(legacyconnector.v1_12_2.net.minecraft.tileentity.IHopper hopper, EnumFacing facing) {
        var front = inFront(hopper, facing);
        if (front == null) return false;
        for (int i = 0; i < hopper.getSizeInventory(); i++) {
            ItemStack held = hopper.getStackInSlot(i);
            if (held.isEmpty()) continue;
            ItemStack one = held.copy();
            one.setCount(1);
            if (ItemHandlerHelper.insertItem(front.getLeft(), one, true).isEmpty()) {
                ItemHandlerHelper.insertItem(front.getLeft(), hopper.decrStackSize(i, 1), false);
                hopper.markDirty();
                return true;
            }
        }
        return true;
    }

    private static org.apache.commons.lang3.tuple.Pair<IItemHandler, Object> inFront(legacyconnector.v1_12_2.net.minecraft.tileentity.IHopper hopper, EnumFacing facing) {
        return getItemHandler(hopper.getWorld(), hopper.getXPos() + facing.getXOffset(), hopper.getYPos() + facing.getYOffset(), hopper.getZPos() + facing.getZOffset(),
                facing.getOpposite());
    }

    private static boolean isFull(IItemHandler handler) {
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack held = handler.getStackInSlot(slot);
            if (held.isEmpty() || held.getCount() != held.getMaxStackSize()) return false;
        }
        return true;
    }

    private static boolean isEmpty(IItemHandler handler) {
        for (int slot = 0; slot < handler.getSlots(); slot++) if (handler.getStackInSlot(slot).getCount() > 0) return false;
        return true;
    }

    /** Slot by slot; an empty hopper that gets its first item waits its eight ticks, one less when it has ticked already. */
    private static ItemStack put(TileEntityHopper source, Object destination, IItemHandler handler, ItemStack stack) {
        for (int slot = 0; slot < handler.getSlots() && !stack.isEmpty(); slot++) {
            ItemStack inSlot = handler.getStackInSlot(slot);
            if (!handler.insertItem(slot, stack, true).isEmpty()) continue;
            boolean wasEmpty = isEmpty(handler);
            boolean moved = false;
            if (inSlot.isEmpty()) {
                handler.insertItem(slot, stack, false);
                stack = ItemStack.EMPTY;
                moved = true;
            } else if (ItemHandlerHelper.canItemStacksStack(inSlot, stack)) {
                int count = stack.getCount();
                stack = handler.insertItem(slot, stack, false);
                moved = count < stack.getCount();
            }
            if (moved && wasEmpty && destination instanceof TileEntityHopper hopper && !hopper.mayTransfer()) {
                hopper.setTransferCooldown(8 - (hopper.getLastUpdateTime() >= source.getLastUpdateTime() ? 1 : 0));
            }
        }
        return stack;
    }

    /** The item handler (and its tile entity) of the block at a position on the given side, or null when it has none. */
    public static org.apache.commons.lang3.tuple.Pair<IItemHandler, Object> getItemHandler(World worldIn, double x, double y, double z, EnumFacing side) {
        if (worldIn == null) return null;
        TileEntity te = worldIn.getTileEntity(new BlockPos(x, y, z));
        if (te == null || !te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, side)) return null;
        IItemHandler handler = te.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, side);
        return handler == null ? null : org.apache.commons.lang3.tuple.ImmutablePair.of(handler, te);
    }

    /**
     * A hopper pulling one item out of the item handler above it: null when there is none (the hopper then looks for an inventory itself),
     * else whether an item moved.
     */
    public static Boolean extractHook(legacyconnector.v1_12_2.net.minecraft.tileentity.IHopper dest) {
        var above = getItemHandler(dest.getWorld(), dest.getXPos(), dest.getYPos() + 1.0D, dest.getZPos(), EnumFacing.DOWN);
        if (above == null) return null;
        IItemHandler source = above.getLeft();
        for (int from = 0; from < source.getSlots(); from++) {
            ItemStack offered = source.extractItem(from, 1, true);
            if (offered.isEmpty()) continue;
            for (int to = 0; to < dest.getSizeInventory(); to++) {
                if (!dest.isItemValidForSlot(to, offered)) continue;
                ItemStack held = dest.getStackInSlot(to);
                boolean room = held.isEmpty() || held.getCount() < Math.min(held.getMaxStackSize(), dest.getInventoryStackLimit())
                        && ItemHandlerHelper.canItemStacksStack(offered, held);
                if (!room) continue;
                ItemStack taken = source.extractItem(from, 1, false);
                if (held.isEmpty()) {
                    dest.setInventorySlotContents(to, taken);
                } else {
                    held.grow(1);
                    dest.setInventorySlotContents(to, held);
                }
                dest.markDirty();
                return true;
            }
        }
        return false;
    }
}
