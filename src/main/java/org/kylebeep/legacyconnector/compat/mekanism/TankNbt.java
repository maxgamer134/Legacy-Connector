package org.kylebeep.legacyconnector.compat.mekanism;

import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalTank;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** What 10.4's {@code IChemicalTank} (1.20.1) could do and 10.7's does otherwise: its NBT needed no registries. */
public final class TankNbt {
    private TankNbt() {}

    /** {@code serializeNBT()}. */
    public static CompoundTag write(IChemicalTank tank) {
        CompoundTag nbt = new CompoundTag();
        if (!tank.isEmpty()) nbt.put("stored", ChemicalCompat.write(tank.getStack(), new CompoundTag()));
        return nbt;
    }

    /** {@code deserializeNBT(nbt)}: a tank saved empty leaves the tank as it is, as in 10.4. */
    public static void read(IChemicalTank tank, CompoundTag nbt) {
        if (nbt.contains("stored", Tag.TAG_COMPOUND)) tank.setStackUnchecked(ChemicalCompat.readFromNBT(nbt.getCompound("stored")));
    }

    public static ChemicalStack emptyStack(IChemicalTank tank) {
        return ChemicalStack.EMPTY;
    }

    public static ChemicalStack createStack(IChemicalTank tank, ChemicalStack stored, long size) {
        Chemical chemical = ChemicalCompat.chemical(stored);
        return new ChemicalStack(chemical, size);
    }
}
