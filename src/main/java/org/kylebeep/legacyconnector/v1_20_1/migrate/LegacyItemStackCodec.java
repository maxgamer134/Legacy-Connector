package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 1.20.1's {@code ItemStack.CODEC} as a translated mod reads it ({@code mc-fields.tsv}). It named its fields {@code id}, {@code Count} and an optional
 * {@code tag}; 1.21.1's are {@code id}, an optional {@code count} and {@code components}, and it passes over the names it does not know: a stack from a
 * mod's data file or an old save came back as one item without its data (the hint books of a mod's structures were empty).
 * <p>
 * Reading takes both forms (the old one when the map has {@code Count} or {@code tag}). Writing uses 1.21.1's, as {@code ItemStack.save} does in this
 * layer; an empty stack is allowed both ways, as 1.20.1 allowed air.
 */
public final class LegacyItemStackCodec {
    private LegacyItemStackCodec() {}

    /** Built on first use: a mod may read the codec while mixins are still being prepared, and this class must not load the registries then. */
    private static final class Codecs {
        /** The 1.20.1 record: {@code {id, Count, tag?}}. */
        private static final Decoder<ItemStack> OLD = RecordCodecBuilder.<ItemStack>create(i -> i.group(
                BuiltInRegistries.ITEM.byNameCodec().fieldOf("id").forGetter(ItemStack::getItem),
                Codec.INT.optionalFieldOf("Count", 1).forGetter(ItemStack::getCount),
                CompoundTag.CODEC.optionalFieldOf("tag").forGetter(s -> Optional.ofNullable(ItemStackNbt.getTag(s)))
        ).apply(i, LegacyItemStackCodec::stack));

        private static final Codec<ItemStack> CODEC = Codec.of(ItemStack.OPTIONAL_CODEC, new Decoder<>() {
            @Override
            public <T> DataResult<Pair<ItemStack, T>> decode(DynamicOps<T> ops, T input) {
                boolean old = ops.getMap(input).result().map(m -> m.get("Count") != null || m.get("tag") != null).orElse(false);
                return old ? OLD.decode(ops, input) : ItemStack.OPTIONAL_CODEC.decode(ops, input);
            }
        });
    }

    /** {@code ItemStack.CODEC} of 1.20.1. */
    public static Codec<ItemStack> legacyCodec() {
        return Codecs.CODEC;
    }

    private static ItemStack stack(Item item, int count, Optional<CompoundTag> tag) {
        ItemStack stack = new ItemStack(item, count);
        if (stack.isEmpty()) return ItemStack.EMPTY;
        tag.filter(t -> !t.isEmpty()).ifPresent(t -> ItemStackNbt.setTag(stack, t));
        return stack;
    }
}
