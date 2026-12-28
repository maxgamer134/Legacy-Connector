package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IngredientType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * An in-memory ingredient over an item predicate: what 1.20.1 code reads where 1.20.1 kept an {@link Ingredient} and 1.21.1 keeps a
 * {@code Predicate<ItemStack>} ({@code TemptingSensor.temptations}, the brain animals' tempting items, read through a mod's accessor). It tests with the
 * predicate; its items are the registered items whose default stack passes. It is never written to data or the network (its codec refuses).
 */
public record PredicateIngredient1201(Predicate<ItemStack> predicate) implements ICustomIngredient {
    public static final MapCodec<PredicateIngredient1201> CODEC = com.mojang.serialization.Codec.STRING.fieldOf("predicate").flatXmap(
            s -> DataResult.<PredicateIngredient1201>error(() -> "an item predicate ingredient is not read"),
            i -> DataResult.<String>error(() -> "an item predicate ingredient is not saved"));
    public static final DeferredRegister<IngredientType<?>> REGISTER = DeferredRegister.create(NeoForgeRegistries.Keys.INGREDIENT_TYPES, "legacyconnector");
    public static final DeferredHolder<IngredientType<?>, IngredientType<PredicateIngredient1201>> TYPE =
            REGISTER.register("item_predicate", () -> new IngredientType<>(CODEC));

    /** 1.20.1 {@code TemptingSensor.temptations} read through a mod's accessor. */
    public static Ingredient temptations(net.minecraft.world.entity.ai.sensing.TemptingSensor sensor) {
        return ingredient(sensor.temptations);
    }

    /** The predicate as an ingredient (an ingredient that is one already stays itself). */
    public static Ingredient ingredient(Predicate<ItemStack> predicate) {
        if (predicate instanceof Ingredient i) return i;
        return new PredicateIngredient1201(predicate).toVanilla();
    }

    @Override
    public boolean test(ItemStack stack) {
        return stack != null && !stack.isEmpty() && predicate.test(stack);
    }

    @Override
    public Stream<ItemStack> items() {
        List<ItemStack> items = new java.util.ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            ItemStack s = new ItemStack(item);
            if (!s.isEmpty() && predicate.test(s)) items.add(s);
        }
        return items.stream();
    }

    @Override
    public boolean isSimple() {
        return false;
    }

    @Override
    public IngredientType<?> getType() {
        return TYPE.get();
    }
}
