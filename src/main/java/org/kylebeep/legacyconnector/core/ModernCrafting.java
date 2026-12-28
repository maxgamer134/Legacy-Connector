package org.kylebeep.legacyconnector.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.item.Item;

/**
 * The host game's own shaped and shapeless crafting recipes, read from the vanilla data pack (no recipe manager needed, so it works while
 * mods load and from any thread). 1.7.10's {@code CraftingManager.getRecipeList()} held the vanilla recipes from the start, and mods derive
 * values from them in their load phases (Thermal Expansion's sawmill tries a crafting grid on every log to find its planks). Tag
 * ingredients are expanded from the pack's own tag files, because vanilla tags are not bound while mods load.
 */
public final class ModernCrafting {
    private ModernCrafting() {}

    /**
     * One recipe: {@code cells} are the ingredient options per grid cell (row by row, {@code width * height} of them, an empty list for a
     * hole) for a shaped recipe, or the ingredients in any order for a shapeless one ({@code width} and {@code height} 0).
     * {@code ingredients} are the same cells as the recipe file has them (null for a hole), so a tag stays a tag.
     */
    public record Recipe(Identifier id, int width, int height, List<List<Item>> cells, Item result, int count, String group,
            List<JsonElement> ingredients) {
        public boolean shaped() {
            return width > 0;
        }
    }

    private static final class Holder {
        static final List<Recipe> RECIPES = read();
    }

    /** The recipes of the vanilla pack. Never null. */
    public static List<Recipe> recipes() {
        return Holder.RECIPES;
    }

    /**
     * The items of a vanilla item tag ({@code minecraft:logs}) read from the vanilla pack's tag files, for code that runs while mods load
     * (tags are not bound then). Empty when the pack cannot be read.
     */
    public static List<Item> vanillaTagItems(String tag) {
        List<Item> out = new ArrayList<>();
        try {
            var pack = net.minecraft.server.packs.repository.ServerPacksSource.createVanillaPackSource();
            Identifier rl = Identifier.tryParse(tag);
            if (rl != null) ModernSmelting.expand(rl, ModernSmelting.tagFiles(pack), out, new LinkedHashSet<>());
        } catch (RuntimeException | LinkageError e) {
            // without the vanilla pack the list stays empty
        }
        return out;
    }

    private static List<Recipe> read() {
        List<Recipe> out = new ArrayList<>();
        try {
            var pack = net.minecraft.server.packs.repository.ServerPacksSource.createVanillaPackSource();
            Map<Identifier, JsonObject> files = new java.util.LinkedHashMap<>();
            pack.listResources(PackType.SERVER_DATA, "minecraft", "recipe", (id, supplier) -> {
                try (var in = new InputStreamReader(supplier.get(), StandardCharsets.UTF_8)) {
                    JsonElement json = JsonParser.parseReader(in);
                    if (json.isJsonObject()) {
                        String type = ModernSmelting.string(json.getAsJsonObject(), "type");
                        // data/minecraft/recipe/<path>.json is the recipe minecraft:<path>
                        String path = id.getPath().substring("recipe/".length(), id.getPath().length() - ".json".length());
                        if ("minecraft:crafting_shaped".equals(type) || "minecraft:crafting_shapeless".equals(type)) {
                            files.put(Identifier.fromNamespaceAndPath(id.getNamespace(), path), json.getAsJsonObject());
                        }
                    }
                } catch (IOException | RuntimeException e) {
                    // an unreadable recipe is left out
                }
            });
            Map<Identifier, JsonObject> tags = ModernSmelting.tagFiles(pack);
            for (var file : files.entrySet()) {
                try {
                    Recipe recipe = parse(file.getKey(), file.getValue(), tags);
                    if (recipe != null) out.add(recipe);
                } catch (RuntimeException e) {
                    // a recipe of an unknown shape is left out
                }
            }
        } catch (RuntimeException | LinkageError e) {
            // without the vanilla pack the list stays empty until a server runs
        }
        return List.copyOf(out);
    }

    private static Recipe parse(Identifier id, JsonObject file, Map<Identifier, JsonObject> tags) {
        JsonElement result = file.get("result");
        if (result == null || !result.isJsonObject()) return null;
        Item item = ModernSmelting.item(ModernSmelting.string(result.getAsJsonObject(), "id"));
        if (item == null) return null;
        String group = ModernSmelting.string(file, "group");
        if (group == null) group = "";
        List<JsonElement> json = new ArrayList<>();
        JsonElement countJson = result.getAsJsonObject().get("count");
        int count = countJson != null && countJson.isJsonPrimitive() ? countJson.getAsInt() : 1;
        if ("minecraft:crafting_shapeless".equals(ModernSmelting.string(file, "type"))) {
            JsonArray ingredients = file.getAsJsonArray("ingredients");
            if (ingredients == null) return null;
            List<List<Item>> cells = new ArrayList<>();
            for (JsonElement e : ingredients) {
                List<Item> options = options(e, tags);
                if (options.isEmpty()) return null;
                cells.add(options);
                json.add(e);
            }
            return new Recipe(id, 0, 0, cells, item, count, group, json);
        }
        JsonArray pattern = file.getAsJsonArray("pattern");
        JsonObject key = file.getAsJsonObject("key");
        if (pattern == null || key == null || pattern.isEmpty()) return null;
        int height = pattern.size();
        int width = 0;
        for (JsonElement row : pattern) width = Math.max(width, row.getAsString().length());
        if (width == 0) return null;
        List<List<Item>> cells = new ArrayList<>();
        for (JsonElement rowJson : pattern) {
            String row = rowJson.getAsString();
            for (int x = 0; x < width; x++) {
                char c = x < row.length() ? row.charAt(x) : ' ';
                if (c == ' ') {
                    cells.add(List.of());
                    json.add(null);
                    continue;
                }
                JsonElement ing = key.get(String.valueOf(c));
                List<Item> options = ing == null ? List.of() : options(ing, tags);
                if (options.isEmpty()) return null;
                cells.add(options);
                json.add(ing);
            }
        }
        return new Recipe(id, width, height, cells, item, count, group, json);
    }

    /** The items an ingredient (one entry or an array of them; an item or a tag) accepts. */
    private static List<Item> options(JsonElement ingredient, Map<Identifier, JsonObject> tags) {
        LinkedHashSet<Item> out = new LinkedHashSet<>();
        List<JsonElement> entries = new ArrayList<>();
        if (ingredient.isJsonArray()) ingredient.getAsJsonArray().forEach(entries::add);
        else entries.add(ingredient);
        for (JsonElement e : entries) {
            if (!e.isJsonObject()) continue;
            String item = ModernSmelting.string(e.getAsJsonObject(), "item");
            if (item != null) {
                Item i = ModernSmelting.item(item);
                if (i != null) out.add(i);
            }
            String tag = ModernSmelting.string(e.getAsJsonObject(), "tag");
            if (tag != null) {
                Identifier rl = Identifier.tryParse(tag);
                List<Item> expanded = new ArrayList<>();
                if (rl != null) ModernSmelting.expand(rl, tags, expanded, new LinkedHashSet<>());
                out.addAll(expanded);
            }
        }
        return new ArrayList<>(out);
    }
}
