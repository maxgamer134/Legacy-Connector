package org.kylebeep.legacyconnector.v1_7_10.bridge;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.CraftingManager;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.FurnaceRecipes;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.IRecipe;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.ShapedRecipes;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.ShapelessRecipes;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.ShapedOreRecipe;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.ShapelessOreRecipe;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import org.kylebeep.legacyconnector.core.pack.SmeltingContent;
import org.kylebeep.legacyconnector.core.data.CompatComponents;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Legacy code-registered recipes become ordinary data-pack recipes, generated into the compatibility data pack
 * every time data packs (re)load. Ingredient translation:
 * <ul>
 *     <li>item/block with wildcard metadata -> every flattened variant of it;</li>
 *     <li>specific metadata -> the flattened variant (or a component ingredient for unflattened metadata);</li>
 *     <li>ore dictionary name -> the equivalent item tag (see {@link OreDictBridge}).</li>
 * </ul>
 * Each recipe gets a stable id, {@code <mod>:<kind>/<output item>} ({@code ic2:shaped/macerator}, {@code _2}... for further recipes
 * of the same output), so data packs and KubeJS can replace or remove it. A recipe that left the legacy registries (MineTweaker's
 * {@code recipes.remove}, {@code furnace.remove}, mods editing the lists) is left out the next time the pack is generated.
 */
public final class RecipeBridge {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Recipes");
    private static final Gson GSON = new Gson();

    private sealed interface Spec permits Shaped, Shapeless, Smelting, Custom {}

    // source: the IRecipe in the legacy crafting list, or the input key in the legacy smelting list; the recipe lives while it is listed.
    private record Shaped(String owner, Object source, ItemStack output, List<String> pattern, Map<Character, Object> key, int live) implements Spec {
        Shaped(String owner, Object source, ItemStack output, List<String> pattern, Map<Character, Object> key) {
            this(owner, source, output, pattern, key, -1);
        }
    }

    private record Shapeless(String owner, Object source, ItemStack output, List<Object> inputs) implements Spec {}

    private record Smelting(String owner, Object source, ItemStack input, ItemStack output, float xp) implements Spec {}

    /** A custom legacy IRecipe, kept as the object itself and named by its index in {@link #CUSTOM}. */
    private record Custom(String owner, Object source, int index) implements Spec {}

    private static final List<IRecipe> CUSTOM = new ArrayList<>();

    private static final List<Spec> RECIPES = new ArrayList<>();
    private static final Set<String> TAG_NAMES = new LinkedHashSet<>();
    /** The id each live recipe got in the last generated pack, by source (replaced as a whole on every generation). */
    private static volatile Map<Object, ResourceLocation> idOf = Map.of();
    private static volatile Set<ResourceLocation> bridgedIds = Set.of();

    /** True for the id of a recipe this bridge generated from a legacy registration. */
    public static boolean isBridged(ResourceLocation id) {
        return bridgedIds.contains(id);
    }

    /** The id a legacy recipe object got in the last generated pack, or null. */
    public static ResourceLocation idOf(Object source) {
        return idOf.get(source);
    }

    /** The registration behind each id of the last generated pack. */
    private static volatile Map<ResourceLocation, Spec> specOf = Map.of();

    private static Object source(Spec spec) {
        return switch (spec) {
            case Shaped s -> s.source;
            case Shapeless s -> s.source;
            case Smelting s -> s.source;
            case Custom c -> c.source;
        };
    }

    /** The legacy recipe object (or smelting input key) the recipe of this id was generated from, or null for one of another origin. */
    public static Object sourceOf(ResourceLocation id) {
        Spec spec = specOf.get(id);
        return spec == null ? null : source(spec);
    }

    /** Whether the furnace entry this recipe was made from takes the stack; null for a recipe of another origin or one a data pack changed. */
    public static Boolean oldSmelts(ResourceLocation id, net.minecraft.world.item.ItemStack stack) {
        if (!(specOf.get(id) instanceof Smelting s) || replacementOf(s.source) != null) return null;
        return FurnaceRecipes.smelting().func_151397_a(ItemStack.mcc$wrap(stack), s.input);
    }

    /** Whether the id is the copy of a smelting entry that is no longer in the legacy list. */
    public static boolean smeltingGone(ResourceLocation id, Map<?, ?> list) {
        return specOf.get(id) instanceof Smelting s && !list.containsKey(s.source) && !smeltingEntries(list).contains(entry(s.input, s.output));
    }

    /** The position of every translated crafting recipe in the legacy recipe list, by id. */
    public static Map<ResourceLocation, Integer> listOrder() {
        Map<ResourceLocation, Integer> out = new java.util.HashMap<>();
        Map<Object, ResourceLocation> ids = idOf;
        int n = 0;
        for (Object recipe : CraftingManager.getInstance().mcc$snapshot()) {
            n++;
            ResourceLocation id = ids.get(recipe);
            if (id != null) out.putIfAbsent(id, n);
        }
        return out;
    }

    /** The JSON text generated for each id in the last pack (the pack's own bytes), to tell a recipe a data pack or KubeJS changed from the translation. */
    private static volatile Map<ResourceLocation, byte[]> jsonOf = Map.of();
    /** {@link #state()} as the last generation saw it. */
    private static long generatedState;

    private RecipeBridge() {}

    private static void dropRecorded(Spec spec, String why) {
        switch (spec) {
            case Shaped s -> dropped(s.owner, s.output, why);
            case Shapeless s -> dropped(s.owner, s.output, why);
            case Smelting s -> dropped(s.owner, s.output, why);
            case Custom c -> org.kylebeep.legacyconnector.core.problems.LegacyProblems.record(org.kylebeep.legacyconnector.core.problems.LegacyProblems.Kind.DROPPED_RECIPE, c.owner, "custom recipe #" + c.index, why);
        }
    }

    /** Records a recipe left out of the data pack (counted per mod in the problems report). */
    private static void dropped(String owner, ItemStack output, String why) {
        String subject;
        try {
            subject = output == null ? "?" : itemId(output.mcc$modern());
        } catch (RuntimeException e) {
            subject = String.valueOf(output);
        }
        org.kylebeep.legacyconnector.core.problems.LegacyProblems.record(org.kylebeep.legacyconnector.core.problems.LegacyProblems.Kind.DROPPED_RECIPE, owner, subject, why);
    }

    private static String owner() {
        LegacyModContainer1710 c = LegacyModContainer1710.active();
        return c == null ? "legacyconnector" : c.record().modernId;
    }

    public static synchronized IRecipe addShaped(ItemStack output, Object[] params, boolean mirrored) {
        if (output == null) {
            // a result that is not there (an item of a library the layer replaced and has no counterpart for): 1.7.10 threw at
            // registration and took the rest of the mod's loading phase with it; the layer skips the recipe
            LOG.warn("Ignoring legacy shaped recipe {}: its result is an item that does not exist", java.util.Arrays.toString(params));
            return null;
        }
        List<String> pattern = new ArrayList<>();
        Map<Character, Object> key = new LinkedHashMap<>();
        int i = 0;
        if (params.length > 0 && params[0] instanceof String[] rows) {
            pattern.addAll(List.of(rows));
            i = 1;
        } else {
            while (i < params.length && params[i] instanceof String row) {
                pattern.add(row);
                i++;
            }
        }
        for (; i + 1 < params.length; i += 2) {
            key.put((Character) params[i], params[i + 1]);
        }
        ShapedOreRecipe recipe = new ShapedOreRecipe(output, params);
        if (output == null || pattern.isEmpty()) {
            LOG.warn("Ignoring malformed legacy shaped recipe for {}", output);
        } else {
            RECIPES.add(new Shaped(owner(), recipe, output.copy(), pattern, key));
        }
        CraftingManager.getInstance().mcc$track(recipe);
        return recipe;
    }

    public static synchronized void addShapeless(ItemStack output, Object[] params) {
        if (output == null) return;
        for (Object p : params) {
            if (p == null) {
                // an ingredient that is not there (an item of the old game that has no counterpart): 1.7.10 would have thrown at registration, the layer skips the recipe
                LOG.warn("Ignoring legacy shapeless recipe for {}: it names an item that does not exist", output);
                dropped(owner(), output, "an ingredient is an item that does not exist");
                return;
            }
        }
        ShapelessOreRecipe recipe = new ShapelessOreRecipe(output, params);
        RECIPES.add(new Shapeless(owner(), recipe, output.copy(), new ArrayList<>(List.of(params))));
        CraftingManager.getInstance().mcc$track(recipe);
    }

    /** Called by the legacy smelting list for every registration; {@code input} is the key it stored. */
    public static synchronized void addSmelting(ItemStack input, ItemStack output, float xp) {
        if (input == null || output == null) return;
        RECIPES.add(new Smelting(owner(), input, input.copy(), output.copy(), xp));
    }

    /** GameRegistry.addRecipe(IRecipe): listed in the legacy CraftingManager, which translates it. */
    public static void add(IRecipe recipe) {
        CraftingManager.getInstance().getRecipeList().add(recipe);
    }

    /** Translates a legacy recipe object into a data-pack recipe (called for everything added to the legacy list). */
    public static synchronized void addLegacyRecipe(IRecipe recipe) {
        if (recipe == null) return;
        if (recipe instanceof ShapedOreRecipe s) {
            addShapedSpec(s, s.getRecipeOutput(), s.mcc$args, overridesLogic(s, ShapedOreRecipe.class));
        } else if (recipe instanceof ShapelessOreRecipe s) {
            if (s.getRecipeOutput() != null && java.util.Arrays.stream(s.mcc$args).noneMatch(java.util.Objects::isNull)) {
                RECIPES.add(new Shapeless(owner(), s, s.getRecipeOutput().copy(), new ArrayList<>(List.of(s.mcc$args))));
            }
        } else if (recipe instanceof ShapedRecipes s) {
            int live = overridesLogic(s, ShapedRecipes.class) ? addCustom(s) : -1;
            List<String> pattern = new ArrayList<>();
            Map<Character, Object> key = new LinkedHashMap<>();
            Map<String, Character> symbols = new LinkedHashMap<>();
            for (int y = 0; y < s.recipeHeight; y++) {
                StringBuilder row = new StringBuilder();
                for (int x = 0; x < s.recipeWidth; x++) {
                    ItemStack in = s.recipeItems[x + y * s.recipeWidth];
                    if (in == null) {
                        row.append(' ');
                        continue;
                    }
                    // identity, not toString: items without a registry name all print the same (RedPower's cover and ingot made the jacketed wire ring solid, #310)
                    String id = System.identityHashCode(in.getItem()) + "@" + in.getItemDamage();
                    Character c = symbols.computeIfAbsent(id, k -> (char) ('A' + symbols.size()));
                    key.putIfAbsent(c, in);
                    row.append(c);
                }
                pattern.add(row.toString());
            }
            if (s.getRecipeOutput() != null) RECIPES.add(new Shaped(owner(), s, s.getRecipeOutput().copy(), pattern, key, live));
        } else if (recipe instanceof ShapelessRecipes s) {
            if (s.getRecipeOutput() != null) RECIPES.add(new Shapeless(owner(), s, s.getRecipeOutput().copy(), new ArrayList<Object>(s.recipeItems)));
        } else {
            // NEI recipe wrappers (Thermal Expansion's NEIRecipeWrapper) are IRecipes that make NEI's own crafting handlers skip a recipe; the
            // wrapper still delegates matching and the result to the recipe it wraps, so it crafts like it (the machine frame recipes)
            if (recipe.getClass().getName().contains(".nei.")) {
                IRecipe inner = wrapped(recipe);
                if (inner == null) return;
                if (inner instanceof ShapedOreRecipe so) {
                    addShapedSpec(recipe, so.getRecipeOutput(), so.mcc$args, true);
                    return;
                }
            }
            if (addDescribedGrid(recipe)) return;
            RECIPES.add(new Custom(owner(), recipe, CUSTOM.size()));
            CUSTOM.add(recipe);
        }
    }

    /**
     * A recipe class of a mod's own that describes its grid ({@code getWidth()}, {@code getHeight()}, {@code getIngredients()}: Forestry's
     * IDescriptiveRecipe, used for its farm blocks, machines and backpacks) is generated as a shaped recipe of that grid whose matching and
     * result stay the legacy object's, so recipe viewers show it; as an opaque custom recipe it crafted but JEI listed no recipe for its output.
     */
    private static boolean addDescribedGrid(IRecipe recipe) {
        try {
            Class<?> c = recipe.getClass();
            java.lang.reflect.Method w = Declared.publicMethod(c, "getWidth"), h = Declared.publicMethod(c, "getHeight"), g = Declared.publicMethod(c, "getIngredients");
            if (w.getReturnType() != int.class || h.getReturnType() != int.class || g.getReturnType() != Object[].class) return false;
            int width = (Integer) w.invoke(recipe), height = (Integer) h.invoke(recipe);
            Object[] cells = (Object[]) g.invoke(recipe);
            ItemStack output = recipe.getRecipeOutput();
            if (output == null || cells == null || width < 1 || height < 1 || width > 3 || height > 3 || cells.length < width * height) return false;
            List<String> pattern = new ArrayList<>();
            Map<Character, Object> key = new LinkedHashMap<>();
            boolean any = false;
            for (int y = 0; y < height; y++) {
                StringBuilder row = new StringBuilder();
                for (int x = 0; x < width; x++) {
                    Object in = cells[x + y * width];
                    if (in == null) {
                        row.append(' ');
                        continue;
                    }
                    char symbol = (char) ('A' + x + y * width);
                    key.put(symbol, in);
                    row.append(symbol);
                    any = true;
                }
                pattern.add(row.toString());
            }
            if (!any) return false;
            RECIPES.add(new Shaped(owner(), recipe, output.copy(), pattern, key, addCustom(recipe)));
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** True when a subclass of {@code base} supplies its own matching or result (NBT written into the result): it must stay a live legacy recipe. */
    private static boolean overridesLogic(IRecipe recipe, Class<?> base) {
        if (recipe.getClass() == base) return false;
        try {
            return Declared.publicOwner(recipe.getClass(), "getCraftingResult", legacyconnector.v1_7_10.net.minecraft.inventory.InventoryCrafting.class) != base
                    || Declared.publicOwner(recipe.getClass(), "matches", legacyconnector.v1_7_10.net.minecraft.inventory.InventoryCrafting.class,
                            legacyconnector.v1_7_10.net.minecraft.world.World.class) != base;
        } catch (ReflectiveOperationException | LinkageError e) {
            return false;
        }
    }

    /** The recipe a recipe-viewer wrapper delegates to ({@code getWrappedRecipe()}), or null. */
    private static IRecipe wrapped(IRecipe wrapper) {
        try {
            return Declared.publicMethod(wrapper.getClass(), "getWrappedRecipe").invoke(wrapper) instanceof IRecipe r ? r : null;
        } catch (ReflectiveOperationException | LinkageError e) {
            return null;
        }
    }

    private static int addCustom(IRecipe recipe) {
        CUSTOM.add(recipe);
        return CUSTOM.size() - 1;
    }

    private static void addShapedSpec(IRecipe source, ItemStack output, Object[] params, boolean live) {
        List<String> pattern = new ArrayList<>();
        Map<Character, Object> key = new LinkedHashMap<>();
        int i = 0;
        if (params.length > 0 && params[0] instanceof String[] rows) {
            pattern.addAll(List.of(rows));
            i = 1;
        } else {
            while (i < params.length && params[i] instanceof String row) {
                pattern.add(row);
                i++;
            }
        }
        for (; i + 1 < params.length; i += 2) key.put((Character) params[i], params[i + 1]);
        if (output != null && !pattern.isEmpty()) RECIPES.add(new Shaped(owner(), source, output.copy(), pattern, key, live ? addCustom(source) : -1));
    }

    /** The ore recipe behind a listed recipe object (itself, or what a recipe viewer's wrapper holds), else the object. */
    private static Object oreRecipe(Object source) {
        if (source instanceof IRecipe r && !(r instanceof ShapedOreRecipe) && r.getClass().getName().contains(".nei.") && wrapped(r) instanceof ShapedOreRecipe inner) return inner;
        return source;
    }

    /** The spec with what a mod wrote into the recipe's {@code getInput()} since it was made; matching code reads the same array. */
    private static Shaped asWritten(Shaped s) {
        if (!(oreRecipe(s.source) instanceof ShapedOreRecipe r)) return s;
        Object[] input = r.mcc$writtenInput();
        if (input == null) return s;
        int width = r.mcc$width();
        List<String> pattern = new ArrayList<>();
        Map<Character, Object> key = new LinkedHashMap<>();
        for (int y = 0; y < r.mcc$height(); y++) {
            StringBuilder row = new StringBuilder();
            for (int x = 0; x < width; x++) {
                Object in = input[y * width + x];
                char symbol = in == null ? ' ' : (char) ('A' + x + y * width);
                if (in != null) key.put(symbol, in);
                row.append(symbol);
            }
            pattern.add(row.toString());
        }
        return new Shaped(s.owner, s.source, s.output, pattern, key, s.live);
    }

    private static Shapeless asWritten(Shapeless s) {
        if (!(s.source instanceof ShapelessOreRecipe r)) return s;
        List<Object> input = r.mcc$writtenInput();
        return input == null ? s : new Shapeless(s.owner, s.source, s.output, input);
    }

    /** What a change of {@code recipe}'s ingredients changes: ore recipes hand their input to mods. */
    private static int inputHash(Object recipe) {
        Object ore = oreRecipe(recipe);
        if (ore instanceof ShapedOreRecipe s) return s.mcc$inputHash();
        return ore instanceof ShapelessOreRecipe s ? s.mcc$inputHash() : 0;
    }

    // ------------------------------------------------------------------ data pack generation

    /** Writes recipe JSON (and the item tags they and the ore dictionary need) into {@code out}. */
    public static synchronized void generate(Map<String, Supplier<byte[]>> out) {
        TAG_NAMES.clear();
        generatedState = state();
        Set<Object> crafting = liveCrafting();
        Map<?, ?> smelting = FurnaceRecipes.smelting().getSmeltingList();
        Set<SmeltingContent.Entry> smelts = SmeltingContent.set(smeltingEntries(smelting));
        Map<Object, ResourceLocation> ids = new IdentityHashMap<>();
        Map<ResourceLocation, byte[]> jsons = new java.util.HashMap<>();
        Map<ResourceLocation, Spec> specs = new java.util.HashMap<>();
        var used = new org.kylebeep.legacyconnector.core.pack.UniqueNames();
        int removed = 0;
        var cooking = org.kylebeep.legacyconnector.compat.backport.BackportCooking.open(); // null without a back-port mod's smoker and blast furnace
        for (Spec spec : RECIPES) {
            try {
                Object source = source(spec);
                if (spec instanceof Smelting s ? !smelting.containsKey(source) && !smelts.contains(entry(s.input, s.output)) : !crafting.contains(source)) {
                    removed++;
                    continue;
                }
                JsonObject json = switch (spec) {
                    case Shaped s -> shaped(asWritten(s));
                    case Shapeless s -> shapeless(asWritten(s));
                    case Smelting s -> smelting(s);
                    case Custom c -> custom(c);
                };
                if (json == null && spec instanceof Shaped s && s.live >= 0) {
                    // a live legacy recipe whose grid cannot be shown still crafts as an opaque legacy recipe
                    json = custom(new Custom(s.owner, s.source, s.live));
                }
                if (json == null) {
                    dropRecorded(spec, "an ingredient cannot be expressed (missing item or empty ore name)" + culprit(spec));
                    continue;
                }
                String ns = switch (spec) {
                    case Shaped s -> s.owner;
                    case Shapeless s -> s.owner;
                    case Smelting s -> s.owner;
                    case Custom c -> c.owner;
                };
                String path = uniquePath(ns, spec, used);
                byte[] bytes = GSON.toJson(json).getBytes(StandardCharsets.UTF_8);
                out.put("data/" + ns + "/recipe/" + path + ".json", () -> bytes);
                if (spec instanceof Smelting) keepModernSmelt(out, json);
                if (cooking != null && spec instanceof Smelting s) cooking.furnace(out, ns, path, s.input, s.output, s.xp, json, RecipeBridge::cooked);
                ResourceLocation id = ResourceLocation.fromNamespaceAndPath(ns, path);
                ids.put(source, id);
                specs.put(id, spec);
                jsons.put(id, bytes);
            } catch (RuntimeException e) {
                org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("1.7.10 recipe conversion", null, e);
                LOG.warn("Could not translate legacy recipe {}: {}", spec, e.toString());
                dropRecorded(spec, e.toString());
            }
        }
        if (cooking != null) cooking.listed(out, RecipeBridge::cooked);
        idOf = ids;
        specOf = specs;
        bridgedIds = Set.copyOf(ids.values());
        jsonOf = jsons;
        if (removed > 0) LOG.info("Left out {} legacy recipe(s) removed from the legacy registries (scripts or mods)", removed);
        generateTags(out);
    }

    /** {@code <kind>/<output item path>} (the output's namespace too when it is another mod's item), unique within {@code ns}. */
    private static String uniquePath(String ns, Spec spec, org.kylebeep.legacyconnector.core.pack.UniqueNames used) {
        String kind = switch (spec) {
            case Shaped s -> "shaped";
            case Shapeless s -> "shapeless";
            case Smelting s -> "smelting";
            case Custom c -> "custom";
        };
        String item = "recipe";
        try {
            ItemStack output = switch (spec) {
                case Shaped s -> s.output;
                case Shapeless s -> s.output;
                case Smelting s -> s.output;
                case Custom c -> CUSTOM.get(c.index).getRecipeOutput();
            };
            if (output != null && output.getItem() != null) {
                ResourceLocation id = BuiltInRegistries.ITEM.getKey(output.mcc$modern().getItem());
                item = id.getNamespace().equals(ns) ? id.getPath() : id.getNamespace() + "/" + id.getPath();
            }
        } catch (RuntimeException | LinkageError ignored) {
            // a custom recipe whose output needs a crafting grid
        }
        return used.of(ns, kind + "/" + item);
    }

    private static Set<Object> liveCrafting() {
        Set<Object> live = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        live.addAll(CraftingManager.getInstance().mcc$snapshot());
        return live;
    }

    /** The furnace list by content (see {@link SmeltingContent}: a mod's list may hand out copies). */
    static List<SmeltingContent.Entry> smeltingEntries(Map<?, ?> list) {
        List<SmeltingContent.Entry> out = new ArrayList<>();
        for (Object o : new ArrayList<>(list.entrySet())) {
            Map.Entry<?, ?> e = (Map.Entry<?, ?>) o;
            if (e.getKey() instanceof ItemStack in && e.getValue() instanceof ItemStack result) out.add(entry(in, result));
        }
        return out;
    }

    static SmeltingContent.Entry entry(ItemStack in, ItemStack result) {
        return new SmeltingContent.Entry(new SmeltingContent.Side(in.getItem(), in.getItemDamage(), 1, in.getTagCompound()),
                new SmeltingContent.Side(result.getItem(), result.getItemDamage(), result.mcc$count(), result.getTagCompound()));
    }

    /**
     * A digest of the legacy crafting list (which recipe objects it holds) and the smelting list (what its entries are). It differs from the one the last
     * generation saw when recipes were added or removed since, e.g. by MineTweaker scripts that run when the server starts.
     */
    private static synchronized long state() {
        try {
            long h = RECIPES.size();
            for (Object o : CraftingManager.getInstance().mcc$snapshot()) h = (h * 31 + System.identityHashCode(o)) * 31 + inputHash(o);
            h = h * 31 + SmeltingContent.digest(smeltingEntries(FurnaceRecipes.smelting().getSmeltingList()));
            return h * 31 + org.kylebeep.legacyconnector.compat.backport.BackportCooking.digest() + org.kylebeep.legacyconnector.compat.backport.BackportLists.digest();
        } catch (java.util.ConcurrentModificationException e) {
            return generatedState; // being edited: looked at again on the next check
        }
    }

    public static boolean changedSinceGenerate() {
        return !RECIPES.isEmpty() && state() != generatedState;
    }

    /** What now stands for a legacy recipe a data pack or KubeJS changed: {@code recipe} is null when it was removed. */
    public record Replacement(net.minecraft.world.item.crafting.Recipe<?> recipe) {}

    private static final Replacement UNCHANGED = new Replacement(null);
    private static volatile Object replacementsOwner;
    private static final Map<ResourceLocation, Replacement> REPLACEMENTS = new java.util.concurrent.ConcurrentHashMap<>();
    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(() -> {
            REPLACEMENTS.clear();
            replacementsOwner = null;
        });
    }

    /**
     * The modern recipe that replaced this legacy recipe (or smelting input key), or null while the translation is what the
     * recipe manager holds. The legacy crafting and smelting lookups that mod crafting tables, autocrafters and machines use
     * follow it, so what a data pack or KubeJS did to a legacy recipe (remove, replace an input, change the result) applies
     * there too. Compared once per recipe and data pack reload.
     */
    public static Replacement replacementOf(Object source) {
        ResourceLocation id = idOf.get(source);
        if (id == null) return null;
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return null;
        var manager = server.getRecipeManager();
        // the table, not the manager: recipes no client can be sent are taken out of the same manager
        if (replacementsOwner != manager.byName) {
            REPLACEMENTS.clear();
            replacementsOwner = manager.byName;
        }
        Replacement r = REPLACEMENTS.computeIfAbsent(id, k -> compare(server, k));
        return r == UNCHANGED ? null : r;
    }

    private static Replacement compare(net.minecraft.server.MinecraftServer server, ResourceLocation id) {
        var holder = server.getRecipeManager().byKey(id);
        if (holder.isEmpty()) return new Replacement(null);
        byte[] generated = jsonOf.get(id);
        if (generated == null) return UNCHANGED;
        try {
            var ops = server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
            var codec = net.minecraft.world.item.crafting.Recipe.CODEC;
            JsonElement now = codec.encodeStart(ops, holder.get().value()).getOrThrow();
            JsonElement translated = codec.encodeStart(ops, codec.parse(ops, com.google.gson.JsonParser.parseString(new String(generated, StandardCharsets.UTF_8))).getOrThrow()).getOrThrow();
            return now.equals(translated) ? UNCHANGED : new Replacement(holder.get().value());
        } catch (RuntimeException e) {
            return UNCHANGED; // cannot tell: the legacy object keeps working as registered
        }
    }


    public static synchronized IRecipe custom(int index) {
        return index >= 0 && index < CUSTOM.size() ? CUSTOM.get(index) : null;
    }

    private static JsonObject custom(Custom c) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "legacyconnector:legacy_recipe");
        o.addProperty("index", c.index);
        return o;
    }

    /**
     * Shaped crafting JSON ({@code minecraft:crafting_shaped}) for a legacy pattern (rows, then symbol/ingredient pairs), for bridges whose
     * machine recipes embed a crafting grid (Forestry's carpenter); null when an ingredient cannot be expressed.
     */
    public static synchronized JsonObject shapedJson(ItemStack output, Object[] params) {
        List<String> pattern = new ArrayList<>();
        Map<Character, Object> key = new LinkedHashMap<>();
        int i = 0;
        if (params.length > 0 && params[0] instanceof String[] rows) {
            pattern.addAll(List.of(rows));
            i = 1;
        } else {
            while (i < params.length && params[i] instanceof String row) {
                pattern.add(row);
                i++;
            }
        }
        for (; i + 1 < params.length; i += 2) if (params[i] instanceof Character c) key.put(c, params[i + 1]);
        if (output == null || pattern.isEmpty()) return null;
        try {
            return shaped(new Shaped("", null, output.copy(), pattern, key, -1));
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Ingredient JSON for a legacy ingredient (stack, item, block, ore name or list), or null; for other bridges' generated recipes. */
    public static synchronized JsonElement ingredientJson(Object o) {
        return ingredient(o);
    }

    /** Item stack JSON (id, count, components) for a legacy stack; throws for an empty or untranslated stack. */
    public static JsonElement resultJson(ItemStack output) {
        return result(output);
    }

    private static JsonObject shaped(Shaped s) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:crafting_shaped");
        o.addProperty("category", "misc");
        JsonArray pattern = new JsonArray();
        int width = s.pattern.stream().mapToInt(String::length).max().orElse(0);
        // 1.7.10's CraftingManager read a symbol with no key as an empty slot (AgriCraft's clipper recipe relies on it).
        for (String row : s.pattern) {
            StringBuilder padded = new StringBuilder(String.format("%-" + width + "s", row));
            for (int i = 0; i < padded.length(); i++) {
                if (padded.charAt(i) != ' ' && !s.key.containsKey(padded.charAt(i))) padded.setCharAt(i, ' ');
            }
            pattern.add(padded.toString());
        }
        o.add("pattern", pattern);
        // Legacy Forge ignored keys the pattern never uses (mods often pass one shared key list to every recipe);
        // 1.21 rejects the whole recipe, and an untranslatable unused ingredient must not sink it either.
        String used = String.join("", s.pattern);
        JsonObject key = new JsonObject();
        for (var e : s.key.entrySet()) {
            if (e.getKey() == ' ' || used.indexOf(e.getKey()) < 0) continue;
            JsonElement ing = ingredient(e.getValue());
            if (ing == null) return null;
            // the legacy object decides what a live recipe takes, so its ingredient can show the NBT the mod listed (a machine upgrade's input tier)
            if (s.live >= 0 && e.getValue() instanceof ItemStack stack) ing = withData(ing, stack);
            key.add(String.valueOf(e.getKey()), ing);
        }
        o.add("key", key);
        o.add("result", result(s.output));
        if (s.live >= 0) {
            o.addProperty("type", "legacyconnector:legacy_shaped_recipe");
            o.addProperty("index", s.live);
        } else if (s.source instanceof ShapedOreRecipe ore && !ore.mcc$mirrored()) {
            o.addProperty("type", org.kylebeep.legacyconnector.core.recipe.StrictShapedRecipe.TYPE);
        }
        return o;
    }

    /** A one-item ingredient that also names the stack's NBT, for recipe viewers; other ingredient forms stay as they are. */
    private static JsonElement withData(JsonElement ingredient, ItemStack stack) {
        if (!(ingredient instanceof JsonObject one) || stack.getItem() == null) return ingredient;
        var data = stack.mcc$modern().get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        if (data == null || data.isEmpty() || !one.has("item") && !one.has("components")) return ingredient;
        JsonObject o = one.deepCopy();
        if (one.has("item")) {
            o = new JsonObject();
            o.addProperty("type", "neoforge:components");
            o.addProperty("items", one.get("item").getAsString());
            o.add("components", new JsonObject());
        }
        o.getAsJsonObject("components").addProperty("minecraft:custom_data", data.copyTag().toString());
        return o;
    }

    /** Names the first ingredient of a dropped recipe that has no JSON form, for the report. */
    private static String culprit(Spec spec) {
        try {
            java.util.Collection<?> ins = spec instanceof Shapeless s ? s.inputs : spec instanceof Shaped s ? s.key.values() : List.of();
            for (Object in : ins) {
                if (ingredient(in) != null) continue;
                if (in instanceof ItemStack st) return ": " + st.getItem() + "@" + st.getItemDamage() + " (" + (st.getItem() == null ? "no item" : st.getItem().getClass().getName()) + ")";
                return ": " + in;
            }
        } catch (RuntimeException ignored) {
        }
        return "";
    }

    private static JsonObject shapeless(Shapeless s) {
        if (s.inputs.isEmpty()) return null; // made of nothing: it never matched
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:crafting_shapeless");
        o.addProperty("category", "misc");
        JsonArray ings = new JsonArray();
        for (Object in : s.inputs) {
            JsonElement ing = ingredient(in);
            if (ing == null) return null;
            ings.add(ing);
        }
        o.add("ingredients", ings);
        o.add("result", result(s.output));
        return o;
    }

    /** Blocks the modern game smelts from a block the legacy game never smelted, and what it gets. */
    private static final Map<String, String> MODERN_ONLY_SMELTS = Map.of("minecraft:stone", "minecraft:smooth_stone", "minecraft:sandstone",
            "minecraft:smooth_sandstone", "minecraft:red_sandstone", "minecraft:smooth_red_sandstone", "minecraft:quartz_block",
            "minecraft:smooth_quartz", "minecraft:stone_bricks", "minecraft:cracked_stone_bricks", "minecraft:nether_bricks",
            "minecraft:cracked_nether_bricks");

    /**
     * A mod that gave a block its own smelting result takes the furnace for that block; where the modern game smelts it into another block (stone
     * into smooth stone, which RedPower turns into stone wafers, and smooth stone slabs are made of smooth stone) that block is cut on the
     * stonecutter instead, which no legacy mod knows.
     */
    private static void keepModernSmelt(Map<String, Supplier<byte[]>> out, JsonObject legacy) {
        JsonElement in = legacy.get("ingredient");
        if (in == null || !in.isJsonObject() || !in.getAsJsonObject().has("item")) return;
        String input = in.getAsJsonObject().get("item").getAsString();
        String modern = MODERN_ONLY_SMELTS.get(input);
        if (modern == null || String.valueOf(legacy.get("result")).contains("\"" + modern + "\"")) return;
        JsonObject cut = new JsonObject();
        cut.addProperty("type", "minecraft:stonecutting");
        cut.add("ingredient", in.deepCopy());
        JsonObject result = new JsonObject();
        result.addProperty("id", modern);
        result.addProperty("count", 1);
        cut.add("result", result);
        byte[] bytes = GSON.toJson(cut).getBytes(StandardCharsets.UTF_8);
        out.put("data/legacyconnector/recipe/stonecutting/" + modern.substring(modern.indexOf(':') + 1) + "_for_taken_smelt.json", () -> bytes);
    }

    private static JsonObject cooked(ItemStack input, ItemStack output, float xp) {
        return smelting(new Smelting("", input, input, output, xp));
    }

    private static JsonObject smelting(Smelting s) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:smelting");
        o.addProperty("category", "misc");
        JsonElement ing = ingredient(s.input);
        if (ing == null) return null;
        o.add("ingredient", ing);
        o.add("result", result(s.output));
        o.addProperty("experience", legacyconnector.v1_7_10.net.minecraft.item.crafting.FurnaceRecipes.mcc$experience(s.output, s.xp));
        o.addProperty("cookingtime", 200);
        return o;
    }

    /** Ingredient JSON, or null if it cannot be expressed (recipe is then skipped with a warning). */
    static JsonElement ingredient(Object o) {
        if (o instanceof String ore) {
            TAG_NAMES.add(ore);
            JsonObject j = new JsonObject();
            j.addProperty("tag", OreDictBridge.tagFor(ore).toString());
            return j;
        }
        if (o instanceof Item item) return ingredient(new ItemStack(item, 1, OreDictionary.WILDCARD_VALUE));
        if (o instanceof Block block) return ingredient(new ItemStack(block, 1, OreDictionary.WILDCARD_VALUE));
        if (o instanceof List<?> list) {
            // an ore list taken while vanilla tags were not bound yet (a mod's init) is empty: its name resolves now
            String oreName = list.isEmpty() ? OreDictionary.oreNameOf(list) : null;
            if (oreName != null) return ingredient(oreName);
            List<JsonElement> alternatives = new ArrayList<>();
            for (Object e : list) alternatives.add(ingredient(e));
            return org.kylebeep.legacyconnector.core.recipe.IngredientAlternatives.of(alternatives);
        }
        if (o instanceof ItemStack stack) {
            Set<String> ids = new LinkedHashSet<>();
            int meta = stack.getItemDamage();
            Item item = stack.getItem();
            if (item == null) return null;
            // the size of an ingredient never counted, and mods wrote 0 ("new ItemStack(Item.dyePowder, 0, 0)"): a modern stack of 0 is air
            if (stack.mcc$count() <= 0) stack = new ItemStack(item, 1, meta);
            if (meta == OreDictionary.WILDCARD_VALUE) {
                for (int m : metasOf(item)) ids.add(itemId(new ItemStack(item, 1, m).mcc$modern()));
            } else {
                net.minecraft.world.item.ItemStack modern = stack.mcc$modern();
                Integer extra = modern.get(CompatComponents.legacyMeta());
                if (extra != null) {
                    // An item that did not translate is air: clients refuse recipes with empty stacks (disconnect).
                    if (itemId(modern).equals("minecraft:air")) return null;
                    JsonObject j = new JsonObject();
                    j.addProperty("type", "neoforge:components");
                    j.addProperty("items", itemId(modern));
                    JsonObject comps = new JsonObject();
                    comps.addProperty("legacyconnector:legacy_meta", extra);
                    j.add("components", comps);
                    return j;
                }
                ids.add(itemId(modern));
            }
            ids.remove("minecraft:air");
            org.kylebeep.legacyconnector.v1_6_4.bridge.VanillaReplacements.widen(ids);
            // a mod ore's deepslate variant is that ore: recipes take it
            for (String id : new ArrayList<>(ids)) {
                var ore = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
                var twin = TwinOreItems1710.twinItem(ore);
                if (twin == null) twin = org.kylebeep.legacyconnector.core.flatten.VanillaFlattening.deepslateOreItem(ore);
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
        return null;
    }

    private static List<Integer> metasOf(Item item) {
        if (!item.mcc$variants.isEmpty()) {
            List<Integer> metas = new ArrayList<>(item.mcc$vanilla != null ? ItemBridge.vanillaKinds(item) : List.of()); // the game's own kinds and the mod's
            metas.addAll(item.mcc$variants.keySet());
            return metas;
        }
        if (!item.getHasSubtypes()) return List.of(0);
        List<Integer> all = new ArrayList<>();
        for (int m = 0; m < 16; m++) all.add(m);
        return all;
    }

    private static String itemId(net.minecraft.world.item.ItemStack s) {
        if (s.isEmpty() || s.is(Items.BARRIER)) return "minecraft:air";
        return BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
    }

    private static JsonElement result(ItemStack output) {
        net.minecraft.world.item.ItemStack modern = output.mcc$modern().copy();
        if (modern.isEmpty()) throw new IllegalArgumentException("empty result");
        modern = org.kylebeep.legacyconnector.v1_6_4.bridge.VanillaReplacements.result(modern);
        modern = org.kylebeep.legacyconnector.compat.backport.BackportBoxes.result(modern);
        // 1.7.10 allowed a recipe to make several of an item that does not stack; the modern recipe loader rejects the whole recipe then.
        if (modern.getCount() > modern.getMaxStackSize()) modern.setCount(modern.getMaxStackSize());
        return org.kylebeep.legacyconnector.core.pack.RecipeStacks.encode(modern);
    }

    /** One item tag per ore dictionary name used by legacy registrations or recipes. */
    private static void generateTags(Map<String, Supplier<byte[]>> out) {
        Map<String, Set<String>> tags = new LinkedHashMap<>();
        for (var e : OreDictionary.mcc$registrations().entrySet()) {
            Set<String> ids = tags.computeIfAbsent(e.getKey(), k -> new LinkedHashSet<>());
            for (ItemStack s : e.getValue()) {
                // a tag holds items, not metadata: a kind without an item of its own would put the first kind's in (iron nuggets in every metal's tag, #721)
                if (ItemBridge.missingSubtype(s.getItem(), s.getItemDamage())) continue;
                JsonElement ing = ingredient(s);
                collectIds(ing, ids);
            }
        }
        for (String name : TAG_NAMES) tags.computeIfAbsent(name, k -> new LinkedHashSet<>());
        Set<String> wood = BlockTagMirror.woodBlocks();
        if (!wood.isEmpty()) tags.computeIfAbsent("logWood", k -> new LinkedHashSet<>()).addAll(BlockTagMirror.itemsOf(wood));
        // leaves and saplings that no mod put in the ore dictionary: the items say what their blocks are (RedPower's rubber tree)
        Set<String> leaves = BlockTagMirror.itemsOf(BlockTagMirror.leafBlocks());
        if (!leaves.isEmpty()) tags.computeIfAbsent("treeLeaves", k -> new LinkedHashSet<>()).addAll(leaves);
        Set<String> saplings = saplingItems();
        if (!saplings.isEmpty()) tags.computeIfAbsent("treeSapling", k -> new LinkedHashSet<>()).addAll(saplings);
        CommonTags items = new CommonTags();
        CommonTags blockTags = new CommonTags();
        Set<String> oreItems = new LinkedHashSet<>();
        Map<String, Set<String>> oreNamesOf = new LinkedHashMap<>();
        for (var e : tags.entrySet()) {
            var tag = OreDictBridge.tagFor(e.getKey());
            boolean ore = tag.toString().equals("c:ores") || tag.toString().startsWith("c:ores/");
            // a deepslate ore item is in the tags of its ore
            if (ore) {
                for (String id : List.copyOf(e.getValue())) {
                    var key = ResourceLocation.tryParse(id);
                    var twin = key == null ? null : TwinOreItems1710.twinItem(BuiltInRegistries.ITEM.get(key));
                    if (twin != null) e.getValue().add(BuiltInRegistries.ITEM.getKey(twin).toString());
                }
            }
            items.add(tag.toString(), e.getValue());
            addFoodKind(items, e.getKey(), e.getValue());
            if (ore) {
                oreItems.addAll(e.getValue());
                for (String id : e.getValue()) oreNamesOf.computeIfAbsent(id, k -> new LinkedHashSet<>()).add(e.getKey());
            }
            if (BlockTagMirror.mirrored(tag)) {
                Set<String> blocks = BlockTagMirror.blocksOf(e.getValue());
                if (tag.toString().equals("minecraft:logs")) blocks.addAll(wood);
                if (!blocks.isEmpty()) blockTags.add(tag.toString(), blocks);
            }
        }
        oreGroundTags(items, blockTags, oreItems, oreNamesOf);
        items.tags().forEach((tag, ids) -> putTag(out, "item", ResourceLocation.parse(tag), ids));
        blockTags.tags().forEach((tag, ids) -> putTag(out, "block", ResourceLocation.parse(tag), ids));
    }

    /**
     * The food kind of a food ore dictionary name ({@code listAllfruit}: {@code c:foods/fruit}), in addition to the private tag the recipes
     * keep using (a recipe asking for any fruit of the legacy list must not start to accept vanilla's golden apple). Vanilla's own items stay
     * as NeoForge classifies them.
     */
    public static void addFoodKind(CommonTags items, String oreName, Set<String> ids) {
        if (!org.kylebeep.legacyconnector.core.LegacyConfig.commonTags()) return;
        String food = org.kylebeep.legacyconnector.core.tags.CommonTagRules.foodTagFor(oreName);
        if (food == null) return;
        Set<String> mods = new LinkedHashSet<>();
        for (String id : ids) if (!id.startsWith("minecraft:")) mods.add(id);
        items.add(food, mods);
        items.add("c:foods", mods);
    }

    /**
     * {@code c:ores} for blocks that hold several ores in one (Forestry's apatite, copper and tin are one block, so no single ore tag takes
     * it), and the ground of the ores that have a deepslate form: those are stone ores, their twins deepslate ores. Each subtype is a block
     * of its own ({@link BlockFlattening1710}), so every one is asked.
     */
    private static void oreGroundTags(CommonTags items, CommonTags blockTags, Set<String> oreItems, Map<String, Set<String>> oreNamesOf) {
        // ores their mod never named in the ore dictionary: a deepslate item is only made for ores, so they are ores all the same (no metal is known)
        Set<String> unnamed = new LinkedHashSet<>();
        for (var t : TwinOreItems1710.all()) {
            String base = BuiltInRegistries.ITEM.getKey(t.base()).toString();
            if (oreItems.contains(base)) continue;
            unnamed.add(base);
            unnamed.add(BuiltInRegistries.ITEM.getKey(t.item()).toString());
        }
        items.add("c:ores", unnamed);
        oreItems.addAll(unnamed);
        blockTags.add("c:ores", BlockTagMirror.blocksOf(oreItems));
        Set<String> stone = new LinkedHashSet<>();
        Set<String> deepslate = new LinkedHashSet<>();
        for (var t : TwinOreItems1710.all()) {
            String base = BuiltInRegistries.ITEM.getKey(t.base()).toString();
            if (!oreItems.contains(base)) continue;
            stone.add(base);
            deepslate.add(BuiltInRegistries.ITEM.getKey(t.item()).toString());
        }
        // ores that sit in softer ground (Railcraft's saltpeter in sand): the ground the ore dictionary names and the item's own name tell, as for 1.12
        Map<String, Set<String>> soft = new LinkedHashMap<>();
        for (String id : oreItems) {
            if (stone.contains(id) || deepslate.contains(id)) continue;
            var key = ResourceLocation.tryParse(id);
            if (key == null || key.getNamespace().equals("minecraft")) continue;
            List<String> texts = new ArrayList<>(oreNamesOf.getOrDefault(id, Set.of()));
            texts.add(key.getPath());
            String ground = org.kylebeep.legacyconnector.v1_12_2.bridge.OreHost.of(texts, null);
            if (ground != null && !ground.isEmpty()) soft.computeIfAbsent(ground, k -> new LinkedHashSet<>()).add(id);
        }
        soft.forEach((ground, ids) -> {
            items.add("c:ores_in_ground/" + ground, ids);
            blockTags.add("c:ores_in_ground/" + ground, BlockTagMirror.blocksOf(ids));
        });
        items.add("c:ores_in_ground/stone", stone);
        items.add("c:ores_in_ground/deepslate", deepslate);
        blockTags.add("c:ores_in_ground/stone", BlockTagMirror.blocksOf(stone));
        blockTags.add("c:ores_in_ground/deepslate", BlockTagMirror.blocksOf(deepslate));
    }

    /**
     * The mods' sapling items: every subtype of a {@code BlockSapling}, and subtypes of other plant blocks that are named saplings (1.4.7 mods
     * keep a sapling and a flower in one plant block, told apart by the item's name only).
     */
    private static Set<String> saplingItems() {
        Set<String> out = new LinkedHashSet<>();
        for (var block : BlockBridge.modBlocks()) {
            if (!(block instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockBush)) continue;
            try {
                Item item = Item.getItemFromBlock(block);
                if (item == null) continue;
                boolean all = block instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockSapling;
                for (int meta : metasOf(item)) {
                    ItemStack stack = new ItemStack(item, 1, meta);
                    if (!all) {
                        String name;
                        try {
                            name = item.getUnlocalizedName(stack);
                        } catch (RuntimeException e) {
                            continue; // a name table that does not have this metadata
                        }
                        if (name == null || !name.toLowerCase(java.util.Locale.ROOT).contains("sapling")) continue;
                    }
                    collectIds(ingredient(stack), out);
                }
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("No sapling tag for {}", block, e);
            }
        }
        out.removeIf(id -> id.startsWith("minecraft:"));
        return out;
    }

    private static void putTag(Map<String, Supplier<byte[]>> out, String kind, ResourceLocation tag, Set<String> ids) {
        org.kylebeep.legacyconnector.core.tags.TagFiles.add(out, kind, tag.toString(), ids);
    }

    private static void collectIds(JsonElement ing, Set<String> into) {
        collectAll(ing, into);
        into.remove("minecraft:air"); // a tag containing air is an empty stack on the client
    }

    private static void collectAll(JsonElement ing, Set<String> into) {
        if (ing == null) return;
        if (ing.isJsonArray()) for (JsonElement e : ing.getAsJsonArray()) collectAll(e, into);
        else if (ing.isJsonObject() && ing.getAsJsonObject().has("children")) collectAll(ing.getAsJsonObject().get("children"), into);
        else if (ing.isJsonObject() && ing.getAsJsonObject().has("item")) into.add(ing.getAsJsonObject().get("item").getAsString());
        else if (ing.isJsonObject() && ing.getAsJsonObject().has("items")) into.add(ing.getAsJsonObject().get("items").getAsString());
    }

    public static synchronized int count() {
        return RECIPES.size();
    }
}
