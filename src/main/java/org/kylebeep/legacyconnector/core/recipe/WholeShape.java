package org.kylebeep.legacyconnector.core.recipe;

import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipePattern;

/**
 * A shape with its empty outer rows and columns. 1.21.1 cuts them off when it reads a shape, as its own recipes lie anywhere in the grid. An old recipe with
 * rules of its own compares the whole shape: cut, a recipe viewer draws it in the upper left corner and its "+" puts the items where the recipe refuses them.
 */
public final class WholeShape {
    /** {@link ShapedRecipePattern#MAP_CODEC} without the cut; the same JSON. */
    public static final MapCodec<ShapedRecipePattern> MAP_CODEC = MapCodec.of(ShapedRecipePattern.MAP_CODEC,
            ShapedRecipePattern.Data.MAP_CODEC.flatMap(WholeShape::read));

    private WholeShape() {}

    private static DataResult<ShapedRecipePattern> read(ShapedRecipePattern.Data data) {
        ShapedRecipePattern cut;
        try {
            cut = ShapedRecipePattern.of(data.key(), data.pattern()); // the game's own checks: every symbol known, none unused
        } catch (IllegalStateException e) {
            return DataResult.error(e::getMessage);
        }
        int width = data.pattern().getFirst().length(), height = data.pattern().size();
        if (cut.width() == width && cut.height() == height || cut.width() == 0 || cut.height() == 0) return DataResult.success(cut);
        NonNullList<Ingredient> all = NonNullList.withSize(width * height, Ingredient.EMPTY);
        for (int i = 0; i < all.size(); i++) {
            char symbol = data.pattern().get(i / width).charAt(i % width);
            if (symbol != ' ') all.set(i, data.key().get(symbol));
        }
        return DataResult.success(new ShapedRecipePattern(width, height, all, Optional.of(data)));
    }
}
