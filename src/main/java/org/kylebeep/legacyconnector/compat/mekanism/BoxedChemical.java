package org.kylebeep.legacyconnector.compat.mekanism;

import java.util.Objects;
import mekanism.api.MekanismAPI;
import mekanism.api.chemical.Chemical;
import mekanism.api.text.IHasTextComponent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;

/** Mekanism 10.4's {@code BoxedChemical} (1.20.1): a chemical of any kind with its kind, in 10.4's NBT form. */
public class BoxedChemical implements IHasTextComponent {
    public static final BoxedChemical EMPTY = new BoxedChemical(ChemicalType.GAS, MekanismAPI.EMPTY_CHEMICAL);
    private final ChemicalType chemicalType;
    private final Chemical chemical;

    protected BoxedChemical(ChemicalType chemicalType, Chemical chemical) {
        this.chemicalType = chemicalType;
        this.chemical = chemical;
    }

    public static BoxedChemical box(Chemical chemical) {
        return chemical.isEmptyType() ? EMPTY : new BoxedChemical(ChemicalType.getTypeFor(chemical), chemical);
    }

    public static BoxedChemical read(FriendlyByteBuf buffer) {
        return new BoxedChemical(buffer.readEnum(ChemicalType.class), ChemicalCompat.readChemical(buffer));
    }

    public static BoxedChemical read(CompoundTag nbt) {
        ChemicalType type = ChemicalType.fromNBT(nbt);
        return type == null ? EMPTY : new BoxedChemical(type, ChemicalCompat.readChemical(nbt));
    }

    public boolean isEmpty() {
        return this == EMPTY || chemical.isEmptyType();
    }

    public ChemicalType getChemicalType() {
        return chemicalType;
    }

    public CompoundTag write(CompoundTag nbt) {
        chemicalType.write(nbt);
        ChemicalCompat.writeChemical(nbt, chemical);
        return nbt;
    }

    public void write(FriendlyByteBuf buffer) {
        buffer.writeEnum(chemicalType);
        ChemicalCompat.writeChemical(buffer, chemical);
    }

    public Chemical getChemical() {
        return chemical;
    }

    @Override
    public Component getTextComponent() {
        return chemical.getTextComponent();
    }

    @Override
    public boolean equals(Object o) {
        return o != null && o.getClass() == getClass() && ((BoxedChemical) o).chemicalType == chemicalType && ((BoxedChemical) o).chemical == chemical;
    }

    @Override
    public int hashCode() {
        return Objects.hash(chemicalType, chemical);
    }
}
