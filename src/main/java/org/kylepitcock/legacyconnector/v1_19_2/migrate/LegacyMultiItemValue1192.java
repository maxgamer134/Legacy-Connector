package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.Collection;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * Forge 43's {@code net.minecraftforge.common.crafting.MultiItemValue}: an ingredient value of several stacks (mods build ingredients of it with
 * {@code new Ingredient(Stream.of(value))}). NeoForge 1.21.1 has no such class; {@link Ingredient.Value} is still the interface, so the old class
 * is this implementation of it.
 */
public class LegacyMultiItemValue1192 implements Ingredient.Value {
    private final List<ItemStack> items;

    public LegacyMultiItemValue1192(Collection<ItemStack> items) {
        this.items = List.copyOf(items);
    }

    @Override
    public Collection<ItemStack> getItems() {
        return items;
    }

    /** Forge's JSON form: an array of item objects. */
    public JsonObject serialize() {
        JsonObject out = new JsonObject();
        JsonArray array = new JsonArray();
        for (ItemStack stack : items) {
            JsonObject item = new JsonObject();
            item.addProperty("item", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
            array.add(item);
        }
        out.add("items", array);
        return out;
    }
}
