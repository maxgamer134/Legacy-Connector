package org.kylebeep.legacyconnector.compat.forestry.machines;

import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;

/** IndustrialCraft 2's energy buffer of a machine ({@code BasicSink}, {@code BasicSource}). */
interface EuStore {
    double stored();

    double free();

    void capacity(int eu);

    boolean canUse(double eu);

    boolean use(double eu);

    void add(double eu);

    /** Takes energy out of an item in the machine. */
    void discharge(ItemStack stack, int most);

    /** Joins IC2's energy net in the first tick. */
    void tick();

    void invalidate();

    void unload();

    void read(NBTTagCompound tag);

    void write(NBTTagCompound tag);

    /** What the window shows, on the client. */
    void show(double eu);
}
