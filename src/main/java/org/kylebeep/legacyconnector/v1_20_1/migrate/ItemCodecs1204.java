package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

/** Codecs of {@code ItemStack} that 1.20.5 removed. */
public final class ItemCodecs1204 {
    private ItemCodecs1204() {}

    /** 1.20.2 to 1.20.4's {@code ITEM_WITH_COUNT_CODEC}: {@code item} and {@code count}; 1.21.1's own form (converted data files) is read as well. */
    public static Codec<ItemStack> withCount() {
        Codec<ItemStack> old = RecordCodecBuilder.create(i -> i.group(
                BuiltInRegistries.ITEM.holderByNameCodec().fieldOf("item").forGetter(ItemStack::getItemHolder),
                Codec.INT.optionalFieldOf("count", 1).forGetter(ItemStack::getCount)).apply(i, ItemStack::new));
        return Codec.withAlternative(old, ItemStack.CODEC);
    }
}
