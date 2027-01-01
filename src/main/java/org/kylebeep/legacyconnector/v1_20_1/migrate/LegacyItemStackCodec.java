package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.Encoder;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 1.20.1's {@code ItemStack.CODEC} as a translated mod reads it ({@code mc-fields.tsv}). It named its fields {@code id}, {@code Count} and an optional
 * {@code tag}; 1.21.1's are {@code id}, an optional {@code count} and {@code components}, and it passes over the names it does not know: a stack from a
 * mod's data file or an old save came back as one item without its data (the hint books of a mod's structures were empty).
 * <p>
 * Reading takes both forms (the old one when the map has {@code Count} or {@code tag}). Writing gives the old one, which the mod may look into; a stack with
 * something the old form has no place for (a newer mod's component) gets 1.21.1's {@code components} beside it, and is read from them with the old
 * {@code Count} and {@code tag} as they are then. An empty stack is allowed both ways, as 1.20.1 allowed air. An item
 * that was never registered is an error to write, as it was: under the name of air it would replace what the mod had saved before.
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

        /** As 1.20.1 wrote it: {@code Count} always. */
        private static final Codec<ItemStack> WRITTEN = RecordCodecBuilder.create(i -> i.group(
                BuiltInRegistries.ITEM.byNameCodec().fieldOf("id").forGetter(ItemStack::getItem),
                Codec.INT.fieldOf("Count").forGetter(ItemStack::getCount),
                CompoundTag.CODEC.optionalFieldOf("tag").forGetter(LegacyItemStackCodec::tag)
        ).apply(i, LegacyItemStackCodec::stack));

        private static final Codec<ItemStack> CODEC = Codec.of(new Encoder<>() {
            @Override
            public <T> DataResult<T> encode(ItemStack stack, DynamicOps<T> ops, T prefix) {
                // only here: the game saves chunks, memories and villagers by the registries' own codec, where one error would cost all the rest
                if (!stack.isEmpty() && BuiltInRegistries.ITEM.getResourceKey(stack.getItem()).isEmpty())
                    return DataResult.error(() -> "Unregistered item " + stack.getItem().getClass().getName());
                DataResult<T> old = WRITTEN.encode(stack, ops, prefix);
                // without what the tag says under the layer's key: releases up to 0.6.4 do not know that key and read the components
                if (stack.isEmpty() || ItemStack.isSameItemSameComponents(stack, stack(stack.getItem(), 1, tag(stack).map(ItemTagKeys::withoutUnsaid)))) return old;
                DynamicOps<T> today = withRegistries(ops);
                Optional<T> components = ItemStack.CODEC.encodeStart(today, stack.copyWithCount(1)).result().flatMap(t -> today.get(t, "components").result());
                return components.isEmpty() ? old : old.flatMap(t -> ops.mergeToMap(t, ops.createString("components"), components.get()));
            }
        }, new Decoder<>() {
            @Override
            public <T> DataResult<Pair<ItemStack, T>> decode(DynamicOps<T> ops, T input) {
                // today's keys beside the old ones, or written for a mod of 1.12.2 or older; ItemStack.of reads the number as a byte, this codec did not
                if (input instanceof CompoundTag c && c.contains("Count")
                        && (c.contains("count") || c.contains("Damage") || c.contains("components") && c.getInt("Count") <= Byte.MAX_VALUE)) {
                    ItemStack whole = ItemStackNbt.of(c);
                    if (!whole.isEmpty()) return DataResult.success(Pair.of(whole, input));
                }
                boolean old = ops.getMap(input).result().map(m -> m.get("Count") != null || m.get("tag") != null).orElse(false);
                if (!old) return ItemStack.OPTIONAL_CODEC.decode(ops, input);
                DataResult<Pair<ItemStack, T>> read = OLD.decode(ops, input);
                if (ops.get(input, "components").result().isEmpty() || read.result().isEmpty() || read.result().get().getFirst().isEmpty()) return read;
                Optional<ItemStack> whole = ItemStack.CODEC.parse(withRegistries(ops), input).result();
                if (whole.isEmpty()) return read;
                ItemStack said = read.result().get().getFirst(), stack = whole.get();
                stack.setCount(said.getCount());
                Optional<CompoundTag> tag = ops.get(input, "tag").result().flatMap(t -> CompoundTag.CODEC.parse(ops, t).result());
                if (!tag.equals(tag(stack))) ItemStackNbt.setTag(stack, tag.orElse(null));
                return DataResult.success(Pair.of(stack, read.result().get().getSecond()));
            }
        });
    }

    /** {@code ItemStack.CODEC} of 1.20.1. */
    public static Codec<ItemStack> legacyCodec() {
        return Codecs.CODEC;
    }

    private static Optional<CompoundTag> tag(ItemStack stack) {
        CompoundTag tag = ItemStackNbt.getTag(stack);
        return tag == null ? Optional.empty() : Optional.of(tag.copy());
    }

    /** A 1.20.1 mod gives plain {@code NbtOps} or {@code JsonOps}; some components are entries of the world's registries. */
    private static <T> DynamicOps<T> withRegistries(DynamicOps<T> ops) {
        return ops instanceof RegistryOps<T> ? ops : MigrateContext.provider().createSerializationContext(ops);
    }

    private static ItemStack stack(Item item, int count, Optional<CompoundTag> tag) {
        ItemStack stack = new ItemStack(item, count);
        if (stack.isEmpty()) return ItemStack.EMPTY;
        tag.filter(t -> !t.isEmpty()).ifPresent(t -> ItemStackNbt.setTag(stack, t));
        return stack;
    }
}
