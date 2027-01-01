package org.kylebeep.legacyconnector.compat.mekanism;

import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.StringRepresentable;

/** Mekanism 10.4's {@code ChemicalType} (1.20.1); 10.7 merged the four kinds ({@link ChemicalKind}). */
public enum ChemicalType implements StringRepresentable {
    GAS("gas"), INFUSION("infuse_type"), PIGMENT("pigment"), SLURRY("slurry");

    private final String name;

    ChemicalType(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return name;
    }

    ChemicalKind kind() {
        return ChemicalKind.values()[ordinal()];
    }

    public boolean isInstance(Chemical chemical) {
        return kind().matches(chemical);
    }

    public void write(CompoundTag nbt) {
        nbt.putString("chemicalType", name);
    }

    public static ChemicalType fromString(String name) {
        for (ChemicalType t : values()) if (t.name.equals(name)) return t;
        return null;
    }

    public static ChemicalType fromNBT(CompoundTag nbt) {
        return nbt != null && nbt.contains("chemicalType", 8) ? fromString(nbt.getString("chemicalType")) : null;
    }

    public static ChemicalType getTypeFor(Chemical chemical) {
        return values()[ChemicalKind.of(chemical).ordinal()];
    }

    public static ChemicalType getTypeFor(ChemicalStack stack) {
        return getTypeFor(stack.getChemical());
    }
}
