package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.CompoundTag;
import org.kylebeep.legacyconnector.core.OldPlayerTags;

/** Saved players in the form 1.12.2 mods know ({@link OldPlayerTags}). */
public final class PlayerTags1122 {
    private PlayerTags1122() {}

    private static final OldPlayerTags.Shape SHAPE = new OldPlayerTags.Shape(entry -> {
        ItemStack stack = new ItemStack(new NBTTagCompound(entry));
        return stack.isEmpty() ? null : stack.writeToNBT(new NBTTagCompound()).mcc$modern();
    }, old -> Stacks1122.toModern(new ItemStack(new NBTTagCompound(old))), Stacks1122::registries);

    public static CompoundTag give(CompoundTag tag) {
        return OldPlayerTags.give(tag, SHAPE);
    }

    public static CompoundTag take(CompoundTag tag) {
        return OldPlayerTags.take(tag, SHAPE);
    }
}
