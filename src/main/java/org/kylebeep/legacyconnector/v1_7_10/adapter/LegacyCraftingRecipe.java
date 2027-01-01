package org.kylebeep.legacyconnector.v1_7_10.adapter;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.concurrent.atomic.AtomicInteger;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.IRecipe;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.kylebeep.legacyconnector.core.recipe.GridPlace;
import org.kylebeep.legacyconnector.v1_7_10.bridge.RecipeBridge;

/**
 * A crafting recipe that is a custom legacy {@link IRecipe} (IC2's AdvRecipe, AE2's recipes, Blood Orb recipes, ...): the
 * data pack only names it by index, matching and the result come from the legacy object, which sees a view of the grid.
 */
public final class LegacyCraftingRecipe implements CraftingRecipe {
    public static final DeferredRegister<RecipeSerializer<?>> REGISTER = DeferredRegister.create(Registries.RECIPE_SERIALIZER, "legacyconnector");
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<LegacyCraftingRecipe>> SERIALIZER = REGISTER.register("legacy_recipe", Serializer::new);
    static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<ArmorDye1710>> ARMOR_DYE = REGISTER.register("armor_dye_1710",
            () -> new net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer<>(ArmorDye1710::new));
    private static final AtomicInteger FAILURES = new AtomicInteger();

    private final int index;
    private volatile NonNullList<net.minecraft.world.item.crafting.Ingredient> ingredients;

    public LegacyCraftingRecipe(int index) {
        this.index = index;
    }

    private IRecipe legacy() {
        return RecipeBridge.custom(index);
    }

    private record View(CraftingInput input, NonNullList<ItemStack> items, InventoryCrafting inventory) {}

    private static final org.kylebeep.legacyconnector.core.WorldLocal<View> LAST_VIEW = new org.kylebeep.legacyconnector.core.WorldLocal<>(null, true);

    /**
     * The grid view for an input. The game tests every crafting recipe against the same input, so the last view of this thread is reused
     * for that input, as long as every slot still holds the input's own stack (a view has no state besides its slots; a recipe that put
     * something else in one gets a fresh view after it). The input is trimmed to its filled rows and columns; 1.7.10 handed over the whole grid, and
     * recipes that ask its size (4 or 9 slots) or read fixed slots matched nothing smaller (#665): the view is that grid, the input at its place in it ({@link GridPlace}).
     */
    static InventoryCrafting view(CraftingInput input) {
        long generation = LAST_VIEW.generation();
        View last = LAST_VIEW.get();
        int width = GridPlace.width(input), size = width * GridPlace.height(input);
        if (last != null && last.input() == input && last.items().size() == size) {
            boolean same = true;
            for (int i = 0; i < size && same; i++) same = last.items().get(i) == inputItem(input, width, i);
            if (same) return last.inventory();
        }
        NonNullList<ItemStack> items = gridItems(input);
        InventoryCrafting inventory = newView(input, items);
        LAST_VIEW.setIfCurrent(generation, new View(input, items, inventory));
        return inventory;
    }

    /** What slot {@code i} of a view {@code width} wide holds of the input. */
    private static ItemStack inputItem(CraftingInput input, int width, int i) {
        int x = i % width - GridPlace.left(input), y = i / width - GridPlace.top(input);
        return x >= 0 && y >= 0 && x < input.width() && y < input.height() ? input.getItem(x, y) : ItemStack.EMPTY;
    }

    /** The slots of the view: the input at its place in the grid. */
    static NonNullList<ItemStack> gridItems(CraftingInput input) {
        int width = GridPlace.width(input);
        NonNullList<ItemStack> items = NonNullList.withSize(width * GridPlace.height(input), ItemStack.EMPTY);
        for (int i = 0; i < items.size(); i++) items.set(i, inputItem(input, width, i));
        return items;
    }

    private static InventoryCrafting newView(CraftingInput input, NonNullList<ItemStack> items) {
        var menu = new AbstractContainerMenu(null, 0) {
            @Override
            public ItemStack quickMoveStack(Player player, int slot) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(Player player) {
                return true;
            }
        };
        return new InventoryCrafting(new TransientCraftingContainer(menu, GridPlace.width(input), GridPlace.height(input), items));
    }

    /**
     * Whether the recipe of the old list that the recipe {@code id} was made from takes the grid: with the input where it lies, or, when nobody knows where that
     * is, at any place it can have had in a table. Null when there is none to ask: of another origin, or changed by a data pack.
     */
    public static Boolean oldTakes(net.minecraft.resources.ResourceLocation id, CraftingInput input, Level level) {
        if (!(RecipeBridge.sourceOf(id) instanceof IRecipe r) || RecipeBridge.replacementOf(r) != null) return null;
        try {
            World world = World.mcc$wrap(level);
            if (GridPlace.known(input)) return r.matches(view(input), world);
            int width = GridPlace.width(input), height = GridPlace.height(input);
            for (int top = 0; top <= height - input.height(); top++) {
                for (int left = 0; left <= width - input.width(); left++) {
                    NonNullList<ItemStack> items = NonNullList.withSize(width * height, ItemStack.EMPTY);
                    for (int i = 0; i < input.size(); i++) items.set(left + i % input.width() + (top + i / input.width()) * width, input.getItem(i));
                    if (r.matches(newView(input, items), world)) return true;
                }
            }
            return false;
        } catch (RuntimeException | LinkageError e) {
            failed(e);
            return null;
        }
    }

    static void failed(Throwable e) {
        if (FAILURES.incrementAndGet() <= 5) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Recipes").warn("A custom legacy recipe failed: {}", e.toString());
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        IRecipe r = legacy();
        if (r == null) return false;
        // 1.7.10's CraftingManager never asked recipes about an empty grid, and some (Fisk's empty-gun and pizza box recipes) answer true for one
        if (input.isEmpty()) return false;
        try {
            return r.matches(view(input), World.mcc$wrap(level));
        } catch (RuntimeException | LinkageError e) {
            failed(e);
            return false;
        }
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        IRecipe r = legacy();
        if (r == null) return ItemStack.EMPTY;
        try {
            var out = r.getCraftingResult(view(input));
            return out == null ? ItemStack.EMPTY : legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(out);
        } catch (RuntimeException | LinkageError e) {
            failed(e);
            return ItemStack.EMPTY;
        }
    }

    /** The container items, plus what a recipe that declares more leaves ({@link LegacyRecipeRemainder}). */
    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> left = CraftingRecipe.super.getRemainingItems(input);
        if (!(legacy() instanceof LegacyRecipeRemainder r)) return left;
        try {
            var extra = r.mcc$remainingItems(view(input));
            if (extra == null) return left;
            int width = GridPlace.width(input), first = GridPlace.top(input) * width + GridPlace.left(input);
            for (int i = 0; i < left.size(); i++) {
                int slot = first + i / input.width() * width + i % input.width(); // the view's slot of this input slot
                if (slot >= extra.length || extra[slot] == null) continue;
                ItemStack modern = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(extra[slot]);
                if (!modern.isEmpty()) left.set(i, modern.copy());
            }
        } catch (RuntimeException | LinkageError e) {
            failed(e);
        }
        return left;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        IRecipe r = legacy();
        try {
            var out = r == null ? null : r.getRecipeOutput();
            return out == null ? ItemStack.EMPTY : legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(out);
        } catch (RuntimeException | LinkageError e) {
            failed(e);
            return ItemStack.EMPTY;
        }
    }

    /**
     * What the legacy recipe takes ({@link LegacyRecipeInputs}), for what reads a recipe's ingredients: recipe scripts' input filters
     * ({@code remove({input: ...})}), recipe viewers. Matching stays the legacy recipe's.
     */
    @Override
    public NonNullList<net.minecraft.world.item.crafting.Ingredient> getIngredients() {
        NonNullList<net.minecraft.world.item.crafting.Ingredient> list = ingredients;
        if (list == null) ingredients = list = LegacyRecipeInputs.of(legacy());
        return list;
    }

    @Override
    public boolean isSpecial() {
        return true; // the legacy code matches it, so the recipe book cannot place it: keep it out of the book
    }

    @Override
    public CraftingBookCategory category() {
        return CraftingBookCategory.MISC;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER.get();
    }

    private static final class Serializer implements RecipeSerializer<LegacyCraftingRecipe> {
        private static final MapCodec<LegacyCraftingRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.INT.fieldOf("index").forGetter(r -> r.index)).apply(i, LegacyCraftingRecipe::new));
        private static final StreamCodec<RegistryFriendlyByteBuf, LegacyCraftingRecipe> STREAM = StreamCodec.composite(ByteBufCodecs.VAR_INT, r -> r.index,
                LegacyCraftingRecipe::new);

        @Override
        public MapCodec<LegacyCraftingRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, LegacyCraftingRecipe> streamCodec() {
            return STREAM;
        }
    }
}
