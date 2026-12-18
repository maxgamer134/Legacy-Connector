package org.kylepitcock.legacyconnector.v1_12_2.adapter;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe;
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
import org.kylepitcock.legacyconnector.v1_12_2.bridge.Registries1122;
import org.kylepitcock.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylepitcock.legacyconnector.v1_12_2.bridge.WorldBridge1122;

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
    private static final DeferredHolder<IngredientType<?>, IngredientType<ShownStacks>> SHOWN = INGREDIENTS.register("legacy_stacks",
            () -> new IngredientType<>(ShownStacks.CODEC));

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

    /** A recipe class of the mod's own (neither shaped nor shapeless): matching, result and leftovers are all the legacy object's. */
    public static String customType() {
        return "legacyconnector:legacy_custom_1122";
    }

    /** Whether a mod class between the recipe's class and the layer's own declares matching or result logic. */
    public static boolean overridesLogic(IRecipe recipe) {
        for (Class<?> c = recipe.getClass(); c != null && !c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
            try {
                for (var m : c.getDeclaredMethods()) {
                    if (m.isBridge() || java.lang.reflect.Modifier.isStatic(m.getModifiers())) continue;
                    if (m.getName().equals("getCraftingResult") && m.getParameterCount() == 1
                            || m.getName().equals("matches") && m.getParameterCount() == 2) return true;
                }
            } catch (LinkageError e) {
                return false;
            }
        }
        return false;
    }

    /**
     * The registry by name: a crafting grid asks every delegating recipe, so a scan of the registry per question is too slow. Kept as text: 1.12
     * names may hold characters a 1.21 ResourceLocation rejects (a track mod's {@code mod:spike#1$1}).
     */
    private static final java.util.Map<String, IRecipe> BY_NAME = new java.util.concurrent.ConcurrentHashMap<>();

    private static IRecipe legacy(String id) {
        IRecipe known = BY_NAME.get(id);
        if (known != null && Registries1122.RECIPES.containsValue(known)) return known;
        BY_NAME.clear();
        for (var e : Registries1122.RECIPES.getEntries()) {
            if (e.getKey() != null) BY_NAME.put(e.getKey().toString(), e.getValue());
        }
        return BY_NAME.get(id);
    }

    /** The grid as the legacy code expects it: a crafting table's 3x3 (or larger), the trimmed input at the given offset (upper left by default). */
    private static InventoryCrafting grid(CraftingInput input, int offsetX, int offsetY) {
        InventoryCrafting grid = new InventoryCrafting((Container) null, Math.max(3, input.width() + offsetX), Math.max(3, input.height() + offsetY));
        for (int y = 0; y < input.height(); y++) {
            for (int x = 0; x < input.width(); x++) {
                grid.setInventorySlotContents(x + offsetX + (y + offsetY) * grid.getWidth(), Stacks1122.fromModern(input.getItem(x, y)));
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

    private static int[] placement(String name) {
        int[] p = PLACED.get(name);
        return p == null ? new int[] {0, 0} : p;
    }

    private static void failed(String name, Throwable e) {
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
        if (input.isEmpty() || !org.kylepitcock.legacyconnector.api.internal.RecipeRewrites.anyGroup()) return false;
        // the grouped items of the grid, each with the members it may stand for
        List<net.minecraft.world.item.Item> grouped = new java.util.ArrayList<>();
        List<List<net.minecraft.world.item.Item>> choices = new java.util.ArrayList<>();
        for (int i = 0; i < input.size(); i++) {
            var item = input.getItem(i).getItem();
            if (input.getItem(i).isEmpty() || grouped.contains(item)) continue;
            var others = org.kylepitcock.legacyconnector.api.internal.RecipeRewrites.sameAs(item);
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
        return CraftingInput.of(input.width(), input.height(), items);
    }

    private static boolean matchesAsIs(String name, CraftingInput input, Level level) {
        IRecipe r = legacy(name);
        if (r == null || input.isEmpty()) return false;
        try {
            var world = WorldBridge1122.wrap(level);
            int gw = Math.max(3, input.width()), gh = Math.max(3, input.height());
            for (int oy = 0; oy <= gh - input.height(); oy++) {
                for (int ox = 0; ox <= gw - input.width(); ox++) {
                    InventoryCrafting grid = grid(input, ox, oy);
                    if (!r.matches(grid, world)) continue;
                    var out = r.getCraftingResult(grid);
                    if (out == null || out.isEmpty()) return false;
                    if (ox == 0 && oy == 0) PLACED.remove(name);
                    else PLACED.put(name, new int[] {ox, oy});
                    return true;
                }
            }
            return false;
        } catch (RuntimeException | LinkageError e) {
            failed(name, e);
            return false;
        }
    }

    private static ItemStack assemble(String name, CraftingInput input) {
        IRecipe r = legacy(name);
        if (r == null) return ItemStack.EMPTY;
        try {
            int[] at = placement(name);
            var out = r.getCraftingResult(grid(substitute(input, SUBSTITUTED.get(name)), at[0], at[1]));
            // an addon's result swap (LegacyRecipes.resultAs), as the displayed recipe shows it
            return out == null ? ItemStack.EMPTY : org.kylepitcock.legacyconnector.api.internal.RecipeRewrites.swapped(Stacks1122.toModern(out).copy());
        } catch (RuntimeException | LinkageError e) {
            failed(name, e);
            return ItemStack.EMPTY;
        }
    }

    private static final class Shaped extends ShapedRecipe {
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
        public RecipeSerializer<?> getSerializer() {
            return SHAPELESS.get();
        }
    }

    /** Special, so recipe books and viewers leave it to the mod's own JEI wrappers (1.12 JEI did not show unknown recipe classes either). */
    private static final class Custom extends net.minecraft.world.item.crafting.CustomRecipe {
        private final String name;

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
            IRecipe r = legacy(name);
            if (r == null) return super.getRemainingItems(input);
            try {
                int[] at = placement(name);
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
                return super.getRemainingItems(input);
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

    private static final class ShapedSerializer implements RecipeSerializer<Shaped> {
        private static final MapCodec<Shaped> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                ShapedRecipePattern.MAP_CODEC.forGetter(r -> r.pattern),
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
