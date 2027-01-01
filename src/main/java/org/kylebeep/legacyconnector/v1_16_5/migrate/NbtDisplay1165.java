package org.kylebeep.legacyconnector.v1_16_5.migrate;

import com.mojang.datafixers.DataFixer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TextComponentTagVisitor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.datafix.DataFixTypes;

/**
 * 1.16's NBT helpers that 1.17 moved:
 * <ul>
 * <li>{@code Tag.getPrettyDisplay()} / {@code getPrettyDisplay(indent, depth)}: the coloured text of a tag. 1.17 moved it into
 * {@code TextComponentTagVisitor(indent)}; 1.16's no-argument form used no indent (one line), as the visitor does with "". The visitor always starts at
 * depth 0; 1.16 callers pass 0 (the depth was only the recursion's own counter).</li>
 * <li>{@code NbtUtils.update(fixer, type, tag, version)}: the tag brought from its data version to the current one, which is
 * {@code DataFixTypes.updateToCurrentVersion} now.</li>
 * </ul>
 */
public final class NbtDisplay1165 {
    private NbtDisplay1165() {}

    public static Component getPrettyDisplay(Tag tag) {
        return new TextComponentTagVisitor("").visit(tag);
    }

    public static Component getPrettyDisplay(Tag tag, String indent, int depth) {
        return new TextComponentTagVisitor(indent).visit(tag);
    }

    public static CompoundTag update(DataFixer fixer, DataFixTypes type, CompoundTag tag, int version) {
        return type.updateToCurrentVersion(fixer, tag, version);
    }

    public static CompoundTag update(DataFixer fixer, DataFixTypes type, CompoundTag tag, int version, int newVersion) {
        return type.update(fixer, tag, version, newVersion);
    }
}
