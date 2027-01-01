package org.kylebeep.legacyconnector.v1_12_2.bridge;

import org.kylebeep.legacyconnector.core.pack.SmeltingContent;
import org.kylebeep.legacyconnector.v1_12_2.UnitIds1122;
import org.kylebeep.legacyconnector.v1_12_2.adapter.LegacyRecipes1122;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.Ingredient;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.OreIngredient;
import legacyconnector.v1_12_2.net.minecraftforge.common.crafting.CompoundIngredient;
import net.minecraft.core.registries.BuiltInRegistries;
import org.kylebeep.legacyconnector.core.Ids;
import org.kylebeep.legacyconnector.v1_7_10.bridge.OreDictBridge;
import org.kylebeep.legacyconnector.core.recipe.StrictShapedRecipe;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Recipes registered by 1.12.2 code (shaped, shapeless, ore dictionary and furnace) become data pack recipes, named after their
 * registry name ({@code <mod>:<name>_code}) or, for smelting, {@code legacyconnector:smelting_1122/<output item>}, so data packs and
 * KubeJS can replace or remove them. A recipe removed from the legacy registries (CraftTweaker's {@code recipes.remove},
 * {@code furnace.remove}) is left out.
 */
public final class RecipeBridge1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Recipes");
    private static final Gson GSON = new Gson();
    private static final List<IRecipe> RECIPES = new ArrayList<>();
    private static final List<Object[]> SMELTING = new ArrayList<>();
    private static final Set<String> TAG_NAMES = new LinkedHashSet<>();
    /** The id each smelting input key got in the last generated pack. */
    private static volatile Map<Object, net.minecraft.resources.ResourceLocation> smeltingIds = Map.of();
    /** The recipe of the registry each generated crafting recipe is a copy of. */
    private static volatile Map<net.minecraft.resources.ResourceLocation, IRecipe> craftingIds = Map.of();

    /** The recipe of the registry that the crafting recipe {@code id} is a copy of, or null. */
    public static IRecipe craftingSource(net.minecraft.resources.ResourceLocation id) {
        return craftingIds.get(id);
    }

    /** Whether the furnace entry this recipe was made from takes the stack; null for a recipe of another origin. */
    public static Boolean oldSmelts(net.minecraft.resources.ResourceLocation id, net.minecraft.world.item.ItemStack stack) {
        for (var e : smeltingIds.entrySet()) {
            if (!e.getValue().equals(id)) continue;
            ItemStack in = (ItemStack) e.getKey(), asked = Stacks1122.fromModern(stack);
            return in.getItem() == asked.getItem() && (in.mcc$rawDamage() == 32767 || in.mcc$rawDamage() == asked.mcc$rawDamage());
        }
        return null;
    }

    /** Whether the game's crafting recipe still counts for a 1.12.2 grid: no longer when it stands for a registry entry that was removed or replaced. */
    static boolean answers(net.minecraft.resources.ResourceLocation id) {
        IRecipe made = craftingIds.get(id);
        return made != null ? Registries1122.RECIPES.containsValue(made) : GameRecipes1122.answers(id);
    }
    private static long generatedState;
    private static int generatedRemoved;
    private static final List<Table> TABLES = new ArrayList<>();

    /**
     * A crafting table of a native mod whose 1.12.2 recipe list legacy mods add to. The recipes become data of the mod's own recipe types.
     *
     * @param shapedType    the native recipe type with a pattern and a key
     * @param shapelessType the native type with a list of ingredients
     * @param suffix        keeps the files apart from those of ordinary recipes of the same name
     * @param extra         numbers every recipe of the table has
     * @param registered    the recipe objects registered now, by registry name; no code of a mod's runs to list them
     * @param reader        reads one of them
     */
    public record Table(String shapedType, String shapelessType, String suffix, Map<String, Integer> extra,
            Supplier<Map<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation, Object>> registered, java.util.function.Function<Object, TableRecipe> reader) {}

    /** A recipe of a {@link Table}: {@code width} is 0 for a recipe without a shape. */
    public record TableRecipe(int width, int height, List<Ingredient> input, ItemStack result) {}

    private RecipeBridge1122() {}

    public static synchronized void add(IRecipe recipe) {
        RECIPES.add(recipe);
    }

    public static synchronized void addTable(Table table) {
        TABLES.add(table);
    }

    /** Whether a recipe of the game was made from one of the table's registered recipes. */
    public static boolean isGenerated(Table table, net.minecraft.resources.ResourceLocation id) {
        for (var name : table.registered().get().keySet()) if (id.equals(tableId(table, name))) return true;
        return false;
    }

    private static net.minecraft.resources.ResourceLocation tableId(Table table, legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation name) {
        return net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(UnitIds1122.modernModId(name.getNamespace()),
                Ids.normalizePath(name.getPath()).replace('/', '_') + "_" + table.suffix() + "_code");
    }

    private static void generateTables(Map<String, Supplier<byte[]>> out) {
        for (Table table : TABLES) {
            table.registered().get().forEach((name, registered) -> {
                try {
                    TableRecipe recipe = table.reader().apply(registered);
                    JsonObject json = tableJson(table, recipe);
                    if (json == null) {
                        dropped(name, "an ingredient cannot be expressed (missing item or empty ore name), or the recipe lists none");
                        return;
                    }
                    var id = tableId(table, name);
                    for (Ingredient ing : recipe.input()) {
                        if (ing == null || !ownMatching(ing)) continue;
                        String how = "an ingredient has its own rule; the native table goes by the items it lists";
                        LOG.warn("Legacy recipe {}: {}", name, how);
                        org.kylebeep.legacyconnector.core.problems.LegacyProblems.record(org.kylebeep.legacyconnector.core.problems.LegacyProblems.Kind.WORKAROUND,
                                UnitIds1122.modernModId(name.getNamespace()), name.toString(), how);
                        break;
                    }
                    byte[] bytes = GSON.toJson(json).getBytes(StandardCharsets.UTF_8);
                    out.put("data/" + id.getNamespace() + "/recipe/" + id.getPath() + ".json", () -> bytes);
                } catch (RuntimeException | LinkageError e) {
                    LOG.warn("Could not translate legacy recipe {}: {}", name, e.toString());
                    dropped(name, e.toString());
                }
            });
        }
    }

    /** The recipe as data; null when an ingredient has no form there or there is none at all (a craft for nothing). */
    static JsonObject tableJson(Table table, TableRecipe recipe) {
        if (recipe.input().isEmpty()) return null;
        JsonObject json = recipe.width() > 0 ? pattern(null, table.shapedType(), recipe.width(), recipe.height(), recipe.input(), recipe.result())
                : list(null, table.shapelessType(), recipe.input(), recipe.result());
        if (json != null) table.extra().forEach(json::addProperty);
        return json;
    }

    /** The result a mod registered for a smelting input (empty when none; vanilla's own smelting recipes are not listed here). */
    public static synchronized Object[] smeltingFor(ItemStack stack) {
        var listed = legacyconnector.v1_12_2.net.minecraft.item.crafting.FurnaceRecipes.instance().getSmeltingList();
        Set<SmeltingContent.Entry> smelts = null;
        for (Object[] s : SMELTING) {
            ItemStack in = (ItemStack) s[0];
            if (in.getItem() == stack.getItem() && (in.mcc$rawDamage() == 32767 || in.mcc$rawDamage() == stack.mcc$rawDamage())
                    && !removedByDataPack(in)) {
                if (listed.containsKey(in)) return s;
                if (smelts == null) smelts = SmeltingContent.set(smeltingEntries(listed));
                if (smelts.contains(entry(in, (ItemStack) s[1]))) return s;
            }
        }
        return null;
    }

    public static synchronized void addSmelting(ItemStack input, ItemStack output, float xp) {
        SMELTING.add(new Object[] {input, output, xp});
    }

    public static synchronized void generate(Map<String, Supplier<byte[]>> out) {
        TAG_NAMES.clear();
        generatedState = state();
        generatedRemoved = GameRecipes1122.removed();
        var listed = legacyconnector.v1_12_2.net.minecraft.item.crafting.FurnaceRecipes.instance().getSmeltingList();
        Set<SmeltingContent.Entry> smelts = SmeltingContent.set(smeltingEntries(listed));
        Map<Object, net.minecraft.resources.ResourceLocation> ids = new java.util.IdentityHashMap<>();
        var used = new org.kylebeep.legacyconnector.core.pack.UniqueNames();
        int emptyResults = 0;
        Map<net.minecraft.resources.ResourceLocation, IRecipe> crafted = new java.util.HashMap<>();
        for (IRecipe r : RECIPES) {
            if (!Registries1122.RECIPES.containsValue(r)) continue; // removed (CraftTweaker, mods)
            if (GameRecipes1122.replaces(r)) continue; // written in the place of the game's recipe
            try {
                JsonObject json = crafting(r);
                var name = r.getRegistryName();
                if (json == null) continue;
                String ns = UnitIds1122.modernModId(name.getNamespace());
                String path = Ids.normalizePath(name.getPath()).replace('/', '_') + "_code";
                byte[] bytes = GSON.toJson(json).getBytes(StandardCharsets.UTF_8);
                out.put("data/" + ns + "/recipe/" + path + ".json", () -> bytes);
                crafted.put(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(ns, path), r);
            } catch (RuntimeException e) {
                // A recipe whose result item does not exist: the mod's blocks and items did not register (a required library is missing, the load
                // report says which): one summary line instead of one per recipe.
                if (String.valueOf(e.getMessage()).contains("empty result")) {
                    emptyResults++;
                    LOG.debug("Could not translate legacy recipe {}: {}", r.getRegistryName(), e.toString());
                } else {
                    org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("1.12.2 recipe conversion", r, e);
                    LOG.warn("Could not translate legacy recipe {}: {}", r.getRegistryName(), e.toString());
                }
                dropped(r, e.toString());
            }
        }
        if (emptyResults > 0) {
            LOG.warn("{} legacy recipes were dropped because their result is empty (items or blocks that are not registered; usually a mod whose required library is missing: see MISSING DEPENDENCY in the load report)", emptyResults);
        }
        for (Object[] s : SMELTING) {
            if (!listed.containsKey(s[0]) && !smelts.contains(entry((ItemStack) s[0], (ItemStack) s[1]))) continue;
            try {
                JsonObject o = new JsonObject();
                o.addProperty("type", "minecraft:smelting");
                o.addProperty("category", "misc");
                JsonElement ing = ingredient(Ingredient.fromStacks((ItemStack) s[0]));
                if (ing == null) {
                    org.kylebeep.legacyconnector.core.problems.LegacyProblems.record(org.kylebeep.legacyconnector.core.problems.LegacyProblems.Kind.DROPPED_RECIPE, "(smelting)", "smelting " + s[0], "the input cannot be expressed");
                    continue;
                }
                o.add("ingredient", ing);
                o.add("result", result((ItemStack) s[1]));
                o.addProperty("experience", legacyconnector.v1_12_2.net.minecraft.item.crafting.FurnaceRecipes.mcc$experience((ItemStack) s[1], (Float) s[2]));
                o.addProperty("cookingtime", 200);
                byte[] bytes = GSON.toJson(o).getBytes(StandardCharsets.UTF_8);
                var outId = BuiltInRegistries.ITEM.getKey(Stacks1122.toModern((ItemStack) s[1]).getItem());
                String path = used.of("legacyconnector", "smelting_1122/" + outId.getNamespace() + "/" + outId.getPath());
                out.put("data/legacyconnector/recipe/" + path + ".json", () -> bytes);
                ids.put(s[0], net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", path));
            } catch (RuntimeException e) {
                org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("1.12.2 furnace recipe conversion", null, e);
                LOG.warn("Could not translate a legacy furnace recipe: {}", e.toString());
            }
        }
        smeltingIds = ids;
        craftingIds = crafted;
        generateTables(out);
        generateTags(out);
    }

    /** The recipe as data; null when it has no form there (recorded as dropped, if it is of a class that should have one). */
    private static JsonObject crafting(IRecipe r) {
        JsonObject json = !(r instanceof ListedGrid1122 s) ? null : s.mcc$shaped() ? shaped(r, s) : shapeless(r, s);
        var name = r.getRegistryName();
        if (json == null) {
            if (r instanceof ListedGrid1122) {
                dropped(r, "an ingredient cannot be expressed (missing item or empty ore name)");
                return null;
            }
            if (name == null || !LegacyRecipes1122.overridesLogic(r)) return null;
            // a recipe class of the mod's own (IC2's electric-item recipes): the legacy object decides everything
            json = new JsonObject();
            json.addProperty("type", LegacyRecipes1122.customType());
            json.addProperty("legacy", name.toString());
        } else if (LegacyRecipes1122.overridesLogic(r)) {
            // the mod's own matching or result (upgrades keeping NBT, kits that fit one tier): the pattern is the data pack's, the logic the legacy object's
            json.addProperty("type", r instanceof ListedGrid1122 s && s.mcc$shaped() ? LegacyRecipes1122.shapedType() : LegacyRecipes1122.shapelessType());
            json.addProperty("legacy", name.toString());
        }
        return json;
    }

    /**
     * The data of a mod's recipe that took the place of one of the game's: as any other, but a class of the mod's own keeps the pattern it lists, so the
     * recipe book and recipe viewers show it where the game's was. Null when it cannot be crafted at all.
     */
    static synchronized byte[] inPlace(IRecipe r) {
        try {
            JsonObject json = null;
            if (!(r instanceof ListedGrid1122) && !r.isDynamic() && LegacyRecipes1122.overridesLogic(r)) {
                List<Ingredient> listed = new ArrayList<>();
                for (Ingredient ing : r.getIngredients()) listed.add(ing == null || ing == Ingredient.EMPTY ? Ingredient.EMPTY : Ingredient.fromStacks(ing.mcc$listedStacks()));
                if (!listed.isEmpty()) {
                    json = r instanceof legacyconnector.v1_12_2.net.minecraftforge.common.crafting.IShapedRecipe s && listed.size() == s.getRecipeWidth() * s.getRecipeHeight()
                            ? pattern(null, LegacyRecipes1122.shapedType(), s.getRecipeWidth(), s.getRecipeHeight(), listed, r.getRecipeOutput())
                            : listed.contains(Ingredient.EMPTY) ? null : list(null, LegacyRecipes1122.shapelessType(), listed, r.getRecipeOutput());
                }
                if (json != null) json.addProperty("legacy", r.getRegistryName().toString());
            }
            if (json == null) json = crafting(r);
            return json == null ? null : GSON.toJson(json).getBytes(StandardCharsets.UTF_8);
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Could not translate legacy recipe {}, which replaces the game's: {}", r.getRegistryName(), e.toString());
            dropped(r, e.toString());
            return null;
        }
    }

    /** A digest of the legacy recipe registry and smelting list, to notice recipes added or removed after the last generation. */
    private static long state() {
        long h = RECIPES.size() * 31L + SMELTING.size();
        for (IRecipe r : Registries1122.RECIPES.recorded()) if (!GameRecipes1122.isGame(r)) h = h * 31 + System.identityHashCode(r);
        h = h * 31 + GameRecipes1122.removed();
        for (Table table : TABLES) for (var e : table.registered().get().entrySet()) h = (h * 31 + e.getKey().hashCode()) * 31 + System.identityHashCode(e.getValue());
        var listed = legacyconnector.v1_12_2.net.minecraft.item.crafting.FurnaceRecipes.instance().getSmeltingList();
        return h * 31 + SmeltingContent.digest(smeltingEntries(listed));
    }

    /** The furnace list by content (see {@link SmeltingContent}: a mod's list may hand out copies). */
    static List<SmeltingContent.Entry> smeltingEntries(Map<ItemStack, ItemStack> list) {
        List<SmeltingContent.Entry> out = new ArrayList<>();
        synchronized (list) {
            list.forEach((in, result) -> {
                if (in != null && result != null) out.add(entry(in, result));
            });
        }
        return out;
    }

    static SmeltingContent.Entry entry(ItemStack in, ItemStack result) {
        return new SmeltingContent.Entry(new SmeltingContent.Side(in.getItem(), in.mcc$rawDamage(), 1, in.getTagCompound()),
                new SmeltingContent.Side(result.getItem(), result.mcc$rawDamage(), result.getCount(), result.getTagCompound()));
    }

    public static boolean changedSinceGenerate() {
        return (!RECIPES.isEmpty() || GameRecipes1122.removed() > 0 || generatedRemoved > 0 || !SMELTING.isEmpty() || !TABLES.isEmpty()) && state() != generatedState;
    }

    /** Whether a data pack or KubeJS removed the modern smelting recipe made from this legacy input key. */
    private static boolean removedByDataPack(Object input) {
        var id = smeltingIds.get(input);
        if (id == null) return false;
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server != null && server.getRecipeManager().byKey(id).isEmpty();
    }

    private static void dropped(IRecipe r, String why) {
        try {
            dropped(r.getRegistryName(), why);
        } catch (RuntimeException e) {
            // a recipe that cannot name itself is not worth more than the warning already logged
        }
    }

    private static void dropped(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation name, String why) {
        org.kylebeep.legacyconnector.core.problems.LegacyProblems.record(org.kylebeep.legacyconnector.core.problems.LegacyProblems.Kind.DROPPED_RECIPE,
                name == null ? "(unnamed)" : UnitIds1122.modernModId(name.getNamespace()), String.valueOf(name), why);
    }

    private static JsonObject shaped(IRecipe r, ListedGrid1122 s) {
        boolean oneWay = r instanceof legacyconnector.v1_12_2.net.minecraftforge.oredict.ShapedOreRecipe ore && !ore.mcc$mirrored();
        return pattern(r, oneWay ? StrictShapedRecipe.TYPE : "minecraft:crafting_shaped", s.mcc$width(), s.mcc$height(), s.mcc$items(), r.getRecipeOutput());
    }

    /** {@code owner}: the crafting recipe a mod's own ingredient is asked through ({@link #ingredient(IRecipe, List, int)}), or null. */
    private static JsonObject pattern(IRecipe owner, String type, int width, int height, List<Ingredient> input, ItemStack output) {
        JsonObject o = new JsonObject();
        o.addProperty("type", type);
        o.addProperty("category", "misc");
        Map<String, Character> letters = new LinkedHashMap<>();
        JsonObject key = new JsonObject();
        JsonArray pattern = new JsonArray();
        char next = 'A';
        for (int y = 0; y < height; y++) {
            StringBuilder row = new StringBuilder();
            for (int x = 0; x < width; x++) {
                Ingredient ing = input.get(x + y * width);
                JsonElement j = owner == null ? ingredient(ing) : ingredient(owner, input, x + y * width);
                if (j == null) {
                    if (ing != null && ing != Ingredient.EMPTY) return null; // it cannot be expressed, or fits nothing: a blank would make the recipe cheaper
                    row.append(' ');
                    continue;
                }
                String text = j.toString();
                Character c = letters.get(text);
                if (c == null) {
                    c = next++;
                    letters.put(text, c);
                    key.add(String.valueOf(c), j);
                }
                row.append(c);
            }
            pattern.add(row.toString());
        }
        if (key.size() == 0) return null;
        o.add("pattern", pattern);
        o.add("key", key);
        o.add("result", result(output));
        return o;
    }

    private static JsonObject shapeless(IRecipe r, ListedGrid1122 s) {
        return list(r, "minecraft:crafting_shapeless", s.mcc$items(), r.getRecipeOutput());
    }

    private static JsonObject list(IRecipe owner, String type, List<Ingredient> input, ItemStack output) {
        JsonObject o = new JsonObject();
        o.addProperty("type", type);
        o.addProperty("category", "misc");
        JsonArray ings = new JsonArray();
        for (int i = 0; i < input.size(); i++) {
            JsonElement j = owner == null ? ingredient(input.get(i)) : ingredient(owner, input, i);
            if (j == null) return null;
            ings.add(j);
        }
        o.add("ingredients", ings);
        o.add("result", result(output));
        return o;
    }

    /** The stack a recipe names, empty when the running mod has no such subtype ({@link ItemBridge1122#missingSubtype}): the recipe is left out. */
    private static net.minecraft.world.item.ItemStack named(ItemStack stack) {
        if (stack != null && !stack.isEmpty() && ItemBridge1122.missingSubtype(stack.getItem(), stack.mcc$rawDamage())) return net.minecraft.world.item.ItemStack.EMPTY;
        return Stacks1122.toModern(stack);
    }

    private static JsonElement result(ItemStack output) {
        net.minecraft.world.item.ItemStack modern = named(output).copy();
        if (modern.isEmpty()) throw new IllegalArgumentException("empty result");
        if (modern.getCount() > modern.getMaxStackSize()) modern.setCount(modern.getMaxStackSize());
        return org.kylebeep.legacyconnector.core.pack.RecipeStacks.encode(modern);
    }

    /**
     * The JSON of one slot of a recipe. An ingredient whose matching is a mod's own code asks that code, through the recipe's slot. A shapeless recipe whose
     * ingredients are all simple never did in 1.12.2: it counted the items they list.
     */
    static JsonElement ingredient(IRecipe r, List<Ingredient> slots, int slot) {
        Ingredient ing = slots.get(slot);
        if (ing == null || ing == Ingredient.EMPTY || !ownMatching(ing)) return ingredient(ing);
        if (r instanceof ListedGrid1122 s && !s.mcc$shaped() && slots.stream().allMatch(i -> i == null || i.isSimple())) {
            List<ItemStack> counted = new ArrayList<>();
            for (int packed : ing.getValidItemStacksPacked()) {
                counted.add(legacyconnector.v1_12_2.net.minecraft.client.util.RecipeItemHelper.unpack(packed));
            }
            return ingredient(Ingredient.fromStacks(counted.toArray(new ItemStack[0])));
        }
        int first = 0;
        while (slots.get(first) != ing) first++;
        // the parts of a mixed one are asked each for itself, so its ore names stay tags
        if (ing.getClass() == CompoundIngredient.class && !((CompoundIngredient) ing).getChildren().contains(Ingredient.EMPTY)) {
            List<JsonElement> parts = new ArrayList<>();
            int part = 0;
            for (Ingredient child : ((CompoundIngredient) ing).getChildren()) {
                parts.add(child != null && ownMatching(child) ? asked(r, first, part, child) : ingredient(child));
                part++;
            }
            return compound(parts);
        }
        return asked(r, first, -1, ing);
    }

    /** The ingredient that asks the legacy one in the recipe's slot, or one part of it. */
    private static JsonObject asked(IRecipe r, int slot, int part, Ingredient ing) {
        JsonObject o = new JsonObject();
        o.addProperty("type", LegacyRecipes1122.ingredientType());
        o.addProperty("legacy", r.getRegistryName().toString());
        o.addProperty("slot", slot);
        if (part >= 0) o.addProperty("part", part);
        JsonArray shown = new JsonArray();
        for (var stack : shown(ing)) shown.add(org.kylebeep.legacyconnector.core.pack.RecipeStacks.encode(stack, StoredEnchantments1122.NAMES));
        o.add("stacks", shown);
        return o;
    }

    /**
     * Whether the ingredient's own code decides what it, or a part of it, takes (or a part takes the empty slot, which no data pack ingredient does): a
     * mod's class with its own apply, or a class of the layer that says so.
     */
    static boolean ownMatching(Ingredient ing) {
        if (ing.mcc$ownMatching()) return true;
        for (Class<?> c = ing.getClass(); c != null && !c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
            if (org.kylebeep.legacyconnector.util.OwnMethods.declaresAny(c, m -> !m.isBridge() && !m.isStatic() && m.name().equals("apply") && m.count() == 1)) return true;
        }
        if (!(ing instanceof CompoundIngredient all)) return false;
        for (Ingredient child : all.getChildren()) if (child == Ingredient.EMPTY || child != null && ownMatching(child)) return true;
        return false;
    }

    /** What recipe viewers show for the ingredient: its own stacks, a wildcard as every subtype. */
    private static List<net.minecraft.world.item.ItemStack> shown(Ingredient ing) {
        List<net.minecraft.world.item.ItemStack> out = new ArrayList<>();
        ItemStack[] stacks = ing.mcc$listedStacks();
        if (stacks != null) for (ItemStack stack : stacks) {
            if (stack == null || stack.isEmpty()) continue;
            if (stack.mcc$rawDamage() != OreDictionary.WILDCARD_VALUE) {
                var modern = named(stack);
                if (!modern.isEmpty()) out.add(modern.copyWithCount(1));
                continue;
            }
            var base = ItemBridge1122.modern(stack.getItem(), 0);
            if (base != null) out.add(new net.minecraft.world.item.ItemStack(base));
            for (String id : variants(stack)) out.add(new net.minecraft.world.item.ItemStack(BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(id))));
        }
        return out;
    }

    /** Each part as it is alone: items and tags in one list, NeoForge's compound ingredient when a part needs more (its NBT). */
    private static JsonElement compound(CompoundIngredient all) {
        List<JsonElement> children = new ArrayList<>();
        for (Ingredient child : all.getChildren()) children.add(ingredient(child));
        return compound(children);
    }

    static JsonElement compound(List<JsonElement> children) {
        Set<JsonElement> parts = new LinkedHashSet<>();
        boolean plain = true;
        for (JsonElement j : children) {
            if (j == null) continue;
            if (j.isJsonArray()) j.getAsJsonArray().forEach(parts::add);
            else if (j.getAsJsonObject().has("children")) j.getAsJsonObject().getAsJsonArray("children").forEach(parts::add);
            else parts.add(j);
        }
        for (JsonElement part : parts) plain &= !part.getAsJsonObject().has("type");
        if (parts.size() < 2) return parts.isEmpty() ? null : parts.iterator().next();
        JsonArray list = new JsonArray();
        parts.forEach(list::add);
        if (plain) return list;
        JsonObject o = new JsonObject();
        o.addProperty("type", "neoforge:compound");
        o.add("children", list);
        return o;
    }

    /** Ingredient JSON, or null for an empty or inexpressible ingredient. */
    private static JsonElement ingredient(Ingredient ing) {
        JsonElement own = listed(ing);
        // an ingredient of the game's own recipe in a mod's: also what the game's recipe takes (its tags hold the woods 1.12 did not have)
        return own == null || ing.mcc$game == null ? own : compound(java.util.Arrays.asList(own, ing.mcc$game.json()));
    }

    private static JsonElement listed(Ingredient ing) {
        if (ing == null || ing == Ingredient.EMPTY) return null;
        if (ing instanceof OreIngredient ore) return tag(ore.mcc$ore());
        if (ing instanceof CompoundIngredient all) return compound(all);
        if (ing.mcc$source instanceof String name) return tag(name);
        JsonElement shown = shownWithNbt(ing);
        if (shown != null) return shown;
        if (ing instanceof legacyconnector.v1_12_2.net.minecraftforge.common.crafting.IngredientNBT nbt && nbt.mcc$stack() != null) {
            // an exact stack with NBT (potions, enchanted books...): a data component ingredient, so only that variant matches
            var modern = org.kylebeep.legacyconnector.core.LegacyStackData.withoutCaps(named(nbt.mcc$stack())); // it compared the share tag
            if (!modern.isEmpty() && !modern.getComponentsPatch().isEmpty()) {
                try {
                    return org.kylebeep.legacyconnector.core.pack.RecipeStacks.ingredient(modern, StoredEnchantments1122.NAMES);
                } catch (RuntimeException e) {
                    // fall through to the plain item
                }
            }
        }
        Set<String> ids = new LinkedHashSet<>();
        for (ItemStack stack : ing.mcc$listedStacks()) {
            if (stack.isEmpty()) continue;
            if (stack.mcc$rawDamage() == OreDictionary.WILDCARD_VALUE) {
                var base = ItemBridge1122.modern(stack.getItem(), 0);
                if (base != null) ids.add(BuiltInRegistries.ITEM.getKey(base).toString());
                for (var v : variants(stack)) ids.add(v);
            } else {
                var modern = named(stack);
                if (!modern.isEmpty()) ids.add(BuiltInRegistries.ITEM.getKey(modern.getItem()).toString());
            }
        }
        ids.remove("minecraft:air");
        // a mod ore's deepslate variant is that ore: recipes take it and it is in the ore's tags
        for (String id : new java.util.ArrayList<>(ids)) {
            var twin = TwinOres1122.deepslateForm(BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(id)));
            if (twin != null) ids.add(BuiltInRegistries.ITEM.getKey(twin).toString());
        }
        if (ids.isEmpty()) return null;
        if (ids.size() == 1) {
            JsonObject j = new JsonObject();
            j.addProperty("item", ids.iterator().next());
            return j;
        }
        JsonArray arr = new JsonArray();
        for (String id : ids) {
            JsonObject j = new JsonObject();
            j.addProperty("item", id);
            arr.add(j);
        }
        return arr;
    }

    /** An ingredient registered as stacks with NBT: matched by item as 1.12 did, shown with the NBT (the tier of a machine). Null for others. */
    private static JsonElement shownWithNbt(Ingredient ing) {
        if (ing.getClass() != Ingredient.class) return null;
        List<net.minecraft.world.item.ItemStack> stacks = new ArrayList<>();
        boolean tagged = false;
        for (ItemStack stack : ing.mcc$listedStacks()) {
            if (stack.isEmpty()) continue;
            if (stack.mcc$rawDamage() == OreDictionary.WILDCARD_VALUE) return null;
            var modern = named(stack);
            if (modern.isEmpty()) continue;
            tagged |= stack.hasTagCompound();
            stacks.add(modern.copyWithCount(1));
        }
        if (!tagged) return null;
        try {
            return org.kylebeep.legacyconnector.core.pack.RecipeStacks.ingredient(stacks, LegacyRecipes1122.ShownStacks::of, "stacks");
        } catch (RuntimeException e) {
            return null; // the plain item
        }
    }

    private static List<String> variants(ItemStack stack) {
        List<String> out = new ArrayList<>();
        var base = ItemBridge1122.modern(stack.getItem(), 0);
        for (int meta : ItemBridge1122.subtypeMetas(stack.getItem())) {
            if (meta == 0) continue;
            var m = ItemBridge1122.modern(stack.getItem(), meta);
            if (m != null && m != base) out.add(BuiltInRegistries.ITEM.getKey(m).toString());
        }
        return out;
    }

    /** The ingredient JSON of one legacy stack (its item and subtype), for the rewrite of vanilla recipes. */
    public static JsonElement ingredientOfStack(ItemStack stack) {
        return ingredient(Ingredient.fromStacks(stack));
    }

    private static JsonElement tag(String oreName) {
        TAG_NAMES.add(oreName);
        JsonObject j = new JsonObject();
        j.addProperty("tag", OreDictBridge.tagFor(oreName).toString());
        return j;
    }

    private static void generateTags(Map<String, Supplier<byte[]>> out) {
        Map<String, Set<String>> tags = new LinkedHashMap<>();
        for (var e : OreDictionary.mcc$registrations().entrySet()) {
            Set<String> ids = tags.computeIfAbsent(e.getKey(), k -> new LinkedHashSet<>());
            for (ItemStack s : e.getValue()) {
                // a tag holds items, not metadata: a kind without an item of its own would put the first kind's in
                if (ItemBridge1122.unlistedSubtype(s.getItem(), s.mcc$rawDamage())) continue;
                JsonElement ing = ingredient(Ingredient.fromStacks(s));
                if (ing == null) continue;
                if (ing.isJsonArray()) for (JsonElement x : ing.getAsJsonArray()) ids.add(x.getAsJsonObject().get("item").getAsString());
                else if (ing.getAsJsonObject().has("item")) ids.add(ing.getAsJsonObject().get("item").getAsString());
            }
        }
        for (String name : TAG_NAMES) tags.computeIfAbsent(name, k -> new LinkedHashSet<>());
        // as the 1.7.10 export: a grouped common tag is also listed in its parent (c:ingots holds c:ingots/tin), and the blocks of mirrored
        // tags (storage blocks, logs, planks, saplings, wooden slabs and stairs) get the block tag. Ores have their block tags from ToolTags1122.
        var items = new org.kylebeep.legacyconnector.v1_7_10.bridge.CommonTags();
        Map<String, Set<String>> blockTags = new LinkedHashMap<>();
        Map<String, Set<String>> itemsOfBlock = null;
        for (var e : tags.entrySet()) {
            var tag = OreDictBridge.tagFor(e.getKey());
            items.add(tag.toString(), e.getValue());
            org.kylebeep.legacyconnector.v1_7_10.bridge.RecipeBridge.addFoodKind(items, e.getKey(), e.getValue());
            if (tags.get(e.getKey()).isEmpty()) items.tags().computeIfAbsent(tag.toString(), k -> new LinkedHashSet<>());
            if (!org.kylebeep.legacyconnector.v1_7_10.bridge.BlockTagMirror.mirrored(tag) || tag.toString().startsWith("c:ores")) continue;
            if (itemsOfBlock == null) itemsOfBlock = itemsOfBlocks();
            // a 1.12 block holds all its subtypes: it takes the tag only when every item of the block has it (a block of copper and tin is no copper block)
            for (var b : itemsOfBlock.entrySet()) {
                if (!b.getKey().startsWith("minecraft:") && e.getValue().containsAll(b.getValue()) && !java.util.Collections.disjoint(e.getValue(), b.getValue())) {
                    blockTags.computeIfAbsent(tag.toString(), k -> new LinkedHashSet<>()).add(b.getKey());
                }
            }
        }
        items.tags().forEach((tag, ids) -> writeTag(out, "item", tag, ids));
        blockTags.forEach((tag, ids) -> writeTag(out, "block", tag, ids));
    }

    /** Each modern block of a block item, by id, with the ids of every item that places it. */
    private static Map<String, Set<String>> itemsOfBlocks() {
        Map<String, Set<String>> out = new LinkedHashMap<>();
        for (var item : BuiltInRegistries.ITEM) {
            if (item instanceof net.minecraft.world.item.BlockItem bi) {
                out.computeIfAbsent(BuiltInRegistries.BLOCK.getKey(bi.getBlock()).toString(), k -> new LinkedHashSet<>()).add(BuiltInRegistries.ITEM.getKey(item).toString());
            }
        }
        return out;
    }

    private static void writeTag(Map<String, Supplier<byte[]>> out, String kind, String tagName, Set<String> ids) {
        org.kylebeep.legacyconnector.core.tags.TagFiles.add(out, kind, tagName, ids);
    }
}
