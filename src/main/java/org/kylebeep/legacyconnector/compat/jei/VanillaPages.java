package org.kylebeep.legacyconnector.compat.jei;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredients;
import legacyconnector.v1_12_2.mezz.jei.api.ingredients.VanillaTypes;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.wrapper.IShapedCraftingRecipeWrapper;
import legacyconnector.v1_12_2.mezz.jei.plugins.jei.info.IngredientInfoRecipe;
import legacyconnector.v1_12_2.mezz.jei.plugins.jei.info.IngredientInfoRecipeCategory;
import legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.anvil.AnvilRecipeCategory;
import legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.brewing.BrewingRecipeCategory;
import legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.brewing.BrewingRecipeWrapper;
import legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.crafting.CraftingRecipeCategory;
import legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.crafting.ShapelessRecipeWrapper;
import legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.furnace.FuelRecipe;
import legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.furnace.FurnaceFuelCategory;
import legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.furnace.FurnaceSmeltingCategory;
import legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.furnace.SmeltingRecipe;
import legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment;
import legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentHelper;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.init.PotionTypes;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.FurnaceRecipes;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.Ingredient;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapedRecipes;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapelessRecipes;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionType;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionUtils;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityFurnace;
import legacyconnector.v1_12_2.net.minecraftforge.common.brewing.AbstractBrewingRecipe;
import legacyconnector.v1_12_2.net.minecraftforge.common.brewing.BrewingRecipeRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.common.brewing.IBrewingRecipe;
import legacyconnector.v1_12_2.net.minecraftforge.common.brewing.VanillaBrewingRecipe;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.OreIngredient;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Host.Helpers;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Host.Page;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Host.Parts;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Host.Recipe;
import org.kylebeep.legacyconnector.core.ReloadRecipes;
import org.kylebeep.legacyconnector.v1_12_2.bridge.GameRecipe1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.RecipeViews1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;

/**
 * JEI 4's own categories (crafting, fuel, smelting, brewing, anvil, information) for 1.12.2 plugins that ask its recipe registry for them. The player
 * sees the viewer's own pages of these recipes; here are the same recipes as the wrappers JEI 4 had. A category is made when a plugin first asks for
 * it, and its recipes when a plugin first asks for those: a pack whose mods never do pays nothing.
 */
public final class VanillaPages {
    /** In JEI 4's order: mods' categories come between the last two. */
    static final List<String> BEFORE_MODS = List.of(VanillaRecipeCategoryUid.CRAFTING, VanillaRecipeCategoryUid.FUEL, VanillaRecipeCategoryUid.SMELTING,
            VanillaRecipeCategoryUid.BREWING, VanillaRecipeCategoryUid.ANVIL);
    static final Set<String> ALL = Set.of(VanillaRecipeCategoryUid.CRAFTING, VanillaRecipeCategoryUid.FUEL, VanillaRecipeCategoryUid.SMELTING,
            VanillaRecipeCategoryUid.BREWING, VanillaRecipeCategoryUid.ANVIL, VanillaRecipeCategoryUid.INFORMATION);

    private final Jei1122Host host;
    private final Map<String, Own> made = new ConcurrentHashMap<>();
    /** What the plugins registered for these categories, by identity. */
    private volatile Set<Object> registered;

    VanillaPages(Jei1122Host host) {
        this.host = host;
    }

    void clear() {
        made.clear();
        registered = null;
    }

    private static final class Own {
        final Page page;
        volatile boolean loaded;
        /** Added while the game runs, before the recipes were made. */
        final List<IRecipeWrapper> late = new ArrayList<>();

        Own(Page page) {
            this.page = page;
        }
    }

    private Own own(String uid) {
        Own own = made.get(uid);
        if (own != null || !ALL.contains(uid)) return own;
        try {
            var page = host.page(category(uid), uid.substring(0, uid.indexOf('.')), uid.substring(uid.indexOf('.') + 1), uid);
            made.putIfAbsent(uid, new Own(page));
        } catch (RuntimeException | LinkageError e) {
            if (Jei1122Host.FAILED.add(VanillaPages.class)) Jei1122Host.LOG.warn("JEI 4's category {} could not be made for 1.12.2 plugins", uid, e);
        }
        return made.get(uid);
    }

    /** The category of the uid, without its recipes; null for another uid. */
    public Page page(String uid) {
        Own own = own(uid);
        return own == null ? null : own.page;
    }

    /** The category with its recipes. */
    Page loaded(String uid) {
        Own own = own(uid);
        if (own == null) return null;
        if (!own.loaded) load(uid, own);
        return own.page;
    }

    boolean isLoaded(String uid) {
        Own own = made.get(uid);
        return own != null && own.loaded;
    }

    private void load(String uid, Own own) {
        synchronized (own) {
            if (own.loaded) return;
            List<IRecipeWrapper> all = new ArrayList<>();
            try {
                recipes(uid, all);
            } catch (RuntimeException | LinkageError e) {
                Jei1122Host.LOG.warn("The recipes of {} could not all be made for 1.12.2 plugins", uid, e);
            }
            for (Object o : host.recipesOf(uid)) if (o instanceof IRecipeWrapper w) all.add(w);
            all.addAll(own.late);
            own.late.clear();
            for (var w : all) own.page.recipes.add(new Recipe(w, own.page));
            own.loaded = true;
        }
    }

    /** One more recipe while the game runs. */
    void add(String uid, IRecipeWrapper wrapper) {
        Own own = own(uid);
        if (own == null) return;
        synchronized (own) {
            if (own.loaded) own.page.add(new Recipe(wrapper, own.page));
            else own.late.add(wrapper);
        }
    }

    /** Whether a plugin registered the recipe for one of these categories, so the viewer has a page made of it. */
    public boolean isRegistered(Object recipe) {
        var known = registered;
        if (known == null) {
            known = Collections.newSetFromMap(new IdentityHashMap<>());
            for (String uid : ALL) known.addAll(host.recipesOf(uid));
            registered = known;
        }
        return known.contains(recipe);
    }

    /** The machines JEI 4 showed for the category. */
    static List<Object> machines(String uid) {
        return switch (uid) {
            case VanillaRecipeCategoryUid.CRAFTING -> List.of(new ItemStack(Blocks.CRAFTING_TABLE));
            case VanillaRecipeCategoryUid.SMELTING, VanillaRecipeCategoryUid.FUEL -> List.of(new ItemStack(Blocks.FURNACE));
            case VanillaRecipeCategoryUid.BREWING -> List.of(new ItemStack(Items.BREWING_STAND));
            case VanillaRecipeCategoryUid.ANVIL -> List.of(new ItemStack(Blocks.ANVIL));
            default -> List.of();
        };
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static IRecipeCategory<IRecipeWrapper> category(String uid) {
        var gui = Helpers.INSTANCE;
        return (IRecipeCategory) switch (uid) {
            case VanillaRecipeCategoryUid.CRAFTING -> new CraftingRecipeCategory(gui);
            case VanillaRecipeCategoryUid.FUEL -> new FurnaceFuelCategory(gui);
            case VanillaRecipeCategoryUid.SMELTING -> new FurnaceSmeltingCategory(gui);
            case VanillaRecipeCategoryUid.BREWING -> new BrewingRecipeCategory(gui);
            case VanillaRecipeCategoryUid.ANVIL -> new AnvilRecipeCategory(gui);
            default -> new IngredientInfoRecipeCategory(gui);
        };
    }

    private void recipes(String uid, List<IRecipeWrapper> out) {
        switch (uid) {
            case VanillaRecipeCategoryUid.CRAFTING -> crafting(out);
            case VanillaRecipeCategoryUid.FUEL -> fuels(out);
            case VanillaRecipeCategoryUid.SMELTING -> smelting(out);
            case VanillaRecipeCategoryUid.BREWING -> out.addAll(brewing());
            case VanillaRecipeCategoryUid.ANVIL -> anvil(out);
            default -> information(out);
        }
    }

    private static RecipeManager manager() {
        var manager = ReloadRecipes.manager();
        if (manager != null) return manager;
        var game = net.minecraft.client.Minecraft.getInstance();
        return game == null || game.level == null ? null : game.level.getRecipeManager();
    }

    // ------------------------------------------------------------------ crafting

    private void crafting(List<IRecipeWrapper> out) {
        for (IRecipe recipe : RecipeViews1122.crafting(manager())) {
            try {
                IRecipeWrapper wrapper = null;
                if (recipe instanceof GameRecipe1122 view) {
                    if (fits(view)) host.registry.keep(VanillaRecipeCategoryUid.CRAFTING, view, wrapper = ofGame(view));
                } else if (!(recipe instanceof ShapedRecipes || recipe instanceof ShapelessRecipes) || fits(recipe)) {
                    wrapper = host.registry.wrapper(recipe, VanillaRecipeCategoryUid.CRAFTING); // another class needs the handler of its mod
                }
                if (wrapper != null) out.add(wrapper);
            } catch (RuntimeException | LinkageError e) {
                Jei1122Host.LOG.debug("The crafting recipe {} is not shown to 1.12.2 plugins: {}", recipe.getRegistryName(), e.toString());
            }
        }
        for (PotionType type : PotionType.REGISTRY) out.add(new TippedArrows(type));
    }

    /** JEI 4's check: a result, one to nine inputs, and none that lists nothing where it should. */
    private static boolean fits(IRecipe recipe) {
        ItemStack result = recipe.getRecipeOutput();
        if (result == null || result.isEmpty()) return false;
        List<Ingredient> inputs = recipe.getIngredients();
        if (inputs == null || inputs.isEmpty() || inputs.size() > 9) return false;
        var helper = legacyconnector.v1_12_2.mezz.jei.Internal.getStackHelper();
        for (Ingredient i : inputs) if ((i instanceof OreIngredient || i != null && !i.isSimple()) && helper.getMatchingStacks(i).isEmpty()) return false;
        return true;
    }

    private static IRecipeWrapper ofGame(GameRecipe1122 recipe) {
        return recipe.mcc$holder().value() instanceof net.minecraft.world.item.crafting.ShapedRecipe shaped ? new GameShaped(recipe, shaped.getWidth(), shaped.getHeight())
                : new ShapelessRecipeWrapper(Helpers.INSTANCE, (IRecipe) recipe);
    }

    private static final class GameShaped extends ShapelessRecipeWrapper implements IShapedCraftingRecipeWrapper {
        private final int width, height;

        GameShaped(IRecipe recipe, int width, int height) {
            super(Helpers.INSTANCE, recipe);
            this.width = width;
            this.height = height;
        }

        @Override
        public int getWidth() {
            return width;
        }

        @Override
        public int getHeight() {
            return height;
        }
    }

    /** Eight arrows around a lingering potion. */
    private static final class TippedArrows implements IShapedCraftingRecipeWrapper {
        private final List<ItemStack> inputs;
        private final ItemStack output;

        TippedArrows(PotionType type) {
            ItemStack arrow = new ItemStack(Items.ARROW);
            ItemStack[] grid = new ItemStack[9];
            Arrays.fill(grid, arrow);
            grid[4] = PotionUtils.addPotionToItemStack(new ItemStack(Items.LINGERING_POTION), type);
            this.inputs = List.of(grid);
            this.output = PotionUtils.addPotionToItemStack(new ItemStack(Items.TIPPED_ARROW, 8), type);
        }

        @Override
        public void getIngredients(IIngredients ingredients) {
            ingredients.setInputs(VanillaTypes.ITEM, inputs);
            ingredients.setOutput(VanillaTypes.ITEM, output);
        }

        @Override
        public int getWidth() {
            return 3;
        }

        @Override
        public int getHeight() {
            return 3;
        }
    }

    // ------------------------------------------------------------------ furnace

    private static void smelting(List<IRecipeWrapper> out) {
        var helper = legacyconnector.v1_12_2.mezz.jei.Internal.getStackHelper();
        Set<String> known = new HashSet<>();
        Map<ItemStack, ItemStack> list = FurnaceRecipes.instance().getSmeltingList();
        List<Map.Entry<ItemStack, ItemStack>> entries;
        synchronized (list) {
            entries = List.copyOf(list.entrySet());
        }
        for (var e : entries) {
            ItemStack input = e.getKey(), output = e.getValue();
            if (input == null || output == null || input.isEmpty() || output.isEmpty()) continue;
            List<ItemStack> inputs = helper.getSubtypes(input);
            if (inputs.isEmpty()) inputs = List.of(input);
            for (ItemStack s : inputs) known.add(helper.getUniqueIdentifierForStack(s));
            out.add(new SmeltingRecipe(inputs, output));
        }
        // 1.12.2's list does not have what only the running game smelts
        var manager = manager();
        if (manager == null) return;
        var registries = ReloadRecipes.registries();
        for (var holder : manager.getAllRecipesFor(RecipeType.SMELTING)) {
            ItemStack output = Stacks1122.fromModern(holder.value().getResultItem(registries != null ? registries : net.minecraft.core.RegistryAccess.EMPTY));
            if (output.isEmpty()) continue;
            List<ItemStack> inputs = new ArrayList<>();
            for (var ingredient : holder.value().getIngredients()) {
                for (var modern : ingredient.getItems()) {
                    ItemStack s = Stacks1122.fromModern(modern);
                    if (!s.isEmpty() && !known.contains(helper.getUniqueIdentifierForStack(s))) inputs.add(s);
                }
            }
            if (!inputs.isEmpty()) out.add(new SmeltingRecipe(inputs, output));
        }
    }

    private static void fuels(List<IRecipeWrapper> out) {
        var gui = Helpers.INSTANCE;
        var helper = legacyconnector.v1_12_2.mezz.jei.Internal.getStackHelper();
        Map<Integer, Boolean> oreShown = new HashMap<>();
        for (ItemStack fuel : Helpers.INGREDIENTS.getFuels()) {
            int time = TileEntityFurnace.getItemBurnTime(fuel);
            if (time <= 0) continue;
            List<ItemStack> alike = new ArrayList<>();
            for (ItemStack s : helper.getSubtypes(fuel)) if (TileEntityFurnace.getItemBurnTime(s) == time) alike.add(s);
            if (alike.isEmpty()) alike.add(fuel);
            boolean inOre = false;
            if (alike.size() == 1) {
                // an ore whose stacks all burn equally long is one recipe
                for (int id : OreDictionary.getOreIDs(fuel)) {
                    Boolean shown = oreShown.get(id);
                    if (shown == null) {
                        List<ItemStack> ores = helper.getAllSubtypes(OreDictionary.getOres(OreDictionary.getOreName(id)));
                        shown = ores.size() > 1 && ores.stream().allMatch(s -> TileEntityFurnace.getItemBurnTime(s) == time);
                        oreShown.put(id, shown);
                        if (shown) out.add(new FuelRecipe(gui, ores, time));
                    }
                    inOre |= shown;
                }
            }
            if (!inOre) out.add(new FuelRecipe(gui, alike, time));
        }
    }

    // ------------------------------------------------------------------ brewing

    private static List<BrewingRecipeWrapper> brewing() {
        Set<BrewingRecipeWrapper> found = new LinkedHashSet<>(), disabled = new HashSet<>();
        ItemStack water = PotionUtils.addPotionToItemStack(new ItemStack(Items.POTIONITEM), PotionTypes.WATER);
        List<IBrewingRecipe> registered = BrewingRecipeRegistry.getRecipes();
        for (var r : registered) {
            if (!(r instanceof VanillaBrewingRecipe vanilla)) continue;
            List<ItemStack> ingredients = Helpers.INGREDIENTS.getPotionIngredients();
            // each potion is brewed on with every ingredient until nothing new comes of it
            for (List<ItemStack> potions = List.of(water); !potions.isEmpty();) potions = brew(potions, ingredients, vanilla, found, disabled);
            break;
        }
        ItemStack plain = new ItemStack(Items.POTIONITEM);
        for (var r : registered) {
            if (!(r instanceof AbstractBrewingRecipe<?> own)) continue;
            List<ItemStack> ingredients = legacyconnector.v1_12_2.mezz.jei.Internal.getStackHelper().toItemStackList(own.getIngredient());
            if (ingredients.isEmpty() || own.getInput().isEmpty() || own.getOutput().isEmpty()) continue;
            found.add(new BrewingRecipeWrapper(ingredients, ItemStack.areItemStacksEqual(own.getInput(), plain) ? water : own.getInput(), own.getOutput()));
        }
        Map<BrewingRecipeWrapper, Integer> steps = new IdentityHashMap<>();
        for (var w : found) steps.put(w, w.getBrewingSteps());
        List<BrewingRecipeWrapper> out = new ArrayList<>(found);
        out.sort(Comparator.comparingInt(steps::get));
        return out;
    }

    private static List<ItemStack> brew(List<ItemStack> potions, List<ItemStack> ingredients, VanillaBrewingRecipe vanilla, Set<BrewingRecipeWrapper> found,
            Set<BrewingRecipeWrapper> disabled) {
        List<ItemStack> next = new ArrayList<>();
        for (ItemStack potion : potions) {
            var type = PotionUtils.getPotionFromItem(potion);
            for (ItemStack ingredient : ingredients) {
                ItemStack result = vanilla.getOutput(potion.copy(), ingredient);
                if (result.isEmpty()) continue;
                if (potion.getItem() == result.getItem()) {
                    var made = PotionUtils.getPotionFromItem(result);
                    if (made == PotionTypes.WATER || java.util.Objects.equals(type.getRegistryName(), made.getRegistryName())) continue;
                }
                var wrapper = new BrewingRecipeWrapper(List.of(ingredient), potion.copy(), result);
                if (found.contains(wrapper) || disabled.contains(wrapper)) continue;
                (BrewingRecipeRegistry.hasOutput(potion, ingredient) ? found : disabled).add(wrapper);
                next.add(result);
            }
        }
        return next;
    }

    // ------------------------------------------------------------------ anvil

    private static void anvil(List<IRecipeWrapper> out) {
        repair(out, new ItemStack(Blocks.PLANKS, 1, OreDictionary.WILDCARD_VALUE), Items.WOODEN_SWORD, Items.WOODEN_PICKAXE, Items.WOODEN_AXE, Items.WOODEN_SHOVEL, Items.WOODEN_HOE, Items.SHIELD);
        repair(out, new ItemStack(Blocks.COBBLESTONE), Items.STONE_SWORD, Items.STONE_PICKAXE, Items.STONE_AXE, Items.STONE_SHOVEL, Items.STONE_HOE);
        repair(out, new ItemStack(Items.LEATHER), Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS, Items.ELYTRA);
        repair(out, new ItemStack(Items.IRON_INGOT), Items.IRON_SWORD, Items.IRON_PICKAXE, Items.IRON_AXE, Items.IRON_SHOVEL, Items.IRON_HOE, Items.IRON_HELMET,
                Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS, Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS);
        repair(out, new ItemStack(Items.GOLD_INGOT), Items.GOLDEN_SWORD, Items.GOLDEN_PICKAXE, Items.GOLDEN_AXE, Items.GOLDEN_SHOVEL, Items.GOLDEN_HOE, Items.GOLDEN_HELMET,
                Items.GOLDEN_CHESTPLATE, Items.GOLDEN_LEGGINGS, Items.GOLDEN_BOOTS);
        repair(out, new ItemStack(Items.DIAMOND), Items.DIAMOND_SWORD, Items.DIAMOND_PICKAXE, Items.DIAMOND_AXE, Items.DIAMOND_SHOVEL, Items.DIAMOND_HOE, Items.DIAMOND_HELMET,
                Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS);
        for (ItemStack stack : Helpers.INGREDIENTS.getAllIngredients(VanillaTypes.ITEM)) {
            try {
                if (stack.isItemEnchantable()) books(out, stack, Enchantment.REGISTRY);
            } catch (RuntimeException | LinkageError e) {
                Jei1122Host.LOG.debug("The books for {} are not shown to 1.12.2 plugins: {}", stack, e.toString());
            }
        }
    }

    /** One that fails leaves out its own books only. */
    static void books(List<IRecipeWrapper> out, ItemStack stack, Iterable<Enchantment> enchantments) {
        for (Enchantment enchantment : enchantments) {
            try {
                if (enchantment.canApply(stack)) books(out, stack, enchantment);
            } catch (RuntimeException | LinkageError e) {
                Jei1122Host.LOG.debug("The books of {} for {} are not shown to 1.12.2 plugins: {}", enchantment.getRegistryName(), stack, e.toString());
            }
        }
    }

    private static void repair(List<IRecipeWrapper> out, ItemStack material, Item... items) {
        for (Item item : items) {
            ItemStack broken = damaged(item, 4), worn = damaged(item, 3), better = damaged(item, 2);
            out.add(VanillaRecipes.FACTORY.createAnvilRecipe(broken, List.of(material), List.of(worn)));
            out.add(VanillaRecipes.FACTORY.createAnvilRecipe(worn, List.of(worn), List.of(better)));
        }
    }

    private static ItemStack damaged(Item item, int quarters) {
        ItemStack stack = new ItemStack(item);
        stack.setItemDamage(stack.getMaxDamage() * quarters / 4);
        return stack;
    }

    private static void books(List<IRecipeWrapper> out, ItemStack stack, Enchantment enchantment) {
        List<ItemStack> books = new ArrayList<>(), results = new ArrayList<>();
        for (int level = 1; level <= enchantment.getMaxLevel(); level++) {
            var one = Map.of(enchantment, level);
            ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
            EnchantmentHelper.setEnchantments(one, book);
            if (!stack.getItem().isBookEnchantable(stack, book)) continue;
            ItemStack result = stack.copy();
            EnchantmentHelper.setEnchantments(one, result);
            books.add(book);
            results.add(result);
        }
        if (!books.isEmpty()) out.add(VanillaRecipes.FACTORY.createAnvilRecipe(stack, books, results));
    }

    // ------------------------------------------------------------------ information

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void information(List<IRecipeWrapper> out) {
        for (var info : host.info()) {
            if (info.ingredients().isEmpty() || info.keys() == null) continue;
            try {
                var type = (legacyconnector.v1_12_2.mezz.jei.api.recipe.IIngredientType) Helpers.INGREDIENTS.getIngredientType(info.ingredients().get(0));
                out.addAll(IngredientInfoRecipe.create(Helpers.INSTANCE, (List) info.ingredients(), type, info.keys()));
            } catch (RuntimeException | LinkageError e) {
                Jei1122Host.LOG.debug("The information about {} is not shown to 1.12.2 plugins: {}", info.ingredients(), e.toString());
            }
        }
    }

    // ------------------------------------------------------------------ the viewer's own recipe behind a wrapper

    /** What tells the viewer's own recipe a wrapper of these categories stands for: its ids where they are known, else what it takes and makes. */
    public record Twin(String uid, Set<net.minecraft.resources.ResourceLocation> ids, Parts parts) {
        /** Whether it is the recipe with that id, those slots and those results (both without empty ones). */
        public boolean is(net.minecraft.resources.ResourceLocation id, List<List<Object>> in, List<List<Object>> made) {
            if (!ids.isEmpty()) return id != null && ids.contains(id);
            if (parts.in().isEmpty() && parts.made().isEmpty()) return false;
            // the pages of a fuel or a text make nothing in some viewers
            boolean results = !VanillaRecipeCategoryUid.FUEL.equals(uid) && !VanillaRecipeCategoryUid.INFORMATION.equals(uid);
            if (results && (parts.made().isEmpty() || !meets(parts.made().get(0), made))) return false;
            for (var slot : parts.in()) if (results && !meets(slot, in)) return false;
            for (var slot : in) if (results ? !meets(slot, parts.in()) : !slot.stream().allMatch(o -> meets(List.of(o), parts.in()))) return false;
            return !in.isEmpty();
        }

        private static boolean meets(List<Object> slot, List<List<Object>> others) {
            for (var other : others) for (Object a : slot) for (Object b : other) if (same(a, b)) return true;
            return false;
        }

        private static boolean same(Object a, Object b) {
            if (a instanceof net.minecraft.world.item.ItemStack x && b instanceof net.minecraft.world.item.ItemStack y) return net.minecraft.world.item.ItemStack.isSameItemSameComponents(x, y);
            if (a instanceof net.neoforged.neoforge.fluids.FluidStack x && b instanceof net.neoforged.neoforge.fluids.FluidStack y) {
                return net.neoforged.neoforge.fluids.FluidStack.isSameFluidSameComponents(x, y);
            }
            return a.equals(b);
        }
    }

    /**
     * A recipe of the viewer's own as JEI 4's, to be laid out for a plugin's transfer handler; null when it cannot be one. The slots are the
     * viewer's stacks, those of the crafting grid with the empty ones.
     */
    public Recipe recipeOf(String uid, List<? extends List<?>> in, List<? extends List<?>> made) {
        Page page = page(uid);
        if (page == null || in.isEmpty()) return null;
        List<List<ItemStack>> inputs = legacy(in), outputs = legacy(made);
        List<ItemStack> first = inputs.get(0), second = inputs.size() > 1 ? inputs.get(1) : List.of(), result = outputs.isEmpty() ? List.of() : outputs.get(0);
        IRecipeWrapper wrapper = null;
        switch (uid) {
            case VanillaRecipeCategoryUid.CRAFTING -> wrapper = inputs.size() == 9 ? new Grid(inputs, result) : new Loose(inputs, result);
            case VanillaRecipeCategoryUid.SMELTING -> {
                if (!first.isEmpty() && !result.isEmpty()) wrapper = new SmeltingRecipe(first, result.get(0));
            }
            case VanillaRecipeCategoryUid.FUEL -> {
                int time = first.isEmpty() ? 0 : TileEntityFurnace.getItemBurnTime(first.get(0));
                if (time > 0) wrapper = new FuelRecipe(Helpers.INSTANCE, first, time);
            }
            case VanillaRecipeCategoryUid.BREWING -> {
                if (!first.isEmpty() && !second.isEmpty() && !result.isEmpty()) wrapper = new BrewingRecipeWrapper(second, first.get(0), result.get(0));
            }
            case VanillaRecipeCategoryUid.ANVIL -> {
                if (!first.isEmpty() && !second.isEmpty() && !result.isEmpty()) wrapper = new legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.anvil.AnvilRecipeWrapper(first, second, result);
            }
            default -> { }
        }
        return wrapper == null ? null : new Recipe(wrapper, page);
    }

    private static List<List<ItemStack>> legacy(List<? extends List<?>> slots) {
        List<List<ItemStack>> out = new ArrayList<>();
        for (var slot : slots) {
            List<ItemStack> stacks = new ArrayList<>();
            for (Object o : slot) {
                ItemStack s = o instanceof net.minecraft.world.item.ItemStack modern && !modern.isEmpty() ? Stacks1122.fromModern(modern) : ItemStack.EMPTY;
                if (!s.isEmpty()) stacks.add(s);
            }
            out.add(stacks);
        }
        return out;
    }

    /** A crafting recipe by its slots. */
    private static class Loose implements legacyconnector.v1_12_2.mezz.jei.api.recipe.wrapper.ICraftingRecipeWrapper {
        private final List<List<ItemStack>> inputs;
        private final List<ItemStack> output;

        Loose(List<List<ItemStack>> inputs, List<ItemStack> output) {
            this.inputs = inputs;
            this.output = output;
        }

        @Override
        public void getIngredients(IIngredients ingredients) {
            ingredients.setInputLists(VanillaTypes.ITEM, inputs);
            ingredients.setOutputLists(VanillaTypes.ITEM, List.of(output));
        }
    }

    private static final class Grid extends Loose implements IShapedCraftingRecipeWrapper {
        Grid(List<List<ItemStack>> inputs, List<ItemStack> output) {
            super(inputs, output);
        }

        @Override
        public int getWidth() {
            return 3;
        }

        @Override
        public int getHeight() {
            return 3;
        }
    }

    Twin twin(String uid, IRecipeWrapper wrapper) {
        return new Twin(uid, host.registry.recipeOf.get(wrapper) instanceof IRecipe recipe ? RecipeViews1122.idsOf(recipe) : Set.of(), Jei1122Host.partsOf(new Recipe(wrapper, page(uid))));
    }

    /** The stacks that are something, slot by slot. */
    public static List<List<Object>> slots(Collection<? extends Collection<?>> slots) {
        List<List<Object>> out = new ArrayList<>();
        for (var slot : slots) {
            List<Object> stacks = new ArrayList<>();
            for (Object o : slot) if (o != null && !(o instanceof net.minecraft.world.item.ItemStack s && s.isEmpty())) stacks.add(o);
            if (!stacks.isEmpty()) out.add(stacks);
        }
        return out;
    }
}
