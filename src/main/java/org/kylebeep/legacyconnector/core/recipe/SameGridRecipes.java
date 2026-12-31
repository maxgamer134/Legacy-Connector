package org.kylebeep.legacyconnector.core.recipe;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import org.kylebeep.legacyconnector.api.LegacyApi;
import org.kylebeep.legacyconnector.api.LegacyVersion;
import org.kylebeep.legacyconnector.core.LegacyConfig;
import org.kylebeep.legacyconnector.core.ReloadRecipes;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.RecipeBridge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Legacy recipes whose crafting grid also makes something else ({@code recipes.sameGrid}, on). The game takes the first recipe that matches, in the order
 * of a hash map: which of the two items a grid made was chance, and the other could not be made. After every data pack load the order is fixed
 * ({@link EqualGrids}) and an item that no grid makes any more is made from the item its grid gives now:
 * <ol>
 * <li>vanilla's recipes for items 1.7.10 had (its list held them in front of the mods', and Forge's sort kept that for equal grids), and any recipe
 * with an ingredient 1.7.10 did not have (a mod's "any planks" recipe must not take the slabs of a new wood)</li>
 * <li>1.7.10's and Beta's mods, in the order of the old recipe list: shaped ones first (Forge's {@code RecipeSorter}; its order by recipe size never
 * decides between equal grids)</li>
 * <li>vanilla's recipes for items 1.12.2 had, then 1.12.2's mods in the order they registered</li>
 * <li>everything else</li>
 * </ol>
 * {@code LegacyRecipes.vanillaFirst} moves legacy recipes behind all of vanilla's; among themselves, and towards modern mods, they keep this order. A
 * modern recipe it names goes last of all.
 * Recipes with logic of their own (a mod's recipe class, special recipes) cannot be compared and stay where they are.
 */
public final class SameGridRecipes {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/SameGrid");
    static final String PREFIX = "same_grid/";
    /** Added to a legacy recipe's tier: 5 is behind vanilla's 0 to 4, and the legacy ones keep their order. */
    private static final int BEHIND_VANILLA = 5;
    private static final int NOT_VANILLA = 10;
    private static final int LAST_OF_ALL = 20;
    private static final List<Predicate<ResourceLocation>> LAST = new CopyOnWriteArrayList<>();
    private static final Set<String> LOGGED = java.util.Collections.synchronizedSet(new HashSet<>());
    /** Legacy recipes that go after a recipe of the game, a modern mod or a data pack. */
    private static volatile Set<ResourceLocation> behind = Set.of();

    private SameGridRecipes() {}

    /** Recipes that go last among those with the same grid (public API: {@code LegacyRecipes.vanillaFirst}). */
    public static void putLast(Predicate<ResourceLocation> recipes) {
        LAST.add(recipes);
    }

    public static void register(IEventBus game) {
        // the tags are bound now, and what legacy mods add to them; after the handlers that still change recipes
        game.addListener(EventPriority.LOWEST, (TagsUpdatedEvent e) -> {
            if (e.getUpdateCause() != TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD) return;
            RecipeManager manager = ReloadRecipes.manager();
            if (manager == null) return;
            try {
                apply(manager, LegacyApi::versionOfNamespace);
            } catch (RuntimeException | LinkageError ex) {
                behind = Set.of();
                LOG.warn("Recipes with the same grid keep the game's order", ex);
            }
        });
    }

    /** Whether the legacy recipe of this id goes after a modern one that takes a grid of its: legacy crafting code then asks the game first. */
    public static boolean isBehind(ResourceLocation id) {
        return id != null && behind.contains(id);
    }

    /** {@link #isBehind(ResourceLocation)} for a registered 1.12.2 recipe. */
    public static boolean isBehind1122(legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe recipe) {
        Set<ResourceLocation> now = behind;
        if (now.isEmpty() || recipe == null || recipe.getRegistryName() == null) return false;
        for (ResourceLocation id : ids1122(recipe.getRegistryName())) if (now.contains(id)) return true;
        return false;
    }

    /** The ids a 1.12.2 recipe can have in the game: made in code (RecipeBridge1122), or a file of the mod's jar. */
    public static List<ResourceLocation> ids1122(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation name) {
        String ns = org.kylebeep.legacyconnector.core.Ids.modernModId(name.getNamespace());
        String path = org.kylebeep.legacyconnector.core.Ids.normalizePath(name.getPath());
        return List.of(ResourceLocation.fromNamespaceAndPath(ns, path.replace('/', '_') + "_code"), ResourceLocation.fromNamespaceAndPath(ns, path));
    }

    /** @param versions the legacy version of the mod that owns a namespace */
    static void apply(RecipeManager manager, Function<String, Optional<LegacyVersion>> versions) {
        behind = Set.of();
        if (!LegacyConfig.sameGridRecipes()) return;
        List<RecipeHolder<CraftingRecipe>> crafting = manager.getAllRecipesFor(RecipeType.CRAFTING);
        Reader reader = new Reader(versions);
        List<EqualGrids.Grid> grids = new ArrayList<>();
        List<Integer> at = new ArrayList<>();
        boolean legacy = false;
        for (int i = 0; i < crafting.size(); i++) {
            EqualGrids.Grid g = reader.read(crafting.get(i), i);
            if (g == null) continue;
            legacy |= g.family() != null;
            grids.add(g);
            at.add(i);
        }
        if (!legacy) return;
        EqualGrids.Plan plan = EqualGrids.plan(grids);
        if (plan.clashes().isEmpty()) return;

        List<RecipeHolder<?>> ordered = new ArrayList<>(crafting);
        for (int i = 0; i < plan.order().length; i++) ordered.set(at.get(i), crafting.get(at.get(plan.order()[i])));
        List<RecipeHolder<?>> added = new ArrayList<>();
        Map<String, Integer> names = new HashMap<>();
        for (EqualGrids.Exchange x : plan.exchanges()) added.add(reader.recipe(x, names));
        List<RecipeHolder<?>> all = new ArrayList<>(ordered);
        all.addAll(added);
        for (RecipeHolder<?> h : manager.getOrderedRecipes()) if (h.value().getType() != RecipeType.CRAFTING) all.add(h);
        manager.replaceRecipes(all);

        Set<ResourceLocation> second = new HashSet<>();
        int asBefore = 0;
        for (EqualGrids.Clash c : plan.clashes()) {
            if (c.first().family() == null) second.add(ResourceLocation.parse(c.second().id()));
            // a large pack has tens of thousands of these, and nothing about them is new to its player: counted, each one only in the debug log
            if (c.left() == EqualGrids.Left.AS_BEFORE) {
                asBefore++;
                if (LOG.isDebugEnabled()) LOG.debug("Same crafting grid: {} goes before {}; the old game had the same clash", c.first().id(), c.second().id());
                continue;
            }
            if (LOGGED.add(c.first().id() + ">" + c.second().id())) {
                LOG.info("Same crafting grid: {} (makes {}) goes before {} (makes {}); {}", c.first().id(), describe(c.first()), c.second().id(), describe(c.second()),
                        switch (c.left()) {
                            case OTHER_INGREDIENTS -> "the second still takes other ingredients";
                            case OTHER_RECIPE -> "its item has another recipe";
                            case EXCHANGE -> "its item is made from the first one's";
                            case AS_BEFORE -> throw new IllegalStateException(); // counted above
                            case NOTHING -> "NO recipe makes its item (an exchange would clash with another recipe or make items from nothing)";
                        });
            }
        }
        behind = Set.copyOf(second);
        LOG.info("{} pair(s) of recipes with the same crafting grid put in a fixed order ({} of them the old game had too), {} exchange recipe(s) added", plan.clashes().size(), asBefore, added.size());
    }

    private static String describe(EqualGrids.Grid g) {
        return g.count() + " " + BuiltInRegistries.ITEM.getKey((Item) g.result().item()) + (DataComponentPatch.EMPTY.equals(g.result().data()) ? "" : " (subtype)");
    }

    /** Reads the game's recipes; ingredients are shared by many recipes, so their cells are kept. */
    private static final class Reader {
        private final Map<Ingredient, EqualGrids.Cell> cells = new HashMap<>();
        private final Map<EqualGrids.Key, ItemStack> stacks = new HashMap<>();
        private final Map<ResourceLocation, Integer> places1710 = RecipeBridge.listOrder();
        private final Map<ResourceLocation, Integer> places1122 = new HashMap<>();
        private final Map<String, Optional<LegacyVersion>> versions = new HashMap<>();
        private final Function<String, Optional<LegacyVersion>> lookup;
        private final Set<Item> old1710 = OldItems.of1710();
        private final Set<Item> old1122 = OldItems.of1122();

        Reader(Function<String, Optional<LegacyVersion>> lookup) {
            this.lookup = lookup;
            int n = 0;
            for (var recipe : Registries1122.RECIPES.getValues()) {
                n++;
                if (recipe.getRegistryName() == null) continue;
                for (ResourceLocation id : ids1122(recipe.getRegistryName())) places1122.putIfAbsent(id, n);
            }
        }

        private Optional<LegacyVersion> version(ResourceLocation id) {
            return versions.computeIfAbsent(id.getNamespace(), lookup);
        }

        EqualGrids.Grid read(RecipeHolder<CraftingRecipe> holder, int index) {
            CraftingRecipe recipe = holder.value();
            Class<?> kind = recipe.getClass();
            boolean strict = kind == StrictShapedRecipe.class;
            boolean shaped = strict || kind == ShapedRecipe.class || kind == OversizedCraftingRecipe.Shaped.class;
            if (!shaped && kind != ShapelessRecipe.class && kind != OversizedCraftingRecipe.Shapeless.class) return null;
            ItemStack made = recipe.getResultItem(net.minecraft.core.RegistryAccess.EMPTY);
            if (made == null || made.isEmpty()) return null;
            List<EqualGrids.Cell> read = new ArrayList<>();
            boolean modernOnly = false;
            boolean had1122 = old1122.contains(made.getItem());
            for (Ingredient ingredient : recipe.getIngredients()) {
                EqualGrids.Cell c = ingredient.isEmpty() ? EqualGrids.Cell.EMPTY : cells.computeIfAbsent(ingredient, Reader::cell);
                if (c.isEmpty() && !ingredient.isEmpty()) return null; // nothing fits: an empty tag
                read.add(c);
                if (c.isEmpty()) continue;
                modernOnly |= c.items().stream().noneMatch(item -> old1710.contains(item) || isLegacy((Item) item));
                had1122 &= c.items().stream().anyMatch(old1122::contains);
            }
            ResourceLocation id = holder.id();
            EqualGrids.Key result = key(made);
            stacks.putIfAbsent(result, made.copyWithCount(1));

            LegacyVersion version = version(id).map(LegacyVersion::family).orElse(null);
            boolean bridged = places1710.containsKey(id);
            boolean old = bridged || version != null && !version.isInPlace();
            boolean last = LAST.stream().anyMatch(p -> p.test(id));
            boolean of1122 = !bridged && version == LegacyVersion.V1_12_2;
            boolean vanilla = "minecraft".equals(id.getNamespace());
            int tier;
            if (old) tier = of1122 ? 3 : 1;
            else if (modernOnly || vanilla && old1710.contains(made.getItem())) tier = 0;
            else if (vanilla) tier = had1122 ? 2 : 4;
            else tier = LAST.isEmpty() ? 4 : NOT_VANILLA; // behind the legacy recipes that were put behind vanilla's
            long place = index;
            if (tier == 1) place = (shaped ? 0L : 1L << 40) + places1710.getOrDefault(id, Integer.MAX_VALUE);
            else if (tier == 3) place = places1122.getOrDefault(id, Integer.MAX_VALUE);
            if (last) tier += old ? BEHIND_VANILLA : LAST_OF_ALL;
            String family = old ? of1122 ? "1.12.2" : version != null && version.isBeta() ? "b1.7.3" : "1.7.10" : last ? "last" : null;
            int w = shaped ? ((ShapedRecipe) recipe).getWidth() : 0;
            int h = shaped ? ((ShapedRecipe) recipe).getHeight() : 0;
            return new EqualGrids.Grid(id.toString(), w, h, shaped && !strict, read, result, made.getCount(), made.getMaxStackSize(), tier, place, family);
        }

        private boolean isLegacy(Item item) {
            return version(BuiltInRegistries.ITEM.getKey(item)).isPresent();
        }

        private static EqualGrids.Cell cell(Ingredient ingredient) {
            if (ingredient.hasNoItems()) return EqualGrids.Cell.EMPTY;
            boolean strict = ingredient.getCustomIngredient() instanceof DataComponentIngredient d && d.isStrict()
                    || ingredient.getCustomIngredient() instanceof org.kylebeep.legacyconnector.v1_20_1.migrate.StrictNbtIngredient1201;
            List<EqualGrids.Key> keys = new ArrayList<>();
            for (ItemStack s : ingredient.getItems()) {
                if (s.isEmpty()) continue;
                boolean any = !ingredient.isCustom() || s.getComponentsPatch().isEmpty() && !strict;
                keys.add(new EqualGrids.Key(s.getItem(), any ? null : s.getComponentsPatch()));
            }
            return new EqualGrids.Cell(keys);
        }

        /** What a recipe makes: a stack without components is that very subtype, not any of them. */
        private static EqualGrids.Key key(ItemStack made) {
            return new EqualGrids.Key(made.getItem(), made.getComponentsPatch());
        }

        RecipeHolder<?> recipe(EqualGrids.Exchange x, Map<String, Integer> names) {
            ItemStack from = stacks.get(x.from());
            ItemStack to = stacks.get(x.to()).copyWithCount(x.get());
            // an item of the game or of a modern mod is taken as it is; a legacy item only as the subtype the grid makes
            Ingredient in = DataComponentPatch.EMPTY.equals(x.from().data()) && !isLegacy(from.getItem()) ? Ingredient.of(from.getItem())
                    : DataComponentIngredient.of(from.getComponentsPatch().isEmpty(), from);
            net.minecraft.core.NonNullList<Ingredient> list = net.minecraft.core.NonNullList.withSize(x.give(), in);
            ResourceLocation item = BuiltInRegistries.ITEM.getKey(to.getItem());
            String path = PREFIX + item.getNamespace() + "/" + item.getPath();
            int n = names.merge(path, 1, Integer::sum);
            return new RecipeHolder<>(ResourceLocation.fromNamespaceAndPath("legacyconnector", n == 1 ? path : path + "_" + n),
                    new ShapelessRecipe("", CraftingBookCategory.MISC, to, list));
        }
    }
}
