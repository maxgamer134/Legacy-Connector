package org.kylebeep.legacyconnector.core.pack;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.function.Function;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;
import org.kylebeep.legacyconnector.core.EnchantmentLists;

/**
 * A modern stack as recipe JSON. Enchantments are data since 1.21: the registries a data pack is generated with may have none, or those of
 * the world before, and the whole recipe was lost with them (a mod's tool that is crafted enchanted). They are written by name here.
 *
 * <p>A mod's own tag is written as text ({@code {Amount:1000}}), which the game reads as well: JSON numbers have no type, and an int came back as the
 * smallest type that holds it (1000 a short), so the stack was not equal to the same stack made by the mod.
 * The stacks inside a container, a bundle or a crossbow are written the same way.
 */
public final class RecipeStacks {
    private RecipeStacks() {}

    /** The result JSON of {@code stack} (item, count, components). */
    public static JsonElement encode(ItemStack stack) {
        return named(stack, plain -> ItemStack.CODEC.encodeStart(ops(), plain).getOrThrow());
    }

    /** {@link #encode(ItemStack)} of a stack made before there is a world, whose legacy enchantment list still waits in the custom data. */
    public static JsonElement encode(ItemStack stack, EnchantmentLists.Names names) {
        return named(stack, names, plain -> ItemStack.CODEC.encodeStart(ops(), plain).getOrThrow());
    }

    /**
     * The ingredient that takes this item with (at least) the stack's components. Recipes are written before there is a world, so a legacy enchantment
     * list still waits in the custom data, where no stack of the game has it: {@code names}, the version it was written for, says what it asks for.
     */
    public static JsonElement ingredient(ItemStack stack, EnchantmentLists.Names names) {
        return named(stack, names, plain -> Ingredient.CODEC.encodeStart(ops(), DataComponentIngredient.of(false, plain)).getOrThrow());
    }

    /** An ingredient that lists whole stacks under {@code field}, made by {@code kind}. */
    public static JsonElement ingredient(List<ItemStack> stacks, Function<List<ItemStack>, Ingredient> kind, String field) {
        return named(stacks, field, plain -> Ingredient.CODEC.encodeStart(ops(), kind.apply(plain)).getOrThrow());
    }

    /** The JSON {@code write} makes of the stack without its enchantments, with these put into its {@code components} by name. */
    static JsonElement named(ItemStack stack, Function<ItemStack, JsonElement> write) {
        ItemStack plain = stack.copy();
        JsonObject named = takeUnwritable(plain);
        return withNamed(write.apply(plain), named);
    }

    static JsonElement named(ItemStack stack, EnchantmentLists.Names names, Function<ItemStack, JsonElement> write) {
        ItemStack plain = stack.copy();
        JsonObject waiting = new JsonObject();
        EnchantmentLists.takeWaiting(plain, names).forEach((type, levels) -> {
            JsonObject byName = new JsonObject();
            levels.forEach((id, level) -> byName.addProperty(id.toString(), level));
            JsonObject component = new JsonObject();
            component.add("levels", byName);
            waiting.add(String.valueOf(BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type)), component);
        });
        return withNamed(named(plain, write), waiting);
    }

    static JsonElement named(List<ItemStack> stacks, String field, Function<List<ItemStack>, JsonElement> write) {
        List<ItemStack> plain = stacks.stream().map(ItemStack::copy).toList();
        List<JsonObject> named = plain.stream().map(RecipeStacks::takeUnwritable).toList();
        JsonElement json = write.apply(plain);
        for (int i = 0; i < named.size(); i++) if (!named.get(i).isEmpty()) withNamed(json.getAsJsonObject().getAsJsonArray(field).get(i), named.get(i));
        return json;
    }

    /** Takes what JSON cannot say from the stack: its enchantments, returned by name, and its tags, returned as text. */
    private static JsonObject takeUnwritable(ItemStack plain) {
        JsonObject named = new JsonObject();
        for (DataComponentType<ItemEnchantments> type : List.of(DataComponents.ENCHANTMENTS, DataComponents.STORED_ENCHANTMENTS)) {
            ItemEnchantments enchantments = plain.get(type);
            if (enchantments == null || enchantments.isEmpty()) continue;
            named.add(name(type), byName(enchantments));
            plain.set(type, ItemEnchantments.EMPTY);
        }
        for (DataComponentType<CustomData> type : List.of(DataComponents.CUSTOM_DATA, DataComponents.ENTITY_DATA, DataComponents.BUCKET_ENTITY_DATA, DataComponents.BLOCK_ENTITY_DATA)) {
            // only what the stack has of its own: an item's default stays the item's
            var own = plain.getComponentsPatch().getPatch(type);
            if (own == null || own.isEmpty()) continue;
            named.addProperty(name(type), own.get().copyTag().toString());
            reset(plain, type);
        }
        var held = plain.getComponentsPatch().getPatch(DataComponents.CONTAINER);
        if (held != null && held.isPresent()) {
            JsonArray slots = new JsonArray();
            for (int i = 0; i < held.get().getSlots(); i++) {
                ItemStack inside = held.get().getStackInSlot(i);
                if (inside.isEmpty()) continue;
                JsonObject slot = new JsonObject();
                slot.addProperty("slot", i);
                slot.add("item", encode(inside));
                slots.add(slot);
            }
            named.add(name(DataComponents.CONTAINER), slots);
            reset(plain, DataComponents.CONTAINER);
        }
        var bundle = plain.getComponentsPatch().getPatch(DataComponents.BUNDLE_CONTENTS);
        if (bundle != null && bundle.isPresent()) {
            named.add(name(DataComponents.BUNDLE_CONTENTS), list(bundle.get().items()));
            reset(plain, DataComponents.BUNDLE_CONTENTS);
        }
        var charged = plain.getComponentsPatch().getPatch(DataComponents.CHARGED_PROJECTILES);
        if (charged != null && charged.isPresent()) {
            named.add(name(DataComponents.CHARGED_PROJECTILES), list(charged.get().itemCopies()));
            reset(plain, DataComponents.CHARGED_PROJECTILES);
        }
        return named;
    }

    private static JsonArray list(Iterable<ItemStack> stacks) {
        JsonArray out = new JsonArray();
        for (ItemStack stack : stacks) out.add(encode(stack));
        return out;
    }

    private static String name(DataComponentType<?> type) {
        return String.valueOf(BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type));
    }

    /**
     * The stack has the item's own value again. A plain remove notes the absence of a component the item has by default (a fish bucket's entity data),
     * and "!minecraft:bucket_entity_data" stood in the JSON beside the value.
     */
    private static <T> void reset(ItemStack stack, DataComponentType<T> type) {
        T usual = stack.getPrototype().get(type);
        if (usual == null) stack.remove(type);
        else stack.set(type, usual);
    }

    private static JsonElement withNamed(JsonElement json, JsonObject named) {
        if (named.isEmpty()) return json;
        JsonObject out = json.getAsJsonObject();
        JsonObject components = out.has("components") ? out.getAsJsonObject("components") : new JsonObject();
        // the emptied component was written too, or left out where empty is the item's default
        named.entrySet().forEach(e -> components.add(e.getKey(), e.getValue()));
        out.add("components", components);
        return out;
    }

    /** JSON with the registries of the world being loaded or running, else the built-in ones. */
    public static RegistryOps<JsonElement> ops() {
        return RegistryOps.create(JsonOps.INSTANCE, MigrateContext.registries());
    }

    private static JsonObject byName(ItemEnchantments enchantments) {
        JsonObject levels = new JsonObject();
        for (var e : enchantments.entrySet()) {
            e.getKey().unwrapKey().ifPresent(key -> levels.addProperty(key.identifier().toString(), e.getIntValue()));
        }
        JsonObject out = new JsonObject();
        out.add("levels", levels);
        return out;
    }
}
