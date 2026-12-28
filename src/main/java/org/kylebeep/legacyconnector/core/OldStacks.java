package org.kylebeep.legacyconnector.core;

import com.mojang.logging.LogUtils;
import java.util.Optional;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;

/** Stacks to and from saved data, as {@code ItemStack} itself did it until 1.21.5. */
public final class OldStacks {
    private static final Logger LOG = LogUtils.getLogger();

    private OldStacks() {}

    public static Tag save(ItemStack stack, HolderLookup.Provider registries) {
        if (stack.isEmpty()) throw new IllegalStateException("Cannot encode empty ItemStack");
        return ItemStack.CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), stack).getOrThrow();
    }

    /** Adds the stack's entries to {@code prefix}. */
    public static Tag save(ItemStack stack, HolderLookup.Provider registries, Tag prefix) {
        if (stack.isEmpty()) throw new IllegalStateException("Cannot encode empty ItemStack");
        return ItemStack.CODEC.encode(stack, registries.createSerializationContext(NbtOps.INSTANCE), prefix).getOrThrow();
    }

    public static Tag saveOptional(ItemStack stack, HolderLookup.Provider registries) {
        return stack.isEmpty() ? new CompoundTag() : save(stack, registries);
    }

    public static Optional<ItemStack> parse(HolderLookup.Provider registries, Tag tag) {
        return ItemStack.CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), tag)
                .resultOrPartial(problem -> LOG.error("Tried to load invalid item: '{}'", problem));
    }

    public static ItemStack parseOptional(HolderLookup.Provider registries, CompoundTag tag) {
        return tag.isEmpty() ? ItemStack.EMPTY : parse(registries, tag).orElse(ItemStack.EMPTY);
    }
}
