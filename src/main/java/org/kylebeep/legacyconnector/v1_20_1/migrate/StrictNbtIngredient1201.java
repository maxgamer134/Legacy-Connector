package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import java.util.stream.Stream;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IngredientType;

/**
 * Forge 1.20.1's {@code StrictNBTIngredient} ({@code forge:nbt}): the stack's item and damage, and the very same share tag ({@link #matches}). A data
 * component ingredient cannot say that: a strict one also compares the components a mod's {@code setTag} took away, one that is not strict takes a stack
 * with more in its tag.
 */
public final class StrictNbtIngredient1201 implements ICustomIngredient {
    public static final IngredientType<StrictNbtIngredient1201> TYPE = new IngredientType<>(new Fields());

    private final ItemStack stack;

    public StrictNbtIngredient1201(ItemStack stack) {
        this.stack = stack.copy();
    }

    /** {@code StrictNBTIngredient.test}: no input is no match, and the count does not matter. */
    public static boolean matches(ItemStack stack, ItemStack input) {
        return input != null && stack.getItem() == input.getItem() && stack.getDamageValue() == input.getDamageValue()
                && MiddleCompat.areShareTagsEqual(stack, input);
    }

    /**
     * What 1.20.1 had in the tag and the tag view does not show: the components of modern mods, the fluid of an item tank, the number of an old item's
     * subtype and some of the game's own.
     */
    static DataComponentPatch modern(ItemStack stack) {
        DataComponentPatch all = stack.getComponentsPatch();
        return all.isEmpty() ? all : all.forget(StrictNbtIngredient1201::inTag);
    }

    private static boolean inTag(DataComponentType<?> type) {
        ResourceLocation id = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type);
        if (id == null) return true;
        return switch (id.getNamespace()) {
            // a caught fish's or axolotl's data, a chest's loot table and a note block head's sound were in the tag; the view has no key for them
            case "minecraft" -> type != DataComponents.BUCKET_ENTITY_DATA && type != DataComponents.CONTAINER_LOOT && type != DataComponents.NOTE_BLOCK_SOUND;
            // ForgeCaps stood beside the tag, and the share tag never held it
            case "legacyconnector" -> id.getPath().startsWith("forge_caps");
            default -> false;
        };
    }

    @Override
    public boolean test(ItemStack input) {
        return matches(stack, input);
    }

    @Override
    public Stream<ItemStack> getItems() {
        return Stream.of(stack.copy());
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
        return o instanceof StrictNbtIngredient1201 s && stack.getCount() == s.stack.getCount() && matches(stack, s.stack);
    }

    @Override
    public int hashCode() {
        return stack.getItem().hashCode() * 31 + stack.getCount();
    }

    @Override
    public String toString() {
        return "StrictNbtIngredient1201[" + stack + ", " + ItemStackNbt.getTag(stack) + "]";
    }

    /**
     * Forge's fields: {@code item}, {@code count} and {@code nbt} as text or an object; written with the tag as text, which keeps its number types.
     * {@code components}: those of modern mods, when the stack has any.
     */
    private static final class Fields extends MapCodec<StrictNbtIngredient1201> {
        @Override
        public <T> Stream<T> keys(DynamicOps<T> ops) {
            return Stream.of("item", "count", "nbt", "components").map(ops::createString);
        }

        @Override
        public <T> DataResult<StrictNbtIngredient1201> decode(DynamicOps<T> ops, MapLike<T> input) {
            try {
                JsonObject json = new JsonObject();
                for (String key : new String[] {"item", "count", "nbt"}) {
                    T value = input.get(key);
                    // an object of NBT ops: its text keeps the number types JSON has not
                    if (value != null) json.add(key, value instanceof CompoundTag tag ? new JsonPrimitive(tag.toString()) : ops.convertTo(JsonOps.INSTANCE, value));
                }
                ItemStack stack = legacyconnector.v1_20_1.net.minecraftforge.common.crafting.CraftingHelper.getItemStack(json, true);
                T components = input.get("components");
                if (components == null) return DataResult.success(new StrictNbtIngredient1201(stack));
                return DataComponentPatch.CODEC.parse(ops, components).map(patch -> {
                    stack.applyComponents(patch);
                    return new StrictNbtIngredient1201(stack);
                });
            } catch (RuntimeException e) {
                return DataResult.error(() -> "Forge NBT ingredient: " + e.getMessage());
            }
        }

        @Override
        public <T> RecordBuilder<T> encode(StrictNbtIngredient1201 value, DynamicOps<T> ops, RecordBuilder<T> prefix) {
            ItemStack stack = value.stack;
            prefix.add("item", ops.createString(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()));
            if (stack.getCount() != 1) prefix.add("count", ops.createInt(stack.getCount()));
            CompoundTag tag = ItemStackNbt.getTag(stack);
            if (tag != null) prefix.add("nbt", ops.createString(tag.copy().toString()));
            DataComponentPatch modern = modern(stack);
            if (!modern.isEmpty()) prefix.add("components", DataComponentPatch.CODEC.encodeStart(ops, modern));
            return prefix;
        }
    }
}
