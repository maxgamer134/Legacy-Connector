package org.kylebeep.legacyconnector.v1_12_2.adapter;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.RecipesBanners;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IngredientType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.kylebeep.legacyconnector.core.recipe.GridPlace;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.RecipeBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/**
 * 1.12.2 crafting recipes that a data pack recipe alone cannot express. A mod's SUBCLASS of the shaped or shapeless recipe classes with
 * its own matching or result (upgrade recipes that keep the input's NBT, upgrade kits that only fit one tier) is generated with the
 * data pack's pattern, so recipe viewers show it normally, while matching and the result come from the legacy object. An ingredient that
 * a mod registered as a stack with NBT matches by item as 1.12 did, but is shown with that NBT.
 */
public final class LegacyRecipes1122 {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Recipes");
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, "legacyconnector");
    private static final DeferredRegister<IngredientType<?>> INGREDIENTS = DeferredRegister.create(NeoForgeRegistries.Keys.INGREDIENT_TYPES, "legacyconnector");
    private static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<Shaped>> SHAPED = SERIALIZERS.register("legacy_shaped_1122", ShapedSerializer::new);
    private static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<Shapeless>> SHAPELESS = SERIALIZERS.register("legacy_shapeless_1122", ShapelessSerializer::new);
    private static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<Custom>> CUSTOM = SERIALIZERS.register("legacy_custom_1122", CustomSerializer::new);
    static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<ArmorDye1122>> ARMOR_DYE = SERIALIZERS.register("armor_dye_1122",
            () -> new net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer<>(ArmorDye1122::new));
    private static final DeferredHolder<IngredientType<?>, IngredientType<ShownStacks>> SHOWN = INGREDIENTS.register("legacy_stacks",
            () -> new IngredientType<>(ShownStacks.CODEC));

    private static final DeferredHolder<IngredientType<?>, IngredientType<OwnIngredient>> OWN = INGREDIENTS.register("legacy_ingredient",
            () -> new IngredientType<>(OwnIngredient.CODEC));

    private static int failures;

    private LegacyRecipes1122() {}

    public static void register(IEventBus modBus) {
        SERIALIZERS.register(modBus);
        INGREDIENTS.register(modBus);
    }

    public static String shapedType() {
        return "legacyconnector:legacy_shaped_1122";
    }

    public static String shapelessType() {
        return "legacyconnector:legacy_shapeless_1122";
    }

    /** An ingredient of the mod's own class: the legacy object says what it takes. */
    public static String ingredientType() {
        return "legacyconnector:legacy_ingredient";
    }

    /** A recipe class of the mod's own (neither shaped nor shapeless): matching, result and leftovers are all the legacy object's. */
    public static String customType() {
        return "legacyconnector:legacy_custom_1122";
    }

    /** Whether a mod class between the recipe's class and the layer's own declares matching or result logic. */
    public static boolean overridesLogic(IRecipe recipe) {
        if (recipe instanceof legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapedRecipes shaped && shaped.copyIngredientNBT) return true;
        for (Class<?> c = recipe.getClass(); c != null && !c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
            if (org.kylebeep.legacyconnector.util.OwnMethods.declaresAny(c, m -> !m.isBridge() && !m.isStatic()
                    && (m.name().equals("getCraftingResult") && m.count() == 1 || m.name().equals("matches") && m.count() == 2))) return true;
        }
        return false;
    }

    /**
     * The registry by name: a crafting grid asks every delegating recipe, so a scan of the registry per question is too slow. Kept as text: 1.12
     * names may hold characters a 1.21 ResourceLocation rejects (a track mod's {@code mod:spike#1$1}).
     */
    private static final java.util.Map<String, IRecipe> BY_NAME = new java.util.concurrent.ConcurrentHashMap<>();

    private static IRecipe legacy(String id) {
        if (id.equals(RecipesBanners.mcc$Added.NAME)) return RecipesBanners.mcc$Added.RECIPE;
        IRecipe known = BY_NAME.get(id);
        if (known != null && Registries1122.RECIPES.containsValue(known)) return known;
        BY_NAME.clear();
        for (var e : Registries1122.RECIPES.getEntries()) {
            if (e.getKey() != null) BY_NAME.put(e.getKey().toString(), e.getValue());
        }
        return BY_NAME.get(id);
    }

    /** The container the grid lies in (a recipe asks it for its crafting table or player: {@code inv.eventHandler}), or null. */
    private static Container window() {
        var menu = org.kylebeep.legacyconnector.core.CraftingWindow.current();
        if (menu == null) return null;
        try {
            return org.kylebeep.legacyconnector.v1_12_2.entity.MenuView1122.of(menu);
        } catch (RuntimeException | LinkageError e) {
            failed("(its window " + menu.getClass().getName() + ")", e);
            return null;
        }
    }

    /** The grid as the legacy code expects it: the one the input was cut out of when it lies at its own place, else a 3x3 (or larger) with the input at the offset. */
    static InventoryCrafting grid(CraftingInput input, int offsetX, int offsetY) {
        boolean own = GridPlace.known(input) && GridPlace.left(input) == offsetX && GridPlace.top(input) == offsetY;
        InventoryCrafting grid = new InventoryCrafting(window(), own ? GridPlace.width(input) : Math.max(3, input.width() + offsetX),
                own ? GridPlace.height(input) : Math.max(3, input.height() + offsetY));
        for (int y = 0; y < input.height(); y++) {
            for (int x = 0; x < input.width(); x++) {
                grid.mcc$fill(x + offsetX + (y + offsetY) * grid.getWidth(), Stacks1122.fromModern(input.getItem(x, y)));
            }
        }
        return grid;
    }

    /**
     * Where the trimmed input sat in the 3x3 of the last successful match, per recipe. 1.21 hands recipes the trimmed input, but 1.12 recipes
     * whose own matching does not mirror or slide (IC2's patterns with a leading blank column, a shovel as " B"/" S"/" S") only match when the
     * stacks sit at certain columns of the real grid: the input is tried at every offset of the 3x3 and the one that matched is remembered, so the
     * result and the leftovers are computed from the same placement.
     */
    private static final java.util.Map<String, int[]> PLACED = new java.util.concurrent.ConcurrentHashMap<>();

    /** The place of the last match; without one the input's own. */
    private static int[] placement(String name, CraftingInput input) {
        int[] p = PLACED.get(name);
        return p == null ? new int[] {GridPlace.left(input), GridPlace.top(input)} : p;
    }

    static void failed(String name, Throwable e) {
        if (failures++ < 5 || failures % 500 == 0) LOG.warn("The 1.12.2 recipe {} failed ({} so far): {}", name, failures, e.toString());
    }

    /**
     * Items an addon's group stands in for ({@code LegacyRecipes.sameThing}), per recipe, from the last match that needed them: the recipe's
     * displayed ingredients take the group, but its matching is the mod's own code, so a grouped item is handed to it as the member it
     * accepts. Result and leftovers are computed from the same substitution.
     */
    private static final java.util.Map<String, java.util.Map<net.minecraft.world.item.Item, net.minecraft.world.item.Item>> SUBSTITUTED = new java.util.concurrent.ConcurrentHashMap<>();
    /** Most substitutions tried per match (a grid of several grouped items multiplies the choices). */
    private static final int MAX_SUBSTITUTIONS = 64;

    private static boolean matches(String name, CraftingInput input, Level level) {
        if (matchesAsIs(name, input, level)) {
            SUBSTITUTED.remove(name);
            return true;
        }
        if (input.isEmpty() || !org.kylebeep.legacyconnector.api.internal.RecipeRewrites.anyGroup()) return false;
        // the grouped items of the grid, each with the members it may stand for
        List<net.minecraft.world.item.Item> grouped = new java.util.ArrayList<>();
        List<List<net.minecraft.world.item.Item>> choices = new java.util.ArrayList<>();
        for (int i = 0; i < input.size(); i++) {
            var item = input.getItem(i).getItem();
            if (input.getItem(i).isEmpty() || grouped.contains(item)) continue;
            var others = org.kylebeep.legacyconnector.api.internal.RecipeRewrites.sameAs(item);
            if (others.isEmpty()) continue;
            grouped.add(item);
            List<net.minecraft.world.item.Item> options = new java.util.ArrayList<>();
            options.add(item);
            options.addAll(others);
            choices.add(options);
        }
        if (grouped.isEmpty()) return false;
        int[] pick = new int[grouped.size()];
        for (int tried = 0; tried < MAX_SUBSTITUTIONS; tried++) {
            // next combination (the first, all items as they are, already failed)
            int k = 0;
            while (k < pick.length && ++pick[k] == choices.get(k).size()) pick[k++] = 0;
            if (k == pick.length) return false;
            java.util.Map<net.minecraft.world.item.Item, net.minecraft.world.item.Item> subst = new java.util.HashMap<>();
            for (int i = 0; i < pick.length; i++) if (pick[i] != 0) subst.put(grouped.get(i), choices.get(i).get(pick[i]));
            if (matchesAsIs(name, substitute(input, subst), level)) {
                SUBSTITUTED.put(name, java.util.Map.copyOf(subst));
                return true;
            }
        }
        return false;
    }

    /** {@code input} with the items of {@code subst} replaced (count and components kept). */
    private static CraftingInput substitute(CraftingInput input, java.util.Map<net.minecraft.world.item.Item, net.minecraft.world.item.Item> subst) {
        if (subst == null || subst.isEmpty()) return input;
        List<ItemStack> items = new java.util.ArrayList<>(input.size());
        for (int i = 0; i < input.size(); i++) {
            ItemStack s = input.getItem(i);
            var to = s.isEmpty() ? null : subst.get(s.getItem());
            items.add(to == null ? s : s.transmuteCopy(to, s.getCount()));
        }
        return GridPlace.same(input, CraftingInput.of(input.width(), input.height(), items));
    }

    /** Whether the recipe of the old registry that the recipe {@code id} was made from takes the grid, wherever in it; null when there is none to ask. */
    public static Boolean oldTakes(net.minecraft.resources.ResourceLocation id, CraftingInput input, Level level) {
        IRecipe r = RecipeBridge1122.craftingSource(id);
        if (r == null) return null;
        try {
            var world = WorldBridge1122.wrap(level);
            if (GridPlace.known(input)) return r.matches(grid(input, GridPlace.left(input), GridPlace.top(input)), world);
            for (int top = 0; top <= Math.max(3, input.height()) - input.height(); top++) {
                for (int left = 0; left <= Math.max(3, input.width()) - input.width(); left++) {
                    if (r.matches(grid(input, left, top), world)) return true;
                }
            }
            return false;
        } catch (RuntimeException | LinkageError e) {
            failed(id.toString(), e);
            return null;
        }
    }

    private static boolean matchesAsIs(String name, CraftingInput input, Level level) {
        IRecipe r = legacy(name);
        if (r == null || input.isEmpty()) return false;
        try {
            var world = WorldBridge1122.wrap(level);
            // where the items lie, as 1.12.2 asked; anywhere in a table only when nobody knows where that is (a machine of today with a cut input)
            int left = GridPlace.left(input), top = GridPlace.top(input);
            InventoryCrafting own = grid(input, left, top);
            if (r.matches(own, world)) return placed(name, r, own, left, top, true);
            if (GridPlace.known(input)) return false;
            int gw = Math.max(3, input.width()), gh = Math.max(3, input.height());
            for (int oy = 0; oy <= gh - input.height(); oy++) {
                for (int ox = 0; ox <= gw - input.width(); ox++) {
                    if (ox == left && oy == top) continue;
                    InventoryCrafting grid = grid(input, ox, oy);
                    if (r.matches(grid, world)) return placed(name, r, grid, ox, oy, false);
                }
            }
            return false;
        } catch (RuntimeException | LinkageError e) {
            failed(name, e);
            return false;
        }
    }

    private static boolean placed(String name, IRecipe r, InventoryCrafting grid, int x, int y, boolean own) {
        var out = r.getCraftingResult(grid);
        if (out == null || out.isEmpty()) return false;
        if (own) PLACED.remove(name);
        else PLACED.put(name, new int[] {x, y});
        return true;
    }

    private static ItemStack assemble(String name, CraftingInput input) {
        IRecipe r = legacy(name);
        if (r == null) return ItemStack.EMPTY;
        try {
            int[] at = placement(name, input);
            var out = r.getCraftingResult(grid(substitute(input, SUBSTITUTED.get(name)), at[0], at[1]));
            // an addon's result swap (LegacyRecipes.resultAs), as the displayed recipe shows it
            return out == null ? ItemStack.EMPTY : org.kylebeep.legacyconnector.api.internal.RecipeRewrites.swapped(Stacks1122.toModern(out).copy());
        } catch (RuntimeException | LinkageError e) {
            failed(name, e);
            return ItemStack.EMPTY;
        }
    }

    /** Whether a mod class of the recipe says itself what stays in the grid. */
    private static final ClassValue<Boolean> OWN_LEFTOVERS = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && !c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
                if (org.kylebeep.legacyconnector.util.OwnMethods.declaresAny(c, m -> !m.isBridge() && !m.isStatic() && m.name().equals("getRemainingItems") && m.count() == 1)) return true;
            }
            return false;
        }
    };

    /** What the legacy recipe leaves in the grid; null for the game's own rule ({@code onlyOwn}: also when no class of the mod's has one). */
    private static NonNullList<ItemStack> leftovers(String name, CraftingInput input, boolean onlyOwn) {
        IRecipe r = legacy(name);
        if (r == null || onlyOwn && !OWN_LEFTOVERS.get(r.getClass())) return null;
        try {
            int[] at = placement(name, input);
            InventoryCrafting grid = grid(substitute(input, SUBSTITUTED.get(name)), at[0], at[1]);
            var left = r.getRemainingItems(grid);
            NonNullList<ItemStack> out = NonNullList.withSize(input.size(), ItemStack.EMPTY);
            for (int y = 0; y < input.height(); y++) {
                for (int x = 0; x < input.width(); x++) {
                    int slot = x + at[0] + (y + at[1]) * grid.getWidth();
                    if (left != null && slot < left.size()) out.set(x + y * input.width(), Stacks1122.toModern(left.get(slot)).copy());
                }
            }
            return out;
        } catch (RuntimeException | LinkageError e) {
            failed(name, e);
            return null;
        }
    }

    static final class Shaped extends ShapedRecipe {
        private final ShapedRecipePattern pattern;
        private final ItemStack base;
        private final String name;

        Shaped(ShapedRecipePattern pattern, ItemStack base, String name) {
            super("", CraftingBookCategory.MISC, pattern, base, false);
            this.pattern = pattern;
            this.base = base;
            this.name = name;
        }

        @Override
        public boolean matches(CraftingInput input, Level level) {
            return LegacyRecipes1122.matches(name, input, level);
        }

        @Override
        public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
            return LegacyRecipes1122.assemble(name, input);
        }

        @Override
        public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
            NonNullList<ItemStack> left = LegacyRecipes1122.leftovers(name, input, true);
            return left != null ? left : super.getRemainingItems(input);
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return SHAPED.get();
        }
    }

    private static final class Shapeless extends ShapelessRecipe {
        private final ItemStack base;
        private final String name;

        Shapeless(List<Ingredient> ingredients, ItemStack base, String name) {
            super("", CraftingBookCategory.MISC, base, NonNullList.copyOf(ingredients));
            this.base = base;
            this.name = name;
        }

        @Override
        public boolean matches(CraftingInput input, Level level) {
            return LegacyRecipes1122.matches(name, input, level);
        }

        @Override
        public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
            return LegacyRecipes1122.assemble(name, input);
        }

        @Override
        public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
            NonNullList<ItemStack> left = LegacyRecipes1122.leftovers(name, input, true);
            return left != null ? left : super.getRemainingItems(input);
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return SHAPELESS.get();
        }
    }

    /** Special, so recipe books and viewers leave it to the mod's own JEI wrappers (1.12 JEI did not show unknown recipe classes either). */
    private static final class Custom extends net.minecraft.world.item.crafting.CustomRecipe {
        private final String name;
        private volatile NonNullList<Ingredient> ingredients;

        Custom(String name) {
            super(CraftingBookCategory.MISC);
            this.name = name;
        }

        @Override
        public boolean matches(CraftingInput input, Level level) {
            return LegacyRecipes1122.matches(name, input, level);
        }

        @Override
        public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
            return LegacyRecipes1122.assemble(name, input);
        }

        @Override
        public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
            NonNullList<ItemStack> left = LegacyRecipes1122.leftovers(name, input, false);
            return left != null ? left : super.getRemainingItems(input);
        }

        /**
         * The recipe's own ingredients ({@code IRecipe.getIngredients}), as the stacks each one shows, for what reads a recipe's ingredients
         * (recipe scripts' input filters, recipe viewers); matching stays the legacy recipe's.
         */
        @Override
        public NonNullList<Ingredient> getIngredients() {
            NonNullList<Ingredient> list = ingredients;
            if (list != null) return list;
            list = NonNullList.create();
            IRecipe r = legacy(name);
            try {
                if (r != null) for (var in : r.getIngredients()) {
                    if (in == null) continue;
                    List<ItemStack> shown = new ArrayList<>();
                    for (var stack : in.mcc$listedStacks()) {
                        ItemStack modern = Stacks1122.toModern(stack);
                        if (!modern.isEmpty()) shown.add(modern.copy());
                    }
                    if (!shown.isEmpty()) list.add(ShownStacks.of(shown));
                }
            } catch (RuntimeException | LinkageError e) {
                failed(name, e);
            }
            ingredients = list;
            return list;
        }

        /** The legacy recipe's output ({@code IRecipe.getRecipeOutput}), for output filters and recipe viewers. */
        @Override
        public ItemStack getResultItem(HolderLookup.Provider registries) {
            IRecipe r = legacy(name);
            if (r == null) return ItemStack.EMPTY;
            try {
                var out = r.getRecipeOutput();
                return out == null ? ItemStack.EMPTY : Stacks1122.toModern(out).copy();
            } catch (RuntimeException | LinkageError e) {
                failed(name, e);
                return ItemStack.EMPTY;
            }
        }

        /** The recipe's own answer ({@code IRecipe.canFit}): the recipe book shows a 3x3 recipe in the 2x2 grid only when it fits. */
        @Override
        public boolean canCraftInDimensions(int width, int height) {
            IRecipe r = legacy(name);
            if (r == null) return true;
            try {
                return r.canFit(width, height);
            } catch (RuntimeException | LinkageError e) {
                failed(name, e);
                return true;
            }
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return CUSTOM.get();
        }
    }

    private static final class CustomSerializer implements RecipeSerializer<Custom> {
        private static final MapCodec<Custom> CODEC = Codec.STRING.fieldOf("legacy").xmap(Custom::new, r -> r.name);
        private static final StreamCodec<RegistryFriendlyByteBuf, Custom> STREAM = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, r -> r.name, Custom::new);

        @Override
        public MapCodec<Custom> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, Custom> streamCodec() {
            return STREAM;
        }
    }

    static final class ShapedSerializer implements RecipeSerializer<Shaped> {
        private static final MapCodec<Shaped> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                org.kylebeep.legacyconnector.core.recipe.WholeShape.MAP_CODEC.forGetter(r -> r.pattern),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(r -> r.base),
                com.mojang.serialization.Codec.STRING.fieldOf("legacy").forGetter(r -> r.name)).apply(i, Shaped::new));
        private static final StreamCodec<RegistryFriendlyByteBuf, Shaped> STREAM = StreamCodec.composite(
                ShapedRecipePattern.STREAM_CODEC, r -> r.pattern, ItemStack.STREAM_CODEC, r -> r.base, ByteBufCodecs.STRING_UTF8, r -> r.name,
                Shaped::new);

        @Override
        public MapCodec<Shaped> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, Shaped> streamCodec() {
            return STREAM;
        }
    }

    private static final class ShapelessSerializer implements RecipeSerializer<Shapeless> {
        private static final MapCodec<Shapeless> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Ingredient.CODEC_NONEMPTY.listOf().fieldOf("ingredients").forGetter(r -> (List<Ingredient>) r.getIngredients()),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(r -> r.base),
                com.mojang.serialization.Codec.STRING.fieldOf("legacy").forGetter(r -> r.name)).apply(i, Shapeless::new));
        private static final StreamCodec<RegistryFriendlyByteBuf, Shapeless> STREAM = StreamCodec.composite(
                Ingredient.CONTENTS_STREAM_CODEC.apply(ByteBufCodecs.list()), r -> (List<Ingredient>) r.getIngredients(),
                ItemStack.STREAM_CODEC, r -> r.base, ByteBufCodecs.STRING_UTF8, r -> r.name, Shapeless::new);

        @Override
        public MapCodec<Shapeless> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, Shapeless> streamCodec() {
            return STREAM;
        }
    }

    /** Asks the ingredient in a slot of the legacy recipe {@code legacy}, whose class is a mod's own; shows {@code stacks}. */
    public record OwnIngredient(String legacy, int slot, int part, List<ItemStack> stacks) implements ICustomIngredient {
        public static final MapCodec<OwnIngredient> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.STRING.fieldOf("legacy").forGetter(OwnIngredient::legacy),
                Codec.INT.fieldOf("slot").forGetter(OwnIngredient::slot),
                Codec.INT.optionalFieldOf("part", -1).forGetter(OwnIngredient::part),
                Codec.list(ItemStack.STRICT_CODEC).fieldOf("stacks").forGetter(OwnIngredient::stacks)).apply(i, OwnIngredient::new));

        private legacyconnector.v1_12_2.net.minecraft.item.crafting.Ingredient own() {
            IRecipe r = LegacyRecipes1122.legacy(legacy);
            var slots = r instanceof org.kylebeep.legacyconnector.v1_12_2.bridge.ListedGrid1122 s ? s.mcc$items() : null;
            var all = slots == null || slot < 0 || slot >= slots.size() ? null : slots.get(slot);
            if (part < 0) return all;
            return all instanceof legacyconnector.v1_12_2.net.minecraftforge.common.crafting.CompoundIngredient c
                    ? c.getChildren().stream().skip(part).findFirst().orElse(null) : null;
        }

        @Override
        public boolean test(ItemStack stack) {
            var own = own();
            if (own == null) return false;
            try {
                if (own.apply(Stacks1122.fromModern(stack))) return true;
                // an item an addon's group lets stand in for another, as in matches
                if (!stack.isEmpty() && org.kylebeep.legacyconnector.api.internal.RecipeRewrites.anyGroup()) {
                    for (var other : org.kylebeep.legacyconnector.api.internal.RecipeRewrites.sameAs(stack.getItem())) {
                        if (own.apply(Stacks1122.fromModern(stack.transmuteCopy(other, stack.getCount())))) return true;
                    }
                }
            } catch (RuntimeException | LinkageError e) {
                failed(legacy, e);
            }
            return false;
        }

        @Override
        public Stream<ItemStack> getItems() {
            return stacks.stream();
        }

        @Override
        public boolean isSimple() {
            return false;
        }

        @Override
        public IngredientType<?> getType() {
            return OWN.get();
        }
    }

    /** Matches by item, as a 1.12 stack ingredient did (NBT ignored); shows the registered stacks with their NBT. */
    public record ShownStacks(List<ItemStack> stacks) implements ICustomIngredient {
        static final MapCodec<ShownStacks> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.list(ItemStack.STRICT_CODEC).fieldOf("stacks").forGetter(ShownStacks::stacks)).apply(i, ShownStacks::new));

        public static Ingredient of(List<ItemStack> stacks) {
            return new ShownStacks(new ArrayList<>(stacks)).toVanilla();
        }

        @Override
        public boolean test(ItemStack stack) {
            for (ItemStack s : stacks) {
                if (stack.is(s.getItem())) return true;
            }
            return false;
        }

        @Override
        public Stream<ItemStack> getItems() {
            return stacks.stream();
        }

        @Override
        public boolean isSimple() {
            return true;
        }

        @Override
        public IngredientType<?> getType() {
            return SHOWN.get();
        }
    }
}
