package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IngredientType;

/**
 * Forge 1.20.1's {@code PartialNBTIngredient} ({@code forge:partial_nbt}): any of the items, whose tag contains the given one at every depth, whatever else
 * it holds ({@code NbtUtils.compareNbt(nbt, stack.getShareTag(), true)}). A data component ingredient cannot say that: it compares the custom data as a
 * whole, so a stack with one more key of its own was refused.
 */
public final class PartialNbtIngredient1201 implements ICustomIngredient {
    public static final IngredientType<PartialNbtIngredient1201> TYPE = new IngredientType<>(new Fields());

    private final Set<Item> items;
    /** Null: any tag, and none. */
    private final CompoundTag nbt;

    public PartialNbtIngredient1201(Set<Item> items, CompoundTag nbt) {
        if (items.isEmpty()) throw new IllegalArgumentException("Cannot create a PartialNBTIngredient with no items");
        this.items = Collections.unmodifiableSet(new LinkedHashSet<>(items));
        this.nbt = nbt == null ? null : nbt.copy();
    }

    public Set<Item> items() {
        return items;
    }

    /** A copy of the tag a stack must contain; null when any will do. */
    public CompoundTag nbt() {
        return nbt == null ? null : nbt.copy();
    }

    @Override
    public boolean test(ItemStack stack) {
        if (stack == null || !items.contains(stack.getItem())) return false;
        return nbt == null || ItemStackNbt.compareNbt(nbt, ShareTags1201.getShareTag(stack.getItem(), stack), true);
    }

    /** The stacks to show: each item with the tag. */
    @Override
    public Stream<ItemStack> getItems() {
        return items.stream().map(item -> {
            ItemStack stack = new ItemStack(item);
            if (nbt != null) ItemStackNbt.setTag(stack, nbt.copy());
            return stack;
        });
    }

    @Override
    public boolean isSimple() {
        return false;
    }

    @Override
    public IngredientType<?> getType() {
        return TYPE;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof PartialNbtIngredient1201 p && items.equals(p.items) && java.util.Objects.equals(nbt, p.nbt);
    }

    @Override
    public int hashCode() {
        return items.hashCode() * 31 + java.util.Objects.hashCode(nbt);
    }

    @Override
    public String toString() {
        return "PartialNbtIngredient1201[" + items + ", " + nbt + "]";
    }

    /** Forge's fields: {@code item} or {@code items}, and {@code nbt} as text or an object; written with the tag as text, which keeps its number types. */
    private static final class Fields extends MapCodec<PartialNbtIngredient1201> {
        @Override
        public <T> Stream<T> keys(DynamicOps<T> ops) {
            return Stream.of("item", "items", "nbt").map(ops::createString);
        }

        @Override
        public <T> DataResult<PartialNbtIngredient1201> decode(DynamicOps<T> ops, MapLike<T> input) {
            try {
                JsonObject json = new JsonObject();
                input.entries().forEach(p -> {
                    String key = ops.getStringValue(p.getFirst()).result().orElse(null);
                    if (key == null || key.equals("type")) return;
                    // an object of NBT ops: its text keeps the number types JSON has not
                    json.add(key, p.getSecond() instanceof CompoundTag tag ? new com.google.gson.JsonPrimitive(tag.toString()) : ops.convertTo(JsonOps.INSTANCE, p.getSecond()));
                });
                json.addProperty("type", "forge:partial_nbt");
                Ingredient made = MiscCompat.legacyNbtIngredient((JsonElement) json);
                return made != null && made.getCustomIngredient() instanceof PartialNbtIngredient1201 p ? DataResult.success(p)
                        : DataResult.error(() -> "Not a Forge partial NBT ingredient: " + json);
            } catch (RuntimeException e) {
                return DataResult.error(() -> "Forge partial NBT ingredient: " + e.getMessage());
            }
        }

        @Override
        public <T> RecordBuilder<T> encode(PartialNbtIngredient1201 value, DynamicOps<T> ops, RecordBuilder<T> prefix) {
            List<T> names = new ArrayList<>();
            for (Item item : value.items) names.add(ops.createString(BuiltInRegistries.ITEM.getKey(item).toString()));
            if (names.size() == 1) prefix.add("item", names.get(0));
            else prefix.add("items", ops.createList(names.stream()));
            if (value.nbt != null) prefix.add("nbt", ops.createString(value.nbt.toString()));
            return prefix;
        }
    }
}
