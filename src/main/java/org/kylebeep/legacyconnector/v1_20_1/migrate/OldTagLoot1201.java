package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.common.base.Suppliers;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.commands.arguments.NbtPathArgument;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.CopyCustomDataFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.providers.nbt.NbtProvider;
import net.minecraft.world.level.storage.loot.providers.nbt.NbtProviders;

/**
 * {@code copy_nbt} and {@code set_nbt} of 1.14.4 to 1.20.1 loot ({@code CopyNbtFunction}, {@code SetNbtFunction}). They wrote into the stack's whole tag, so
 * a target could be the placed block's data, the name or the enchantments as well as a mod's own key; 1.21.1's {@code copy_custom_data} and
 * {@code set_custom_data} write into the custom data only, which the placed block, the name and the enchantments never read. Here the same operations run on
 * the old tag, and what they wrote goes where a tag set by a mod's code goes ({@link LiveItemTag#replace}).
 */
public final class OldTagLoot1201 {
    private OldTagLoot1201() {}

    /** Built when they are registered: translated code calls this class, so its static initialiser makes nothing of the game's. */
    public static final class Types {
        private Types() {}

        public static final LootItemFunctionType<CopyNbt> COPY = new LootItemFunctionType<>(CopyNbt.CODEC);
        public static final LootItemFunctionType<SetNbt> SET = new LootItemFunctionType<>(SetNbt.CODEC);
    }

    /** {@code SetNbtFunction.setTag(tag)} (1.18.2 to 1.20.1; {@code setNBT} before): the builder a mod's code takes. */
    public static LootItemConditionalFunction.Builder<?> setTag(CompoundTag tag) {
        return LootItemConditionalFunction.simpleBuilder(conditions -> new SetNbt(conditions, tag));
    }

    /** Runs {@code write} on the stack's old tag; the stack is written to only when the tag was asked for, as {@code getOrCreateTag} made one only then. */
    static ItemStack edit(ItemStack stack, Consumer<java.util.function.Supplier<Tag>> write) {
        if (stack.isEmpty()) return stack;
        CompoundTag[] made = new CompoundTag[1];
        write.accept(Suppliers.memoize(() -> {
            CompoundTag tag = ItemStackNbt.getTagCopy(stack, MigrateContext.provider());
            return made[0] = tag == null ? new CompoundTag() : tag;
        }));
        if (made[0] != null) LiveItemTag.replace(stack, made[0]);
        return stack;
    }

    /** One entry of {@code ops}. */
    record Op(NbtPathArgument.NbtPath source, NbtPathArgument.NbtPath target, CopyCustomDataFunction.MergeStrategy op) {
        static final Codec<Op> CODEC = RecordCodecBuilder.create(i -> i.group(
                NbtPathArgument.NbtPath.CODEC.fieldOf("source").forGetter(Op::source),
                NbtPathArgument.NbtPath.CODEC.fieldOf("target").forGetter(Op::target),
                CopyCustomDataFunction.MergeStrategy.CODEC.fieldOf("op").forGetter(Op::op)).apply(i, Op::new));

        void apply(java.util.function.Supplier<Tag> to, Tag from) {
            try {
                List<Tag> found = source.get(from);
                if (!found.isEmpty()) op.merge(to.get(), target, found);
            } catch (CommandSyntaxException e) {
                // the source has no such value: nothing is copied (1.20.1 did the same)
            }
        }
    }

    /** {@code CopyNbtFunction}. */
    public static final class CopyNbt extends LootItemConditionalFunction {
        static final MapCodec<CopyNbt> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(i.group(
                NbtProviders.CODEC.fieldOf("source").forGetter((CopyNbt f) -> f.source),
                Op.CODEC.listOf().fieldOf("ops").forGetter((CopyNbt f) -> f.ops))).apply(i, CopyNbt::new));
        private final NbtProvider source;
        private final List<Op> ops;

        CopyNbt(List<LootItemCondition> conditions, NbtProvider source, List<Op> ops) {
            super(conditions);
            this.source = source;
            this.ops = List.copyOf(ops);
        }

        @Override
        public LootItemFunctionType<CopyNbt> getType() {
            return Types.COPY;
        }

        @Override
        public Set<ContextKey<?>> getReferencedContextParams() {
            return source.getReferencedContextParams();
        }

        @Override
        protected ItemStack run(ItemStack stack, LootContext context) {
            return copy(stack, source.get(context));
        }

        ItemStack copy(ItemStack stack, Tag from) {
            return from == null ? stack : edit(stack, tag -> ops.forEach(op -> op.apply(tag, from)));
        }
    }

    /** {@code SetNbtFunction}. */
    public static final class SetNbt extends LootItemConditionalFunction {
        static final MapCodec<SetNbt> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(
                TagParser.LENIENT_CODEC.fieldOf("tag").forGetter((SetNbt f) -> f.tag)).apply(i, SetNbt::new));
        private final CompoundTag tag;

        SetNbt(List<LootItemCondition> conditions, CompoundTag tag) {
            super(conditions);
            this.tag = tag;
        }

        @Override
        public LootItemFunctionType<SetNbt> getType() {
            return Types.SET;
        }

        @Override
        protected ItemStack run(ItemStack stack, LootContext context) {
            return merge(stack);
        }

        ItemStack merge(ItemStack stack) {
            return edit(stack, to -> ((CompoundTag) to.get()).merge(tag));
        }
    }
}
