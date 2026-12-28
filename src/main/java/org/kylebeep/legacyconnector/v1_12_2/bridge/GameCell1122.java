package org.kylebeep.legacyconnector.v1_12_2.bridge;

import com.google.gson.JsonElement;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

/**
 * One cell of a recipe of the game, behind the 1.12.2 ingredient made from it. Of the game's own items the cell takes what the game's recipe takes now:
 * 1.12's button took any planks, now each wood has its own button. Other mods' items are taken by the ingredient's ore name, as Forge 1.12 did, or by
 * the tag the recipe names.
 */
public final class GameCell1122 {
    private final JsonElement json;
    private final List<ItemStack> stacks;
    private final List<Item> items = new ArrayList<>();
    private final List<TagKey<Item>> tags = new ArrayList<>();

    /** @param stacks what 1.12.2 calls the items of the cell */
    GameCell1122(JsonElement json, List<ItemStack> stacks) {
        this.json = json;
        this.stacks = List.copyOf(stacks);
        for (JsonElement e : json.isJsonArray() ? json.getAsJsonArray() : List.of(json)) {
            if (!e.isJsonObject()) continue;
            var o = e.getAsJsonObject();
            var item = o.has("item") ? Identifier.tryParse(o.get("item").getAsString()) : null;
            var tag = o.has("tag") ? Identifier.tryParse(o.get("tag").getAsString()) : null;
            if (item != null) BuiltInRegistries.ITEM.getOptional(item).ifPresent(items::add);
            if (tag != null) tags.add(TagKey.create(Registries.ITEM, tag));
        }
    }

    /** The cell as the recipe's file has it. */
    public JsonElement json() {
        return json;
    }

    /** Whether the game's recipe takes the stack; null when that is up to the ingredient (another mod's item the recipe does not name). */
    public Boolean takes(ItemStack input) {
        if (input.isEmpty()) return false;
        // an item 1.12.2 calls the same (its ink sac was the black dye)
        for (ItemStack s : stacks) if (s.getItem() == input.getItem() && s.mcc$rawDamage() == input.mcc$rawDamage()) return true;
        Item item = modern(input);
        if (item == null) return null;
        if (items.contains(item)) return true;
        var holder = item.builtInRegistryHolder();
        for (var tag : tags) if (holder.is(tag)) return true;
        return "minecraft".equals(holder.key().identifier().getNamespace()) ? false : null;
    }

    private record Last(ItemStack stack, Object item, int meta, Object tag, Item modern) {}

    /** The stack asked last on this thread: a grid shows the same few stacks to every recipe of the registry. */
    private static final org.kylebeep.legacyconnector.core.WorldLocal<Last> LAST = new org.kylebeep.legacyconnector.core.WorldLocal<>(null, true);

    private static Item modern(ItemStack input) {
        long generation = LAST.generation();
        Last last = LAST.get();
        if (last != null && last.stack() == input && last.item() == input.getItem() && last.meta() == input.mcc$rawDamage() && last.tag() == input.getTagCompound()) {
            return last.modern();
        }
        var stack = Stacks1122.toModern(input);
        Item modern = stack == null || stack.isEmpty() ? null : stack.getItem();
        LAST.setIfCurrent(generation, new Last(input, input.getItem(), input.mcc$rawDamage(), input.getTagCompound(), modern));
        return modern;
    }
}
