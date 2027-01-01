package org.kylebeep.legacyconnector.vb1_7_3;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.vb1_7_3.net.minecraft.inventory.CraftingInventory;
import legacyconnector.vb1_7_3.net.minecraft.recipe.CraftingRecipe;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.kylebeep.legacyconnector.core.recipe.GridPlace;

/** A Beta mod's own {@code IRecipe} class at the game's crafting tables: the original's {@code matches} and {@code craft} decide. */
public final class CustomRecipeB173 extends CustomRecipe {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/b1.7.3");
    public static final DeferredRegister<RecipeSerializer<?>> REGISTER = DeferredRegister.create(Registries.RECIPE_SERIALIZER, "legacyconnector");
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<CustomRecipeB173>> SERIALIZER = REGISTER.register("beta_recipe", () -> new RecipeSerializer<>() {
        private static final MapCodec<CustomRecipeB173> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.INT.fieldOf("index").forGetter(r -> r.index)).apply(i, CustomRecipeB173::new));
        private static final StreamCodec<RegistryFriendlyByteBuf, CustomRecipeB173> STREAM = StreamCodec.composite(ByteBufCodecs.VAR_INT, r -> r.index, CustomRecipeB173::new);

        @Override
        public MapCodec<CustomRecipeB173> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, CustomRecipeB173> streamCodec() {
            return STREAM;
        }
    });

    /** The recipe objects by index; never shrinks, so an index in a pack stays valid. */
    private static final List<CraftingRecipe> RECIPES = new ArrayList<>();

    private final int index;
    private boolean failed;

    CustomRecipeB173(int index) {
        super(CraftingBookCategory.MISC);
        this.index = index;
    }

    static synchronized int indexOf(CraftingRecipe recipe) {
        for (int i = 0; i < RECIPES.size(); i++) if (RECIPES.get(i) == recipe) return i;
        RECIPES.add(recipe);
        return RECIPES.size() - 1;
    }

    private static synchronized CraftingRecipe recipe(int index) {
        return index >= 0 && index < RECIPES.size() ? RECIPES.get(index) : null;
    }

    /** The grid Beta's recipes read, or null when it is larger than Beta's or a stack has no Beta counterpart. */
    static CraftingInventory grid(CraftingInput input) {
        int width = GridPlace.width(input), height = GridPlace.height(input), left = GridPlace.left(input), top = GridPlace.top(input);
        if (width > 3 || height > 3) {
            if (input.width() > 3 || input.height() > 3) return null;
            width = height = 3; // a larger grid of today: the shape in the upper left
            left = top = 0;
        }
        var grid = new CraftingInventory(null, width, height);
        for (int y = 0; y < input.height(); y++) {
            for (int x = 0; x < input.width(); x++) {
                ItemStack modern = input.getItem(x, y);
                if (modern.isEmpty()) continue;
                var legacy = StacksB173.toLegacy(modern);
                if (legacy == null) return null;
                grid.stacks[left + x + (top + y) * width] = legacy;
            }
        }
        return grid;
    }

    private void failed(Throwable e) {
        if (!failed) LOG.warn("The crafting recipe {} of a b1.7.3 mod failed", recipe(index), e);
        failed = true;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        CraftingRecipe recipe = recipe(index);
        var grid = recipe == null || input.isEmpty() ? null : grid(input);
        if (grid == null) return false;
        try {
            return recipe.matches(grid);
        } catch (RuntimeException | LinkageError e) {
            failed(e);
            return false;
        }
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        CraftingRecipe recipe = recipe(index);
        var grid = recipe == null ? null : grid(input);
        if (grid == null) return ItemStack.EMPTY;
        try {
            return StacksB173.toModern(recipe.craft(grid));
        } catch (RuntimeException | LinkageError e) {
            failed(e);
            return ItemStack.EMPTY;
        }
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        CraftingRecipe recipe = recipe(index);
        try {
            return recipe != null && width * height >= recipe.getSize();
        } catch (RuntimeException | LinkageError e) {
            return true;
        }
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER.get();
    }
}
