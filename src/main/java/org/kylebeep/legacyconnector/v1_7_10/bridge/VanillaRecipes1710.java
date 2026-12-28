package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.resources.Identifier;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.IRecipe;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.ShapedRecipes;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.ShapelessRecipes;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.ShapedOreRecipe;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.ShapelessOreRecipe;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 1.7.10's {@code CraftingManager.getRecipeList()} held the vanilla recipes; here they live in the modern recipe manager. Mods that read the list to
 * derive something from it (an EMC value for every item that can be crafted, an aspect for every recipe result, a recipe viewer's pages) saw only
 * the recipes legacy mods registered, so the items that stem from vanilla crafting got nothing. Once a server runs, the vanilla crafting recipes
 * are offered as the legacy recipe objects Forge's list held ({@code ShapedRecipes}, {@code ShapelessRecipes}, and the ore-dictionary kinds
 * for an ingredient that accepts several items, as a tag does). The views are read-only data: they are never registered (the game already has the
 * recipes) and never matched. Minecraft's own recipes keep 1.7.10's shape: its vanilla recipes held stacks only, never ore lists, and mods relied on
 * it (Thermal Expansion 2.4's sawmill casts the first input of every ore recipe to a stack), so a tag cell of a vanilla recipe is one stack: the
 * item with any metadata when every item of the tag is one legacy item, else the tag's first item (the recipe's input field shows it, while its
 * {@code matches} still accepts every item of the tag, so a derived recipe finds the planks for a stripped log or a wood block too).
 *
 * <p>A view a mod removes from the list takes its recipe out of the game, as removing it from 1.7.10's list did: the generated pack overrides
 * the recipe's file with one whose NeoForge condition never holds, so the recipe manager skips it ({@link #generateRemovals}).
 */
public final class VanillaRecipes1710 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Recipes");
    private static volatile Object cachedFor;
    private static volatile List<IRecipe> cached = List.of();

    /** The recipe id of each view, so a removal names the recipe it takes out. */
    private static final Map<Object, Identifier> IDS = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());
    /** Recipes a mod removed from the list; the generated pack disables them. */
    private static final Set<Identifier> REMOVED = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static volatile int generatedRemovals = -1;

    private VanillaRecipes1710() {}

    /**
     * A mod removed this view from {@code CraftingManager.getRecipeList()}: its recipe leaves the game when the data packs next load (at server
     * start, or by the reload {@link #changedSinceGenerate} asks for). Returns the recipe's id, or null for an object that is no view.
     */
    public static Identifier remove(Object view) {
        Identifier id = IDS.get(view);
        if (id != null && REMOVED.add(id)) LOG.info("A legacy mod removed the crafting recipe {} from the recipe list: it is taken out of the game", id);
        return id;
    }

    /** Whether a recipe was removed since the pack was last generated. */
    public static boolean changedSinceGenerate() {
        return generatedRemovals >= 0 && REMOVED.size() != generatedRemovals;
    }

    /** Recipes mods removed so far. */
    public static Set<Identifier> removed() {
        return Set.copyOf(REMOVED);
    }

    /** The override of every removed recipe: a file whose only content is a condition that never holds, so the recipe manager skips it. */
    public static void generateRemovals(Map<String, Supplier<byte[]>> out) {
        Set<Identifier> ids = removed();
        generatedRemovals = ids.size();
        byte[] bytes = DISABLED.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        for (Identifier id : ids) out.put("data/" + id.getNamespace() + "/recipe/" + id.getPath() + ".json", () -> bytes);
        if (!ids.isEmpty()) LOG.info("Took {} crafting recipe(s) legacy mods removed out of the game", ids.size());
    }

    /** The body of a disabled recipe. */
    public static final String DISABLED = "{\"neoforge:conditions\":[{\"type\":\"neoforge:false\"}]}";

    /**
     * The game's crafting recipes as legacy recipe objects (empty until a server's recipe manager holds them): vanilla's and those of modern
     * mods and data packs, so a legacy mod deriving values from the list (EMC, aspects, element values, recipe pages) covers their items too.
     */
    public static List<IRecipe> views() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return fromPack();
        var manager = server.getRecipeManager();
        Object key = manager;
        if (cachedFor == key) return cached;
        synchronized (VanillaRecipes1710.class) {
            if (cachedFor == key) return cached;
            List<IRecipe> out = new ArrayList<>();
            int failed = 0;
            for (RecipeHolder<CraftingRecipe> holder : manager.getAllRecipesFor(RecipeType.CRAFTING)) {
                // every crafting recipe the game has (vanilla, modern mods, data packs, mods of other legacy versions), except the ones legacy
                // mods registered here: those are in the list already, as the mods' own objects
                if (RecipeBridge.isBridged(holder.id()) || holder.value().getClass().getName().startsWith("org.kylebeep.legacyconnector.")) continue;
                try {
                    IRecipe view = view(holder.value(), server.registryAccess(), "minecraft".equals(holder.id().getNamespace()));
                    if (view != null) {
                        out.add(view);
                        IDS.put(view, holder.id());
                    }
                } catch (RuntimeException | LinkageError e) {
                    failed++;
                }
            }
            cached = List.copyOf(out);
            cachedFor = key;
            LOG.info("Offering {} vanilla and modern crafting recipes to legacy mods through CraftingManager.getRecipeList() ({} not convertible)", out.size(), failed);
            return cached;
        }
    }

    private static IRecipe view(CraftingRecipe recipe, net.minecraft.core.HolderLookup.Provider access, boolean vanilla) {
        net.minecraft.world.item.ItemStack result = recipe.getResultItem(access);
        if (result == null || result.isEmpty()) return null;
        ItemStack output = ItemStack.mcc$wrap(result.copy());
        if (output == null) return null;
        if (recipe instanceof ShapedRecipe shaped) {
            int w = shaped.getWidth();
            int h = shaped.getHeight();
            Object[] cells = new Object[w * h];
            for (int i = 0; i < cells.length; i++) cells[i] = cell(shaped.getIngredients().get(i), vanilla);
            return shaped(w, h, cells, output);
        }
        if (recipe instanceof ShapelessRecipe shapeless) {
            List<Object> cells = new ArrayList<>();
            for (Ingredient ing : shapeless.getIngredients()) {
                Object cell = cell(ing, vanilla);
                if (cell != null) cells.add(cell);
            }
            return shapeless(cells, output);
        }
        return null;
    }

    private static IRecipe shaped(int w, int h, Object[] cells, ItemStack output) {
        boolean simple = true;
        boolean alternatives = false;
        for (Object c : cells) {
            if (c instanceof List) simple = false;
            if (c instanceof Alternatives) alternatives = true;
        }
        if (simple) {
            ItemStack[] items = new ItemStack[cells.length];
            List<ItemStack>[] accepted = alternatives ? newAccepted(cells.length) : null;
            for (int i = 0; i < items.length; i++) {
                if (cells[i] instanceof Alternatives a) {
                    items[i] = a.shown();
                    accepted[i] = a.all();
                } else {
                    items[i] = (ItemStack) cells[i];
                }
            }
            return alternatives ? new ShapedWithAlternatives(w, h, items, accepted, output) : new ShapedRecipes(w, h, items, output);
        }
        for (int i = 0; i < cells.length; i++) if (cells[i] instanceof Alternatives alt) cells[i] = alt.shown();
        List<Object> args = new ArrayList<>();
        for (int y = 0; y < h; y++) {
            StringBuilder row = new StringBuilder();
            for (int x = 0; x < w; x++) row.append(cells[y * w + x] == null ? ' ' : (char) ('a' + y * w + x));
            args.add(row.toString());
        }
        for (int i = 0; i < cells.length; i++) {
            if (cells[i] == null) continue;
            args.add((char) ('a' + i));
            args.add(cells[i]);
        }
        return new ShapedOreRecipe(output, args.toArray());
    }

    private static IRecipe shapeless(List<Object> cells, ItemStack output) {
        boolean simple = true;
        boolean alternatives = false;
        for (Object c : cells) {
            if (c instanceof List) simple = false;
            if (c instanceof Alternatives) alternatives = true;
        }
        if (simple) {
            List<ItemStack> items = new ArrayList<>();
            List<List<ItemStack>> accepted = new ArrayList<>();
            for (Object c : cells) {
                if (c instanceof Alternatives a) {
                    items.add(a.shown());
                    accepted.add(a.all());
                } else {
                    items.add((ItemStack) c);
                    accepted.add(null);
                }
            }
            return alternatives ? new ShapelessWithAlternatives(output, items, accepted) : new ShapelessRecipes(output, items);
        }
        cells.replaceAll(c -> c instanceof Alternatives alt ? alt.shown() : c);
                return new ShapelessOreRecipe(output, cells.toArray());
    }

    private static volatile List<IRecipe> fromPack;

    /**
     * The vanilla pack's recipes while no server runs (mods load, a menu screen): 1.7.10's list held them from the start, and a mod derives
     * from them in its load phases (Thermal Expansion's sawmill and its log to planks recipes). Once a server runs, its recipe manager answers.
     */
    private static List<IRecipe> fromPack() {
        List<IRecipe> local = fromPack;
        if (local != null) return local;
        synchronized (VanillaRecipes1710.class) {
            if (fromPack != null) return fromPack;
            List<IRecipe> out = new ArrayList<>();
            int failed = 0;
            for (var recipe : org.kylebeep.legacyconnector.core.ModernCrafting.recipes()) {
                try {
                    ItemStack output = ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(recipe.result(), recipe.count()));
                    if (output == null) continue;
                    List<Object> cells = new ArrayList<>();
                    for (List<net.minecraft.world.item.Item> options : recipe.cells()) cells.add(cell(options));
                    IRecipe view;
                    if (recipe.shaped()) {
                        view = shaped(recipe.width(), recipe.height(), cells.toArray(), output);
                    } else {
                        cells.removeIf(java.util.Objects::isNull);
                        view = shapeless(cells, output);
                    }
                    if (view != null) {
                        out.add(view);
                        IDS.put(view, recipe.id());
                    }
                } catch (RuntimeException | LinkageError e) {
                    failed++;
                }
            }
            fromPack = List.copyOf(out);
            LOG.info("Offering {} vanilla crafting recipes read from the game's data pack to legacy mods while no world is loaded ({} not convertible)", out.size(), failed);
            return fromPack;
        }
    }

    private static Object cell(List<net.minecraft.world.item.Item> options) {
        List<ItemStack> stacks = new ArrayList<>();
        for (net.minecraft.world.item.Item item : options) {
            ItemStack one = ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(item));
            if (one != null) stacks.add(one);
        }
        return oneStack(stacks);
    }

    /**
     * A cell of one of Minecraft's own recipes as 1.7.10 held it: one stack. Several items that are one legacy item (planks, wool) are that item with any
     * metadata ({@code OreDictionary.WILDCARD_VALUE}); different items are the first one for a mod that reads the recipe's inputs, but the recipe still
     * accepts all of them ({@link Alternatives}: a lookup with a stripped log or a wood block, which only the tag lists, finds the planks recipe).
     */
    private static Object oneStack(List<ItemStack> stacks) {
        if (stacks.isEmpty()) return null;
        ItemStack first = stacks.get(0);
        if (stacks.size() == 1) return first;
        for (ItemStack s : stacks) if (s.getItem() != first.getItem()) return new Alternatives(first, List.copyOf(stacks));
        ItemStack any = first.copy();
        any.setItemDamage(legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.WILDCARD_VALUE);
        return any;
    }

    /** An ingredient as Forge's recipes held it: one stack, or the list of stacks it accepts; null for an empty cell. */
    private static Object cell(Ingredient ingredient, boolean vanilla) {
        if (ingredient == null || ingredient.isEmpty()) return null;
        net.minecraft.world.item.ItemStack[] options = ingredient.getItems();
        if (options.length == 0) return null;
        List<ItemStack> stacks = new ArrayList<>();
        java.util.Set<Object> seen = new java.util.HashSet<>();
        for (net.minecraft.world.item.ItemStack option : options) {
            if (option.isEmpty() || !seen.add(option.getItem())) continue;
            ItemStack one = ItemStack.mcc$wrap(option.copyWithCount(1));
            if (one != null) stacks.add(one);
        }
        if (stacks.isEmpty()) return null;
        if (vanilla) return oneStack(stacks);
        return stacks.size() == 1 ? stacks.get(0) : stacks;
    }

    /** A cell of a vanilla recipe that accepts several different items: the first one is what the recipe's input fields show. */
    record Alternatives(ItemStack shown, List<ItemStack> all) {}

    @SuppressWarnings("unchecked")
    private static List<ItemStack>[] newAccepted(int n) {
        return (List<ItemStack>[]) new List[n];
    }

    private static boolean accepts(ItemStack shown, List<ItemStack> all, ItemStack actual) {
        if (all == null) {
            return shown.getItem() == actual.getItem()
                    && (shown.getItemDamage() == legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.WILDCARD_VALUE
                            || shown.getItemDamage() == actual.getItemDamage());
        }
        for (ItemStack e : all) if (accepts(e, null, actual)) return true;
        return false;
    }

    /** Vanilla shaped recipe whose cells list the items of a tag. */
    private static final class ShapedWithAlternatives extends ShapedRecipes {
        private final List<ItemStack>[] accepted;

        ShapedWithAlternatives(int w, int h, ItemStack[] items, List<ItemStack>[] accepted, ItemStack output) {
            super(w, h, items, output);
            this.accepted = accepted;
        }

        @Override
        public boolean matches(legacyconnector.v1_7_10.net.minecraft.inventory.InventoryCrafting inv, legacyconnector.v1_7_10.net.minecraft.world.World world) {
            for (int dx = 0; dx <= 3 - recipeWidth; dx++) {
                for (int dy = 0; dy <= 3 - recipeHeight; dy++) {
                    if (check(inv, dx, dy, true) || check(inv, dx, dy, false)) return true;
                }
            }
            return false;
        }

        private boolean check(legacyconnector.v1_7_10.net.minecraft.inventory.InventoryCrafting inv, int dx, int dy, boolean mirror) {
            for (int x = 0; x < 3; x++) {
                for (int y = 0; y < 3; y++) {
                    int rx = x - dx;
                    int ry = y - dy;
                    ItemStack expected = null;
                    List<ItemStack> all = null;
                    if (rx >= 0 && ry >= 0 && rx < recipeWidth && ry < recipeHeight) {
                        int i = mirror ? recipeWidth - rx - 1 + ry * recipeWidth : rx + ry * recipeWidth;
                        expected = recipeItems[i];
                        all = accepted[i];
                    }
                    ItemStack actual = inv.getStackInRowAndColumn(x, y);
                    if (expected == null && actual == null) continue;
                    if (expected == null || actual == null || !accepts(expected, all, actual)) return false;
                }
            }
            return true;
        }
    }

    /** Vanilla shapeless recipe whose entries list the items of a tag. */
    private static final class ShapelessWithAlternatives extends ShapelessRecipes {
        private final List<List<ItemStack>> accepted;

        ShapelessWithAlternatives(ItemStack output, List<ItemStack> items, List<List<ItemStack>> accepted) {
            super(output, items);
            this.accepted = accepted;
        }

        @Override
        public boolean matches(legacyconnector.v1_7_10.net.minecraft.inventory.InventoryCrafting inv, legacyconnector.v1_7_10.net.minecraft.world.World world) {
            List<Integer> remaining = new ArrayList<>();
            for (int i = 0; i < accepted.size(); i++) remaining.add(i);
            for (int slot = 0; slot < inv.getSizeInventory(); slot++) {
                ItemStack actual = inv.getStackInSlot(slot);
                if (actual == null) continue;
                Integer hit = null;
                for (Integer i : remaining) {
                    if (accepts((ItemStack) recipeItems.get(i), accepted.get(i), actual)) {
                        hit = i;
                        break;
                    }
                }
                if (hit == null) return false;
                remaining.remove(hit);
            }
            return remaining.isEmpty();
        }
    }
}
