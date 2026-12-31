package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.Ingredient;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.RecipeBookCloning;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.RecipeFireworks;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.RecipeRepairItem;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.RecipeTippedArrow;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.RecipesArmorDyes;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.RecipesBanners;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.RecipesMapCloning;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.RecipesMapExtending;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapedRecipes;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapelessRecipes;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.ShieldRecipes;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.ShulkerBoxRecipes;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.OreIngredient;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.kylebeep.legacyconnector.core.ModernCrafting;
import org.kylebeep.legacyconnector.core.ReloadRecipes;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaRecipes1710;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The game's own crafting recipes in 1.12.2's recipe registry. They were registered before any mod's ({@code CraftingManager.init}), and mods look at them,
 * remove some, or register their own under the same name: a mod whose planks count as wood keeps the game's stick recipe from taking them this way. The
 * entries are real shaped and shapeless recipes with 1.12's names, items and ore ingredients, read from the game's data pack. What a mod removed or
 * replaced is removed or replaced in the game's recipes too ({@link #generate}).
 */
public final class GameRecipes1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Recipes");

    /**
     * The game's recipe behind an entry; {@code recipe} is null for a special one, which may be several now (fireworks) or none (banner patterns are the
     * loom's).
     */
    private record Game(List<net.minecraft.resources.ResourceLocation> ids, ModernCrafting.Recipe recipe) {}

    private static final Map<IRecipe, Game> GAME = Collections.synchronizedMap(new IdentityHashMap<>());
    /** By registry name, in 1.12's order. */
    private static volatile Map<ResourceLocation, IRecipe> byName = Map.of();

    private static final Map<String, Supplier<IRecipe>> SPECIAL = Map.of(
            "armordye", RecipesArmorDyes::new, "mapcloning", RecipesMapCloning::new, "repairitem", RecipeRepairItem::new, "tippedarrow", RecipeTippedArrow::new,
            "bannerduplicate", RecipesBanners.RecipeDuplicatePattern::new, "shielddecoration", ShieldRecipes.Decoration::new);
    private static final Map<String, Supplier<IRecipe>> MORE_SPECIAL = Map.of(
            "bookcloning", RecipeBookCloning::new, "mapextending", RecipesMapExtending::new, "fireworks", RecipeFireworks::new,
            "banneraddpattern", RecipesBanners.RecipeAddPattern::new, "shulkerboxcoloring", ShulkerBoxRecipes.ShulkerBoxColoring::new);

    private GameRecipes1122() {}

    /** Puts the game's recipes into the registry (on its first read or registration under one of their names). */
    static void fill(Registries1122.Reg<IRecipe> registry) {
        Map<ResourceLocation, IRecipe> made = new LinkedHashMap<>();
        Map<String, ModernCrafting.Recipe> modern = new HashMap<>();
        for (var r : ModernCrafting.recipes()) modern.put(r.id().getPath(), r);
        var ores = new Ores();
        int failed = 0;
        for (String[] row : names()) {
            boolean special = row[0].startsWith("*");
            String path = special ? row[0].substring(1) : row[0];
            String now = row.length > 1 ? row[1] : path;
            try {
                var recipe = special ? null : modern.get(now);
                IRecipe entry = special ? SPECIAL.getOrDefault(path, MORE_SPECIAL.get(path)).get() : recipe == null ? null : view(recipe, ores);
                if (entry == null) {
                    failed++;
                    continue;
                }
                var name = new ResourceLocation("minecraft", path);
                entry.setRegistryName(name);
                List<net.minecraft.resources.ResourceLocation> ids = new ArrayList<>();
                if (!now.equals("-")) for (String id : now.split(",")) ids.add(net.minecraft.resources.ResourceLocation.withDefaultNamespace(id));
                GAME.put(entry, new Game(ids, recipe));
                made.put(name, entry);
            } catch (RuntimeException | LinkageError e) {
                failed++;
                LOG.debug("The game's recipe {} has no 1.12.2 form", now, e);
            }
        }
        if (failed > 0) LOG.warn("{} of the game's recipes are missing in the 1.12.2 recipe registry", failed);
        byId = null;
        byName = made;
        made.values().forEach(registry::registerVanilla);
    }

    /** The rows of the name table: a 1.12.2 name, marked with a star when special, and the present name where it is another (several with commas, - for none). */
    static List<String[]> names() {
        List<String[]> out = new ArrayList<>();
        try (var in = GameRecipes1122.class.getClassLoader().getResourceAsStream("legacyconnector/v1_12_2/game-recipes.tsv")) {
            if (in == null) return out;
            var reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line; (line = reader.readLine()) != null;) if (!line.isBlank() && !line.startsWith("#")) out.add(line.strip().split("\t"));
        } catch (IOException e) {
            LOG.warn("The names of 1.12.2's recipes cannot be read: {}", e.toString());
        }
        return out;
    }

    private static IRecipe view(ModernCrafting.Recipe recipe, Ores ores) {
        ItemStack result = Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(recipe.result(), recipe.count()));
        if (result.isEmpty()) return null;
        boolean plain = ores.excluded(result);
        NonNullList<Ingredient> cells = NonNullList.create();
        for (int i = 0; i < recipe.cells().size(); i++) {
            var options = recipe.cells().get(i);
            cells.add(options.isEmpty() ? Ingredient.EMPTY : cell(options, recipe.ingredients().get(i), plain ? null : ores));
        }
        return recipe.shaped() ? new ShapedRecipes(recipe.group(), recipe.width(), recipe.height(), cells, result) : new ShapelessRecipes(recipe.group(), result, cells);
    }

    private static Ingredient cell(List<net.minecraft.world.item.Item> options, com.google.gson.JsonElement json, Ores ores) {
        List<ItemStack> all = new ArrayList<>(), known = new ArrayList<>();
        for (var option : withOldDyes(options)) {
            ItemStack stack = Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(option));
            if (stack.isEmpty() || all.stream().anyMatch(s -> s.getItem() == stack.getItem() && s.mcc$rawDamage() == stack.mcc$rawDamage())) continue;
            all.add(stack);
            if (in1122(stack)) known.add(stack);
        }
        // items 1.12.2 did not have (cherry planks) are taken too, but its recipe did not list them
        List<ItemStack> stacks = known.isEmpty() ? all : known;
        String ore = ores == null ? null : ores.of(stacks);
        Ingredient made = ore != null ? new OreIngredient(ore) : Ingredient.fromStacks(stacks.toArray(new ItemStack[0]));
        if (made != Ingredient.EMPTY) made.mcc$game = new GameCell1122(json, all);
        return made;
    }

    /** 1.14 made dyes of their own for four colours; until then the recipes took what they are made of now. */
    private static final java.util.Map<net.minecraft.world.item.Item, net.minecraft.world.item.Item> OLD_DYES = java.util.Map.of(
            net.minecraft.world.item.Items.BLACK_DYE, net.minecraft.world.item.Items.INK_SAC,
            net.minecraft.world.item.Items.BLUE_DYE, net.minecraft.world.item.Items.LAPIS_LAZULI,
            net.minecraft.world.item.Items.BROWN_DYE, net.minecraft.world.item.Items.COCOA_BEANS,
            net.minecraft.world.item.Items.WHITE_DYE, net.minecraft.world.item.Items.BONE_MEAL);

    private static List<net.minecraft.world.item.Item> withOldDyes(List<net.minecraft.world.item.Item> options) {
        List<net.minecraft.world.item.Item> out = new ArrayList<>(options);
        for (var option : options) {
            var old = OLD_DYES.get(option);
            if (old != null && !out.contains(old)) out.add(old);
        }
        return out;
    }

    /** Whether 1.12.2 had the item. */
    static boolean in1122(ItemStack stack) {
        return name(stack) != null;
    }

    /**
     * The name 1.12.2 had for the stack's item, or null for an item it did not have. The item of a game's block goes by the block, whose object has 1.12.2's
     * name: the item's own may be the present one ({@code bricks} for {@code brick_block}).
     */
    private static String name(ItemStack stack) {
        var block = legacyconnector.v1_12_2.net.minecraft.block.Block.getBlockFromItem(stack.getItem());
        for (var name : new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation[] {stack.getItem().getRegistryName(), block == null ? null : block.getRegistryName()}) {
            if (name == null || !"minecraft".equals(name.getNamespace()) || name.getPath().equals("air")) continue;
            if (VanillaTable1122.item(name.getPath()) != null || VanillaTable1122.block(name.getPath()) != null) return name.getPath();
        }
        return null;
    }

    /**
     * Forge 1.12.2's {@code OreDictionary.initVanillaEntries}: an ingredient of a game recipe whose stacks are all of one of these items became the ore
     * name, except in the recipes for the outputs below. Lists read from its code.
     */
    private static final class Ores {
        private static final int ANY = 32767;
        private final List<Object[]> replacements = new ArrayList<>();
        private final List<Object[]> excluded = new ArrayList<>();

        Ores() {
            String[] any = ("planks plankWood wooden_slab slabWood cobblestone cobblestone glowstone glowstone glass blockGlassColorless prismarine prismarine "
                    + "chest chestWood ender_chest chestEnder trapped_chest chestTrapped stick stickWood gold_ingot ingotGold iron_ingot ingotIron diamond gemDiamond "
                    + "emerald gemEmerald prismarine_shard gemPrismarine prismarine_crystals dustPrismarine redstone dustRedstone glowstone_dust dustGlowstone "
                    + "reeds sugarcane cactus blockCactus paper paper slime_ball slimeball string string leather leather ender_pearl enderpearl gunpowder gunpowder "
                    + "nether_star netherStar feather feather bone bone egg egg").split(" ");
            for (int i = 0; i < any.length; i += 2) replacements.add(new Object[] {any[i], meta(any[i]), any[i + 1]});
            String[] stones = {"stone", "stoneGranite", "stoneGranitePolished", "stoneDiorite", "stoneDioritePolished", "stoneAndesite", "stoneAndesitePolished"};
            for (int i = 0; i < stones.length; i++) replacements.add(new Object[] {"stone", i, stones[i]});
            String[] dyes = {"Black", "Red", "Green", "Brown", "Blue", "Purple", "Cyan", "LightGray", "Gray", "Pink", "Lime", "Yellow", "LightBlue", "Magenta", "Orange", "White"};
            for (int i = 0; i < dyes.length; i++) {
                replacements.add(new Object[] {"dye", i, "dye" + dyes[i]});
                replacements.add(new Object[] {"wool", 15 - i, "wool" + dyes[i]});
                replacements.add(new Object[] {"stained_glass", 15 - i, "blockGlass" + dyes[i]});
                replacements.add(new Object[] {"stained_glass_pane", 15 - i, "paneGlass" + dyes[i]});
            }
            for (String name : ("lapis_block cookie stone_stairs cobblestone_wall fence fence_gate oak_stairs spruce_fence spruce_fence_gate spruce_stairs birch_fence_gate "
                    + "birch_fence birch_stairs jungle_fence jungle_fence_gate jungle_stairs acacia_fence acacia_fence_gate acacia_stairs dark_oak_fence "
                    + "dark_oak_fence_gate dark_oak_stairs glass_pane bone_block boat spruce_boat birch_boat jungle_boat acacia_boat dark_oak_boat wooden_door "
                    + "spruce_door birch_door jungle_door acacia_door dark_oak_door stonebrick").split(" ")) excluded.add(new Object[] {name, 0});
            excluded.add(new Object[] {"stone_slab", ANY});
            excluded.add(new Object[] {"wooden_slab", ANY});
        }

        /** The metadata of a stack Forge made of the plain item (0) or of every subtype. */
        private static int meta(String name) {
            return name.equals("planks") || name.equals("wooden_slab") || name.equals("cobblestone") ? ANY : 0;
        }

        private static boolean is(Object[] entry, ItemStack stack) {
            return entry[0].equals(name(stack))
                    && ((Integer) entry[1] == ANY || (Integer) entry[1] == stack.mcc$rawDamage());
        }

        boolean excluded(ItemStack result) {
            return excluded.stream().anyMatch(e -> is(e, result));
        }

        /** The ore name every stack has, or null. */
        String of(List<ItemStack> stacks) {
            String ore = null;
            for (ItemStack stack : stacks) {
                String name = null;
                for (Object[] r : replacements) if (is(r, stack)) name = (String) r[2];
                if (name == null || ore != null && !ore.equals(name)) return null;
                ore = name;
            }
            return ore;
        }
    }

    /** Whether the recipe is one of the game's own entries (not a mod's in its place). */
    public static boolean isGame(IRecipe recipe) {
        return GAME.containsKey(recipe);
    }

    /** The present ids of the game's recipe that this is, or in whose place a mod registered it; empty for others. */
    static List<net.minecraft.resources.ResourceLocation> idsOf(IRecipe recipe) {
        if (recipe.getRegistryName() == null) return List.of();
        var game = GAME.get(isGame(recipe) ? recipe : replaces(recipe) ? byName.get(recipe.getRegistryName()) : null);
        return game == null ? List.of() : game.ids();
    }

    /** The recipes in the registry that mods registered. */
    public static int registeredByMods() {
        int n = 0;
        for (IRecipe r : Registries1122.RECIPES.recorded()) if (!isGame(r)) n++;
        return n;
    }

    /** Whether a mod's recipe is registered in the place of one of the game's. */
    static boolean replaces(IRecipe recipe) {
        return !isGame(recipe) && byName.containsKey(recipe.getRegistryName()) && Registries1122.RECIPES.containsValue(recipe);
    }

    /** The entry that stands for a recipe of the game, by the recipe's present id. */
    private static volatile Map<net.minecraft.resources.ResourceLocation, IRecipe> byId;

    /** Whether the registry still holds the entry of this recipe of the game; true for one 1.12.2 had no entry for. */
    static boolean answers(net.minecraft.resources.ResourceLocation id) {
        if (byName.isEmpty()) return true; // never read: nobody removed any
        var entries = byId;
        if (entries == null) {
            entries = new HashMap<>();
            for (IRecipe entry : byName.values()) for (var each : GAME.get(entry).ids()) entries.put(each, entry);
            byId = entries;
        }
        IRecipe entry = entries.get(id);
        return entry == null || Registries1122.RECIPES.containsValue(entry);
    }

    /** How many of the game's recipes mods took out of the registry without another in their place. */
    static int removed() {
        int n = 0;
        for (var name : byName.keySet()) if (Registries1122.RECIPES.registered(name) == null) n++;
        return n;
    }

    /** Writes the game's recipes that mods removed or replaced, over the game's own files. */
    public static void generate(Map<String, Supplier<byte[]>> out) {
        List<String> removed = new ArrayList<>(), replaced = new ArrayList<>();
        byte[] disabled = VanillaRecipes1710.DISABLED.getBytes(StandardCharsets.UTF_8);
        for (var e : byName.entrySet()) {
            IRecipe now = Registries1122.RECIPES.registered(e.getKey());
            if (now == e.getValue()) continue;
            var ids = GAME.get(e.getValue()).ids();
            byte[] written = now == null ? null : RecipeBridge1122.inPlace(now);
            (written == null ? removed : replaced).add(ids.isEmpty() ? e.getKey().getPath() : ids.get(0).getPath());
            for (var id : ids) out.put("data/" + id.getNamespace() + "/recipe/" + id.getPath() + ".json", () -> disabled);
            String at = ids.isEmpty() ? e.getKey().getPath() : ids.get(0).getPath();
            if (written != null) out.put("data/minecraft/recipe/" + at + ".json", () -> written);
        }
        // the loom does not make the patterns that mods added; a mod that took the recipe out took it from them too
        var name = new ResourceLocation("minecraft", "banneraddpattern");
        if (!Pictures1122.patterns().isEmpty() && byName.get(name) != null && Registries1122.RECIPES.registered(name) == byName.get(name)) {
            byte[] made = ("{\"type\":\"" + org.kylebeep.legacyconnector.v1_12_2.adapter.LegacyRecipes1122.customType() + "\",\"legacy\":\"" + RecipesBanners.mcc$Added.NAME
                    + "\"}").getBytes(StandardCharsets.UTF_8);
            out.put("data/legacyconnector/recipe/banner_add_pattern.json", () -> made);
        }
        if (!removed.isEmpty()) LOG.info("1.12.2 mods removed {} recipe(s) of the game: {}", removed.size(), removed);
        if (!replaced.isEmpty()) LOG.info("1.12.2 mods put their own in the place of {} recipe(s) of the game: {}", replaced.size(), replaced);
    }

    /** The recipe manager whose reload has bound its tags: before that a tag ingredient takes nothing, and would keep that answer. */
    private static volatile RecipeManager bound;
    private static volatile RecipeManager goneIn;
    private static volatile Set<IRecipe> gone = Set.of();

    /** Tags are bound (again): what the game's recipes take may be another now. */
    static void tagsBound() {
        goneIn = null;
        bound = ReloadRecipes.manager();
    }

    /** Whether a data pack or script took the game's recipe behind the entry out, or made another of it: a grid must not craft by the old one. */
    static boolean gone(IRecipe recipe) {
        if (!isGame(recipe)) return false;
        RecipeManager manager = ReloadRecipes.manager();
        if (manager == null || manager != bound) return false;
        if (goneIn != manager) {
            Set<IRecipe> out = Collections.newSetFromMap(new IdentityHashMap<>());
            synchronized (GAME) {
                GAME.forEach((entry, game) -> {
                    if (!holds(manager, game)) out.add(entry);
                });
            }
            gone = out;
            goneIn = manager;
        }
        return gone.contains(recipe);
    }

    private static boolean holds(RecipeManager manager, Game game) {
        var was = game.recipe();
        // one the game has no recipe for any more (banner patterns are the loom's) cannot have been taken out of the data packs
        if (was == null) return game.ids().isEmpty() || game.ids().stream().anyMatch(id -> manager.byKey(id).filter(h -> h.value().isSpecial()).isPresent());
        var holder = manager.byKey(game.ids().get(0)).orElse(null);
        if (holder == null) return false;
        List<net.minecraft.world.item.crafting.Ingredient> cells;
        if (was.shaped()) {
            if (!(holder.value() instanceof ShapedRecipe s) || s.getWidth() != was.width() || s.getHeight() != was.height()) return false;
            cells = s.getIngredients();
        } else {
            if (!(holder.value() instanceof ShapelessRecipe s)) return false;
            cells = s.getIngredients();
        }
        if (cells.size() != was.cells().size()) return false;
        for (int i = 0; i < cells.size(); i++) {
            var options = was.cells().get(i);
            if (options.isEmpty() ? !cells.get(i).isEmpty() : !cells.get(i).test(new net.minecraft.world.item.ItemStack(options.get(0)))) return false;
        }
        var registries = ReloadRecipes.registries();
        var result = holder.value().getResultItem(registries != null ? registries : net.minecraft.core.RegistryAccess.EMPTY);
        return result.is(was.result()) && result.getCount() == was.count();
    }

    static {
        // the closed world's recipe manager
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(() -> {
            bound = null;
            goneIn = null;
            gone = Set.of();
        });
    }
}
