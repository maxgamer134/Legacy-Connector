package org.kylebeep.legacyconnector.vb1_7_3;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import legacyconnector.vb1_7_3.net.minecraft.block.Block;
import legacyconnector.vb1_7_3.net.minecraft.item.Item;
import legacyconnector.vb1_7_3.net.minecraft.item.ItemStack;
import legacyconnector.vb1_7_3.net.minecraft.recipe.CraftingRecipe;
import legacyconnector.vb1_7_3.net.minecraft.recipe.CraftingRecipeManager;
import legacyconnector.vb1_7_3.net.minecraft.recipe.ShapedRecipe;
import legacyconnector.vb1_7_3.net.minecraft.recipe.ShapelessRecipe;
import legacyconnector.vb1_7_3.net.minecraft.recipe.SmeltingRecipeManager;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * {@code ModLoader.AddRecipe / AddShapelessRecipe / AddSmelting} as data pack recipes. Ingredients follow b1.7.3's CraftingManager: an
 * {@code Item} is that item with damage 0, a {@code Block} any metadata (here: the tag or the list of its variants, e.g. any wool), an
 * {@code ItemStack} its exact damage unless it is -1. Recipes are resolved when the pack is built, after the content was registered.
 */
public final class RecipesB173 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/b1.7.3");
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    /** {@code listed}: the object that stands for the recipe in Beta's own list (for smelting the result in its map); null if there is none. */
    private record Recipe(String kind, ItemStack output, Object[] inputs, int smeltInput, LegacyModRecord mod, Object listed) {}

    /** What mods registered through the API. {@link #current} is what still counts of it, and what they wrote into the lists directly. */
    private static final List<Recipe> RECIPES = new ArrayList<>();
    private static int generated;
    private static int failed;

    private RecipesB173() {}

    public static synchronized void shaped(ItemStack output, Object[] inputs) {
        Object[] in = inputs == null ? new Object[0] : inputs.clone();
        RECIPES.add(new Recipe("shaped", output == null ? null : output.copy(), in, 0, ContentB173.current(), list(shapedView(output, in))));
    }

    public static synchronized void shapeless(ItemStack output, Object[] inputs) {
        Object[] in = inputs == null ? new Object[0] : inputs.clone();
        RECIPES.add(new Recipe("shapeless", output == null ? null : output.copy(), in, 0, ContentB173.current(), list(shapelessView(output, in))));
    }

    public static synchronized void smelting(int input, ItemStack output) {
        RECIPES.add(new Recipe("smelting", output == null ? null : output.copy(), new Object[0], input, ContentB173.current(), output));
    }

    // ------------------------------------------------------------------ Beta's own lists

    private static Object list(CraftingRecipe view) {
        if (view != null) CraftingRecipeManager.INSTANCE.recipes.add(view);
        return view;
    }

    /** {@code CraftingManager.addRecipe}'s object: a character without an ingredient is an empty cell. Null for arguments Beta threw at. */
    static ShapedRecipe shapedView(ItemStack output, Object[] in) {
        if (output == null) return null;
        List<String> rows = new ArrayList<>();
        int i = rows(in, rows);
        int width = rows.isEmpty() ? 0 : rows.get(rows.size() - 1).length();
        if (width == 0) return null;
        Map<Character, ItemStack> key = new java.util.HashMap<>();
        for (; i + 1 < in.length; i += 2) if (in[i] instanceof Character c) key.put(c, stack(in[i + 1]));
        ItemStack[] cells = new ItemStack[width * rows.size()];
        for (int k = 0; k < cells.length; k++) {
            String row = rows.get(k / width);
            ItemStack s = k % width < row.length() ? key.get(row.charAt(k % width)) : null;
            cells[k] = s == null ? null : s.copy();
        }
        return new ShapedRecipe(width, rows.size(), cells, output);
    }

    static ShapelessRecipe shapelessView(ItemStack output, Object[] in) {
        List<ItemStack> cells = new ArrayList<>();
        for (Object o : in) {
            ItemStack s = stack(o);
            if (s == null) return null;
            cells.add(o instanceof Block b ? new ItemStack(b) : s.copy()); // Beta took a block's metadata 0 here, any in a shaped recipe
        }
        return output == null || cells.isEmpty() ? null : new ShapelessRecipe(output, cells);
    }

    private static ItemStack stack(Object o) {
        return o instanceof ItemStack s ? s : o instanceof Item i ? new ItemStack(i) : o instanceof Block b ? new ItemStack(b, 1, -1) : null;
    }

    /** The game's recipes in Beta's list, and the recipe each stands for. */
    private static final Map<Object, ResourceLocation> GAME_CRAFTING = new java.util.IdentityHashMap<>();
    /** The game's results in the furnace map, by input id. Null until they are read. */
    private static Map<Integer, ItemStack> gameSmelting;
    private static boolean smeltingFilled;
    private static boolean craftingFilled;

    /** Beta's order ({@code RecipeSorter}): shaped before shapeless, the larger first. Mods' recipes were added after the sorting. */
    static final java.util.Comparator<CraftingRecipe> ORDER = java.util.Comparator.<CraftingRecipe>comparingInt(r -> r instanceof ShapelessRecipe ? 1 : 0)
            .thenComparing(java.util.Comparator.comparingInt(CraftingRecipe::getSize).reversed());

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static synchronized void fillCrafting(List recipes) {
        if (craftingFilled) return;
        craftingFilled = true;
        List<CraftingRecipe> game = new ArrayList<>();
        for (var recipe : org.kylebeep.legacyconnector.core.ModernCrafting.recipes()) {
            CraftingRecipe view = view(recipe);
            if (view == null) continue;
            GAME_CRAFTING.put(view, recipe.id());
            game.add(view);
        }
        game.sort(ORDER);
        recipes.addAll(0, game);
        LOG.info("b1.7.3 CraftingManager.getRecipeList(): {} of the game's recipes, {} of mods", game.size(), recipes.size() - game.size());
    }

    /** One of the game's recipes as Beta's object; null when its result or an ingredient is nothing Beta had. */
    private static CraftingRecipe view(org.kylebeep.legacyconnector.core.ModernCrafting.Recipe recipe) {
        int[] out = StacksB173.vanillaId(recipe.result());
        if (out == null) return null;
        List<ItemStack> cells = new ArrayList<>();
        for (var options : recipe.cells()) {
            ItemStack cell = options.isEmpty() ? null : cell(options);
            if (cell == null && !options.isEmpty()) return null;
            cells.add(cell);
        }
        ItemStack output = new ItemStack(out[0], recipe.count(), out[1]);
        if (recipe.shaped()) return new ShapedRecipe(recipe.width(), recipe.height(), cells.toArray(new ItemStack[0]), output);
        return cells.isEmpty() ? null : new ShapelessRecipe(output, cells);
    }

    /** What an ingredient takes, as one stack: any metadata of an item when it takes several, else the first Beta had. */
    private static ItemStack cell(List<net.minecraft.world.item.Item> options) {
        int[] first = null;
        boolean any = false;
        for (var option : options) {
            int[] id = StacksB173.vanillaId(option);
            if (id == null) continue;
            if (first == null) first = id;
            else any |= id[0] == first[0] && id[1] != first[1];
        }
        if (first == null) return null;
        // Beta wrote a block without kinds as "any metadata"
        return new ItemStack(first[0], 1, any || first[0] < 256 && !KINDS.contains(first[0]) ? -1 : first[1]);
    }

    /** Beta's blocks whose metadata is a kind: saplings, logs, leaves, tall grass, wool, slabs. */
    private static final Set<Integer> KINDS = Set.of(6, 17, 18, 31, 35, 44);

    private static Map<Integer, ItemStack> gameSmelting() {
        if (gameSmelting != null) return gameSmelting;
        Map<Integer, ItemStack> out = new LinkedHashMap<>();
        for (var entry : org.kylebeep.legacyconnector.core.ModernSmelting.entries()) {
            int[] in = StacksB173.vanillaId(entry.input()), result = StacksB173.vanillaId(entry.result().getItem());
            if (in != null && result != null) out.putIfAbsent(in[0], new ItemStack(result[0], entry.result().getCount(), result[1]));
        }
        return gameSmelting = out;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static synchronized void fillSmelting(Map recipes) {
        if (smeltingFilled) return;
        smeltingFilled = true;
        var game = gameSmelting();
        synchronized (recipes) {
            game.forEach(recipes::putIfAbsent);
        }
    }

    /** Whether the game makes this of the input anyway (a mod may write the game's own entry again). */
    private static boolean smeltsAsTheGame(int input, ItemStack result) {
        ItemStack game = gameSmelting().get(input);
        return game != null && game.itemId == result.itemId && game.count == result.count && game.getDamage() == result.getDamage();
    }

    /** Whether this is the object the layer put into the furnace map for one of the game's recipes. */
    public static synchronized boolean isGameSmelting(ItemStack result) {
        if (gameSmelting != null) for (ItemStack s : gameSmelting.values()) if (s == result) return true;
        return false;
    }

    /** The recipes that count now: what the API got and the lists still hold, then what mods put into the lists themselves. */
    @SuppressWarnings("rawtypes")
    private static List<Recipe> current() {
        Set<Object> known = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (Recipe r : RECIPES) if (r.listed() != null) known.add(r.listed());
        Set<Object> listed = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        List<Recipe> direct = new ArrayList<>();
        List crafting = CraftingRecipeManager.INSTANCE.recipes;
        for (Object o : crafting == null ? new Object[0] : crafting.toArray()) {
            if (o == null || !listed.add(o) || known.contains(o) || GAME_CRAFTING.containsKey(o)) continue;
            Recipe r = direct(o);
            if (r != null) direct.add(r);
        }
        Map<Object, Object> smelting = smelting();
        for (var e : smelting.entrySet()) {
            if (!(e.getKey() instanceof Integer input) || !(e.getValue() instanceof ItemStack result) || known.contains(result) || smeltsAsTheGame(input, result)) continue;
            direct.add(new Recipe("smelting", result, new Object[0], input, owner(result), result));
        }
        List<Recipe> out = new ArrayList<>();
        for (Recipe r : RECIPES) {
            if (r.listed() == null || (r.kind().equals("smelting") ? smelting.get(r.smeltInput()) == r.listed() : listed.contains(r.listed()))) out.add(r);
        }
        out.addAll(direct);
        return out;
    }

    private static Map<Object, Object> smelting() {
        Map<?, ?> map = SmeltingRecipeManager.INSTANCE.recipes;
        if (map == null) return Map.of();
        synchronized (map) {
            return new LinkedHashMap<>(map);
        }
    }

    private static LegacyModRecord owner(ItemStack output) {
        Item item = output != null && output.itemId >= 0 && output.itemId < Item.ITEMS.length ? Item.ITEMS[output.itemId] : null;
        return item != null && item.mcc$owner instanceof LegacyModRecord mod ? mod : null;
    }

    /** A recipe object a mod put into the list: Beta's two classes as data, any other class runs itself. */
    private static Recipe direct(Object o) {
        if (!(o instanceof CraftingRecipe recipe)) return null;
        if (o.getClass() == ShapedRecipe.class) {
            ShapedRecipe shaped = (ShapedRecipe) o;
            List<Object> in = new ArrayList<>(), key = new ArrayList<>();
            for (int y = 0; y < shaped.height; y++) {
                StringBuilder row = new StringBuilder();
                for (int x = 0; x < shaped.width; x++) {
                    ItemStack cell = shaped.input[x + y * shaped.width];
                    char c = cell == null ? ' ' : (char) ('a' + x + y * shaped.width);
                    row.append(c);
                    if (cell != null) key.addAll(List.of(c, cell));
                }
                in.add(row.toString());
            }
            in.addAll(key);
            return new Recipe("shaped", shaped.output, in.toArray(), 0, owner(shaped.output), o);
        }
        if (o.getClass() == ShapelessRecipe.class) {
            ShapelessRecipe shapeless = (ShapelessRecipe) o;
            return new Recipe("shapeless", shapeless.output, shapeless.input.toArray(), 0, owner(shapeless.output), o);
        }
        ItemStack output;
        try {
            output = recipe.getOutput();
        } catch (RuntimeException | LinkageError e) {
            output = null; // one whose result depends on the grid
        }
        return new Recipe("custom", output, new Object[0], 0, owner(output), o);
    }

    /** The game's crafting recipes a mod took out of the list. */
    static synchronized Set<ResourceLocation> removedCrafting() {
        if (!craftingFilled) return Set.of();
        Set<Object> listed = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        if (CraftingRecipeManager.INSTANCE.recipes != null) for (Object o : CraftingRecipeManager.INSTANCE.recipes.toArray()) listed.add(o);
        Set<ResourceLocation> out = new java.util.TreeSet<>();
        GAME_CRAFTING.forEach((view, id) -> {
            if (!listed.contains(view)) out.add(id);
        });
        return out;
    }

    /** The modern items whose smelting a mod took out of the furnace map or gave another result: the map had one result per input. */
    public static synchronized Set<String> removedSmelting() {
        if (!smeltingFilled && RECIPES.stream().noneMatch(r -> r.kind().equals("smelting"))) return Set.of();
        Map<Object, Object> now = smelting();
        Set<Integer> gone = new HashSet<>();
        gameSmelting().forEach((input, result) -> {
            Object is = now.get(input);
            if (is == null ? smeltingFilled : is instanceof ItemStack s && !smeltsAsTheGame(input, s)) gone.add(input);
        });
        Set<String> out = new java.util.TreeSet<>();
        if (!gone.isEmpty()) for (var entry : org.kylebeep.legacyconnector.core.ModernSmelting.entries()) {
            int[] id = StacksB173.vanillaId(entry.input());
            if (id != null && gone.contains(id[0])) out.add(BuiltInRegistries.ITEM.getKey(entry.input()).toString());
        }
        return out;
    }

    /** Files above the game's own that take the removed crafting recipes out. */
    public static void generateRemovals(Map<String, Supplier<byte[]>> out) {
        Set<ResourceLocation> ids = removedCrafting();
        byte[] bytes = org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaRecipes1710.DISABLED.getBytes(StandardCharsets.UTF_8);
        for (ResourceLocation id : ids) out.put("data/" + id.getNamespace() + "/recipe/" + id.getPath() + ".json", () -> bytes);
        if (!ids.isEmpty()) LOG.info("b1.7.3 mods took {} of the game's crafting recipes out of the list: {}", ids.size(), ids);
    }

    private static Long generatedState;

    private static long state() {
        // asked every few seconds: one pass over the lists, a mod may have put a hundred thousand recipes into them
        long h = RECIPES.size(), gameNow = 0, game = 0;
        if (CraftingRecipeManager.INSTANCE.recipes != null) for (Object o : CraftingRecipeManager.INSTANCE.recipes) {
            // the game's own come into the list when a mod first looks: only one that is missing then is a change
            if (GAME_CRAFTING.containsKey(o)) gameNow += System.identityHashCode(o);
            else h = h * 31 + System.identityHashCode(o);
        }
        if (craftingFilled) for (Object o : GAME_CRAFTING.keySet()) game += System.identityHashCode(o);
        for (var e : smelting().entrySet()) {
            if (e.getKey() instanceof Integer input && e.getValue() instanceof ItemStack result && !smeltsAsTheGame(input, result)) h = (h * 31 + input) * 31 + System.identityHashCode(result);
        }
        return h * 31 + (game - gameNow);
    }

    /** Whether a mod changed the lists after the pack was made. */
    public static synchronized boolean changedSinceGenerate() {
        if (generatedState == null) return false;
        try {
            return state() != generatedState;
        } catch (java.util.ConcurrentModificationException e) {
            return false; // being edited: looked at again on the next check
        }
    }

    public static synchronized int size() {
        return RECIPES.size();
    }
    /** The damage values the recipes make of each item, in recipe order (an item with subtypes made only by crafting has no other list in Beta). */
    public static synchronized Map<Integer,Set<Integer>> craftedDamages(){
        var damages=new java.util.HashMap<Integer,Set<Integer>>();
        for(var recipe:current())if(recipe.output()!=null&&recipe.output().getDamage()>=0)
            damages.computeIfAbsent(recipe.output().itemId,k->new java.util.LinkedHashSet<>()).add(recipe.output().getDamage());
        return damages;
    }
    public static synchronized java.util.Set<Integer> craftedItemIds(){
        var ids=new java.util.LinkedHashSet<Integer>();for(var recipe:current())if(recipe.output()!=null)ids.add(recipe.output().itemId);return java.util.Set.copyOf(ids);
    }

    // ------------------------------------------------------------------ lookups for mods' own crafting tables and furnaces

    private static final java.util.concurrent.ConcurrentHashMap<Integer, Object> SMELTED = new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile Object smeltedFor;
    private static final Object NONE = new Object();

    private static net.minecraft.server.MinecraftServer server() {
        return net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
    }

    /**
     * {@code FurnaceRecipes.getSmeltingResult(id)} for an id no mod added a recipe for: the modern smelting recipe of the legacy item, as a
     * legacy stack (cached per id while the recipe table stays the same). Null without a server (a remote client) or recipe.
     */
    public static ItemStack smeltResult(int id, ItemStack withoutServer) {
        return server() == null ? withoutServer : smeltResult(id);
    }

    private static ItemStack smeltResult(int id) {
        net.minecraft.server.MinecraftServer server = server();
        if (server == null) return null;
        var manager = server.getRecipeManager();
        if (smeltedFor != manager.byName) {
            SMELTED.clear();
            smeltedFor = manager.byName;
        }
        Object hit = SMELTED.computeIfAbsent(id, i -> {
            net.minecraft.world.item.ItemStack in = StacksB173.toModern(i, 1, 0);
            if (in.isEmpty()) return NONE;
            var input = new net.minecraft.world.item.crafting.SingleRecipeInput(in);
            ItemStack out = manager.getRecipeFor(net.minecraft.world.item.crafting.RecipeType.SMELTING, input, server.overworld())
                    .map(r -> StacksB173.toLegacy(r.value().assemble(input, server.registryAccess())))
                    .orElse(null);
            return out == null ? NONE : out;
        });
        return hit instanceof ItemStack s ? s.copy() : null;
    }

    /** {@code CraftingManager.findMatchingRecipe}: the modern recipe manager's result for the grid, as a legacy stack. */
    public static ItemStack craft(legacyconnector.vb1_7_3.net.minecraft.inventory.CraftingInventory grid) {
        net.minecraft.server.MinecraftServer server = server();
        if (server == null || grid == null || grid.width <= 0) return null;
        int size = grid.size();
        int height = size / grid.width;
        List<net.minecraft.world.item.ItemStack> items = new ArrayList<>(grid.width * height);
        boolean any = false;
        for (int i = 0; i < grid.width * height; i++) {
            ItemStack s = grid.getStack(i);
            net.minecraft.world.item.ItemStack m = StacksB173.toModern(s);
            if (s != null && m.isEmpty()) return null;
            any |= !m.isEmpty();
            items.add(m);
        }
        if (!any) return null;
        var input = net.minecraft.world.item.crafting.CraftingInput.of(grid.width, height, items);
        try {
            return server.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, input, server.overworld())
                    .map(r -> StacksB173.toLegacy(r.value().assemble(input, server.registryAccess())))
                    .orElse(null);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Recipe JSON files under {@code data/<mod>/recipe/b173_*}. */
    public static synchronized void generate(Map<String, Supplier<byte[]>> out) {
        generated = failed = 0;
        var used = new org.kylebeep.legacyconnector.core.pack.UniqueNames();
        Set<String> shapeless = new HashSet<>();
        int again = 0;
        List<Recipe> recipes = current();
        generatedState = state();
        for (Recipe r : recipes) {
            try {
                if (r.kind().equals("shapeless") && !shapeless.add(orderless(r))) {
                    again++;
                    continue;
                }
                JsonObject json = switch (r.kind()) {
                    case "shaped" -> shapedJson(r);
                    case "shapeless" -> shapelessJson(r);
                    case "custom" -> customJson(r);
                    default -> smeltingJson(r);
                };
                if (json == null) {
                    failed++;
                    continue;
                }
                if (!org.kylebeep.legacyconnector.core.recipe.CraftingSize.fits(json)) continue; // it never matched in the old game either
                String ns = r.mod() != null ? r.mod().modernId : "legacyconnector";
                var item = r.output() == null ? null : StacksB173.modernItem(r.output().itemId, r.output().getDamage());
                var result = item == null ? ResourceLocation.fromNamespaceAndPath(ns, "grid") : BuiltInRegistries.ITEM.getKey(item);
                String base = "b173_" + r.kind() + "/" + result.getNamespace() + "_" + result.getPath();
                String path = used.of(ns, base);
                byte[] bytes = GSON.toJson(json).getBytes(StandardCharsets.UTF_8);
                out.put("data/" + ns + "/recipe/" + path + ".json", () -> bytes);
                generated++;
            } catch (RuntimeException e) {
                failed++;
                LOG.debug("b1.7.3 recipe for {} not translated: {}", r.output(), e.toString());
            }
        }
        if (!recipes.isEmpty()) LOG.info("b1.7.3 recipes: {} translated, {} not (unknown items), {} say again what another shapeless one does", generated, failed, again);
    }

    /**
     * What a shapeless recipe takes, in no order, and what it makes. A mod that wrote every order of its ingredients (four of 19 plants: 130321 recipes)
     * has one recipe per choice here (7315).
     */
    private static String orderless(Recipe r) {
        List<String> in = new ArrayList<>();
        for (Object o : r.inputs()) {
            in.add(o instanceof ItemStack s ? s.itemId + ":" + s.getDamage() : o instanceof Item i ? i.id + ":0" : o instanceof Block b ? b.id + ":-1" : "nothing");
        }
        in.sort(null);
        ItemStack out = r.output();
        return (out == null ? "nothing" : out.itemId + ":" + out.getDamage() + "*" + out.count) + in + (r.mod() == null ? "" : r.mod().modernId);
    }

    public static synchronized int[] counts() {
        return new int[] {generated, failed};
    }

    private static JsonObject customJson(Recipe r) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "legacyconnector:beta_recipe");
        o.addProperty("index", CustomRecipeB173.indexOf((CraftingRecipe) r.listed()));
        return o;
    }

    /** Collects the pattern of {@code addRecipe}'s arguments; answers where the keys start. */
    private static int rows(Object[] in, List<String> rows) {
        if (in.length > 0 && in[0] instanceof String[] array) {
            rows.addAll(List.of(array));
            return 1;
        }
        int i = 0;
        while (i < in.length && in[i] instanceof String s) {
            rows.add(s);
            i++;
        }
        return i;
    }

    private static JsonObject shapedJson(Recipe r) {
        List<String> rows = new ArrayList<>();
        Object[] in = r.inputs();
        int i = rows(in, rows);
        Map<Character, JsonElement> key = new LinkedHashMap<>();
        for (; i + 1 < in.length; i += 2) {
            if (!(in[i] instanceof Character c)) return null;
            JsonElement ing = ingredient(in[i + 1]);
            if (ing == null) return null;
            key.put(c, ing);
        }
        JsonArray pattern = new JsonArray();
        JsonObject keys = new JsonObject();
        boolean any = false;
        for (String row : rows) {
            String kept = keptRow(row, key.keySet());
            for (char c : kept.toCharArray()) {
                if (c == ' ') continue;
                keys.add(String.valueOf(c), key.get(c));
                any = true;
            }
            pattern.add(kept);
        }
        if (rows.isEmpty() || !any) return null;
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:crafting_shaped");
        o.addProperty("category", "misc");
        o.add("pattern", pattern);
        o.add("key", keys);
        JsonObject result = result(r.output());
        if (result == null) return null;
        o.add("result", result);
        return craftingResult(o, r);
    }

    /**
     * A pattern row as Beta's {@code CraftingManager.addRecipe} read it: a character without an ingredient is an empty slot (a key
     * defined twice and another never, a lower-case letter for an upper-case key); the recipe still crafted, with nothing there.
     */
    static String keptRow(String row, java.util.Set<Character> defined) {
        StringBuilder kept = new StringBuilder(row.length());
        for (char c : row.toCharArray()) kept.append(c != ' ' && defined.contains(c) ? c : ' ');
        return kept.toString();
    }

    private static JsonObject shapelessJson(Recipe r) {
        JsonArray ingredients = new JsonArray();
        for (Object input : r.inputs()) {
            JsonElement ing = ingredient(input);
            if (ing == null) return null;
            ingredients.add(ing);
        }
        if (ingredients.isEmpty()) return null;
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:crafting_shapeless");
        o.addProperty("category", "misc");
        o.add("ingredients", ingredients);
        JsonObject result = result(r.output());
        if (result == null) return null;
        o.add("result", result);
        return craftingResult(o, r);
    }

    private static JsonObject craftingResult(JsonObject recipe, Recipe legacy) {
        var stack = StacksB173.toModern(legacy.output());
        if (stack.getCount() <= stack.getMaxStackSize()) return recipe;
        recipe.getAsJsonObject("result").remove("count");
        recipe.remove("type");
        JsonObject wrapper = new JsonObject();
        wrapper.addProperty("type", "legacyconnector:oversized_" + legacy.kind());
        wrapper.add("recipe", recipe);
        wrapper.addProperty("count", stack.getCount());
        return wrapper;
    }

    private static JsonObject smeltingJson(Recipe r) {
        JsonElement ing = stackIngredient(r.smeltInput(), -1);
        JsonObject result = result(r.output());
        if (ing == null || result == null) return null;
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:smelting");
        o.addProperty("category", "misc");
        o.add("ingredient", ing);
        o.add("result", result);
        o.addProperty("experience", 0.1F);
        o.addProperty("cookingtime", 200);
        return o;
    }

    private static JsonElement ingredient(Object o) {
        if (o instanceof ItemStack s) return stackIngredient(s.itemId, s.getDamage());
        if (o instanceof Item i) return stackIngredient(i.id, 0);
        if (o instanceof Block b) return stackIngredient(b.id, -1);
        return null;
    }

    /** One item, or every variant of a vanilla id with metadata when any damage matches (-1). */
    static JsonElement stackIngredient(int id, int damage) {
        boolean wildcard=damage==-1;
        if (damage == -1) {
            int variants = switch (id) {
                case 35, 351 -> 16;
                case 17, 18, 6 -> 3;
                case 44 -> 4;
                default -> 1;
            };
            if (variants > 1 && VanillaB173.isVanillaId(id) && (Item.ITEMS[id] == null || Item.ITEMS[id].mcc$owner == null)) {
                JsonArray any = new JsonArray();
                for (int d = 0; d < variants; d++) {
                    var item = VanillaB173.modernItem(id, d);
                    if (item != null) any.add(itemIngredient(item));
                }
                return any.isEmpty() ? null : any;
            }
            damage = 0;
        }
        var item = StacksB173.modernItem(id, damage);
        if(item==null)return null;
        Item legacy=id>=0&&id<Item.ITEMS.length?Item.ITEMS[id]:null;
        if(!wildcard&&(item.components().has(net.minecraft.core.component.DataComponents.MAX_DAMAGE)
                ||item instanceof net.minecraft.world.item.BlockItem block&&block.getBlock() instanceof LegacyB173Block
                ||legacy!=null&&legacy.mcc$owner!=null&&legacy.hasSubtypes())){
            JsonObject ingredient=itemIngredient(item);
            ingredient.addProperty("type","legacyconnector:beta_metadata");
            ingredient.addProperty("metadata",damage);
            return ingredient;
        }
        return itemIngredient(item);
    }

    private static JsonObject itemIngredient(net.minecraft.world.item.Item item) {
        JsonObject o = new JsonObject();
        o.addProperty("item", BuiltInRegistries.ITEM.getKey(item).toString());
        return o;
    }

    private static JsonObject result(ItemStack legacy) {
        if (legacy == null) return null;
        var stack = StacksB173.toModern(legacy.itemId, Math.max(1, legacy.count), legacy.getDamage());
        if (stack.isEmpty()) return null;
        return result(stack);
    }

    /** Use the native stack codec so subtype data, block metadata and durability all survive recipe assembly. */
    static JsonObject result(net.minecraft.world.item.ItemStack stack){
        var json=net.minecraft.world.item.ItemStack.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE,stack).getOrThrow().getAsJsonObject();
        // JSON numbers come back as the narrowest NBT number (a damage of 4353 as a short), and a crafted stack would then not stack with
        // one the game made: custom data is written as SNBT, which keeps its tag types
        var data=stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        if(data!=null&&json.has("components")&&json.getAsJsonObject("components").has("minecraft:custom_data"))
            json.getAsJsonObject("components").addProperty("minecraft:custom_data",data.copyTag().toString());
        return json;
    }
}
