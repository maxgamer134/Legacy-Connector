package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.CompoundTag;
import org.kylebeep.legacyconnector.core.OldPlayerTags;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;

/** Saved players in the form 1.7.10 mods know ({@link OldPlayerTags}). */
public final class PlayerTags1710 {
    private PlayerTags1710() {}

    private static final OldPlayerTags.Shape SHAPE = new OldPlayerTags.Shape(entry -> {
        ItemStack stack = ItemStack.loadItemStackFromNBT(new NBTTagCompound(entry));
        return stack == null ? null : stack.writeToNBT(new NBTTagCompound()).mcc$modern();
    }, old -> ItemStack.mcc$toModern(ItemStack.loadItemStackFromNBT(new NBTTagCompound(old))), MigrateContext::provider);

    public static CompoundTag give(CompoundTag tag) {
        return OldPlayerTags.give(tag, SHAPE);
    }

    public static CompoundTag take(CompoundTag tag) {
        return OldPlayerTags.take(tag, SHAPE);
    }
}
