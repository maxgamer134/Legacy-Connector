package org.kylebeep.legacyconnector.compat.forestry.machines;

import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTBase;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList;

/** Reading and writing what Forestry 4's tile entities saved. */
final class Parts {
    private static final Set<String> PLACE = Set.of("id", "x", "y", "z");

    private Parts() {}

    /** Everything but a tile entity's own id and place. */
    static void copy(NBTTagCompound from, NBTTagCompound to) {
        for (Object key : from.getKeySet()) {
            String name = (String) key;
            if (!PLACE.contains(name)) to.setTag(name, (NBTBase) from.getTag(name));
        }
    }

    /** Forestry 4's {@code InventoryAdapter}: a list of items, each with the number of its slot. */
    static void readItems(NBTTagCompound tag, String name, ItemStack[] slots) {
        java.util.Arrays.fill(slots, null);
        NBTTagList list = tag.getTagList(name, 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound one = list.getCompoundTagAt(i);
            int slot = one.getByte("Slot");
            if (slot >= 0 && slot < slots.length) slots[slot] = ItemStack.loadItemStackFromNBT(one);
        }
    }

    static void writeItems(NBTTagCompound tag, String name, ItemStack[] slots) {
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] == null) continue;
            NBTTagCompound one = new NBTTagCompound();
            one.setByte("Slot", (byte) i);
            slots[i].writeToNBT(one);
            list.appendTag(one);
        }
        tag.setTag(name, list);
    }

    /** Forestry 4's {@code TankManager}: a list of the tanks that hold something, each with its number. */
    static void readTank(NBTTagCompound tag, legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidTank tank) {
        tank.setFluid(null);
        NBTTagList list = tag.getTagList("tanks", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound one = list.getCompoundTagAt(i);
            if (one.getByte("tank") == 0) tank.setFluid(legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack.loadFluidStackFromNBT(one));
        }
    }

    static void writeTank(NBTTagCompound tag, legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidTank tank) {
        NBTTagList list = new NBTTagList();
        if (tank.getFluid() != null) {
            NBTTagCompound one = new NBTTagCompound();
            one.setByte("tank", (byte) 0);
            tank.getFluid().writeToNBT(one);
            list.appendTag(one);
        }
        tag.setTag("tanks", list);
    }
}
