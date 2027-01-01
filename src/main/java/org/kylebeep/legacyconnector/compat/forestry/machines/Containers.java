package org.kylebeep.legacyconnector.compat.forestry.machines;

import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.PlayerCapabilities;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidContainerRegistry;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidTank;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.IFluidContainerItem;

/** Forestry 4's {@code FluidHelper}: fluid containers in the slots of a machine and in a player's hand. */
final class Containers {
    /** What an {@link IFluidContainerItem} takes or gives at a time. */
    private static final int AT_ONCE = 1000;

    private Containers() {}

    static FluidStack fluidIn(ItemStack stack) {
        if (stack == null) return null;
        return stack.getItem() instanceof IFluidContainerItem c ? c.getFluid(stack) : FluidContainerRegistry.getFluidForFilledItem(stack);
    }

    static int capacity(Fluid fluid, ItemStack stack) {
        if (stack == null) return 0;
        if (stack.getItem() instanceof IFluidContainerItem c) return c.getCapacity(stack);
        return fluid == null ? FluidContainerRegistry.getContainerCapacity(stack) : FluidContainerRegistry.getContainerCapacity(new FluidStack(fluid, 1000), stack);
    }

    /** One of these filled, or null when it does not take the fluid. */
    static ItemStack filled(FluidStack fluid, ItemStack stack) {
        if (fluid == null || stack == null) return null;
        if (stack.getItem() instanceof IFluidContainerItem c) {
            ItemStack one = one(stack);
            return c.fill(one, fluid, true) > 0 ? one : null;
        }
        return FluidContainerRegistry.fillFluidContainer(fluid, one(stack));
    }

    /** One of these after {@code amount} was taken out; null when nothing is left of it. The stack itself when it cannot be emptied that far. */
    private static ItemStack drained(ItemStack stack, int amount) {
        if (amount == 0) return stack;
        if (stack.getItem() instanceof IFluidContainerItem c) {
            ItemStack one = one(stack);
            c.drain(one, amount, true);
            return size(one) > 0 ? one : null;
        }
        int holds = FluidContainerRegistry.getContainerCapacity(stack);
        return holds <= 0 ? null : amount < holds ? stack : FluidContainerRegistry.drainFluidContainer(stack);
    }

    private static ItemStack one(ItemStack stack) {
        ItemStack one = stack.copy();
        ItemStack.mcc$set$stackSize(one, 1);
        return one;
    }

    static int size(ItemStack stack) {
        return stack == null ? 0 : ItemStack.mcc$get$stackSize(stack);
    }

    static boolean same(ItemStack a, ItemStack b) {
        return a.isItemEqual(b) && ItemStack.areItemStackTagsEqual(a, b);
    }

    /** Fills a container of slot {@code in} from the tank: a full one goes to {@code out}, one that takes more stays. */
    static boolean fill(FluidTank tank, IInventory inventory, int in, int out, Fluid fluid, boolean really) {
        ItemStack input = inventory.getStackInSlot(in);
        if (input == null || fluid == null) return false;
        ItemStack output = inventory.getStackInSlot(out);
        int capacity = capacity(fluid, input);
        if (capacity <= 0) return false;
        int amount = input.getItem() instanceof IFluidContainerItem ? Math.min(AT_ONCE, capacity) : capacity;
        FluidStack there = tank.getFluid() != null && tank.getFluid().getFluid() == fluid ? tank.drain(amount, false) : null;
        if (there == null || there.amount == 0) return false;
        ItemStack filled = filled(there, input);
        FluidStack holds = fluidIn(filled);
        if (holds == null) return false;
        boolean full = holds.amount >= capacity;
        if (full ? output != null && (size(output) >= output.getMaxStackSize() || !same(filled, output)) : size(input) > 1) return false;
        if (!really) return true;
        FluidStack before = fluidIn(input);
        tank.drain(before == null ? there.amount : Math.max(0, holds.amount - before.amount), true);
        if (!full) {
            inventory.setInventorySlotContents(in, filled);
            return true;
        }
        if (output == null) inventory.setInventorySlotContents(out, filled);
        else ItemStack.mcc$set$stackSize(output, size(output) + 1);
        inventory.decrStackSize(in, 1);
        return true;
    }

    /** Empties a container of the slot into the tank; the empty container stays in the slot, a capsule is gone. */
    static boolean drain(FluidTank tank, IInventory inventory, int slot) {
        ItemStack input = inventory.getStackInSlot(slot);
        FluidStack holds = fluidIn(input);
        if (holds == null) return false;
        holds = holds.copy();
        if (input.getItem() instanceof IFluidContainerItem && holds.amount > AT_ONCE) holds.amount = AT_ONCE;
        int taken = tank.fill(holds, false);
        ItemStack left = drained(input, taken);
        if (left != null && size(left) == size(input) && same(left, input)) return false;
        if (left != null && oneWay(left)) left = null;
        if (left != null && size(input) != 1) return false; // no room for it
        tank.fill(holds, true);
        if (left != null) inventory.setInventorySlotContents(slot, left);
        else inventory.decrStackSize(slot, 1);
        return true;
    }

    /** Forestry's can, wax capsule and refractory capsule are used up. */
    private static boolean oneWay(ItemStack empty) {
        var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(empty.mcc$modern().getItem());
        return id.getNamespace().equals("forestry") && switch (id.getPath()) {
            case "can", "wax_capsule", "refractory_capsule" -> true;
            default -> false;
        };
    }

    /** A container in the hand of a player who clicks the machine: emptied into the tank, or filled from it. */
    static boolean click(FluidTank tank, EntityPlayer player, boolean mayDrain) {
        ItemStack held = player.inventory.getCurrentItem();
        if (held == null) return false;
        FluidStack holds = fluidIn(held);
        if (holds != null) {
            int taken = tank.fill(holds, false);
            if (taken == 0) return false;
            ItemStack left = drained(held, taken);
            if (left != null && size(left) == size(held) && same(left, held)) return false;
            tank.fill(new FluidStack(holds, left == null || fluidIn(left) == null ? holds.amount : taken), true);
            if (!PlayerCapabilities.mcc$get$isCreativeMode(player.capabilities)) give(player, held, left);
            return true;
        }
        if (!mayDrain || tank.getFluid() == null) return false;
        ItemStack filled = filled(tank.getFluid(), held);
        FluidStack got = fluidIn(filled);
        if (got == null || tank.getFluidAmount() < got.amount) return false;
        int amount = got.amount;
        if (!PlayerCapabilities.mcc$get$isCreativeMode(player.capabilities)) give(player, held, filled);
        tank.drain(amount, true);
        return true;
    }

    private static void give(EntityPlayer player, ItemStack held, ItemStack instead) {
        int slot = InventoryPlayer.mcc$get$currentItem(player.inventory);
        if (size(held) > 1) {
            player.inventory.decrStackSize(slot, 1);
            if (instead != null && !player.inventory.addItemStackToInventory(instead)) player.dropPlayerItemWithRandomChoice(instead, false);
        } else {
            player.inventory.setInventorySlotContents(slot, instead);
        }
        EntityPlayer.mcc$get$inventoryContainer(player).detectAndSendChanges();
    }
}
