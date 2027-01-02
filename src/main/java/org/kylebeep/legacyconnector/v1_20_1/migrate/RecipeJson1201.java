package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import java.util.Optional;
import java.util.function.UnaryOperator;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.conditions.WithConditions;

/**
 * Stand-in of 1.20.1's {@code RecipeManager.fromJson} (1.21.1 reads recipes with a codec). A legacy mixin of that method moves here (C row of
 * mixin-targets.tsv); the layer then asks it for every recipe file read, with the recipe already decoded. Hooks that change what comes back or the
 * recipe itself work; a hook that changes the JSON before it is read has no effect. Forge's method with three parameters is the one that read the files;
 * the game's own with two (what a Fabric mod hooks: there it read the files) is asked after it. The three-parameter one is declared first: a selector
 * with the name alone takes the first.
 */
public final class RecipeJson1201 {
    private static final ThreadLocal<Recipe<?>> READ = new ThreadLocal<>();

    private RecipeJson1201() {}

    public static Recipe<?> fromJson(ResourceLocation id, JsonObject json, ICondition.IContext context) {
        return READ.get();
    }

    public static Recipe<?> fromJson(ResourceLocation id, JsonObject json) {
        return READ.get();
    }

    /** Wraps the result of {@code Recipe.CONDITIONAL_CODEC.parse} in {@code RecipeManager.apply}. */
    public static DataResult<?> hooked(ResourceLocation id, Object json, DataResult<?> result) {
        if (!MixedIn1201.any(RecipeJson1201.class) || !(json instanceof JsonElement element) || !element.isJsonObject()) return result;
        // a hook asks the recipe for its id (The Midnight looks for minecraft:chest), which 1.21.1's recipes do not carry: this file's
        return RecipeCompat.parsingRecipe(id, () -> answered(result, recipe -> {
            READ.set(recipe);
            try {
                Recipe<?> three = fromJson(id, element.getAsJsonObject(), ICondition.IContext.EMPTY);
                if (three == null) return null;
                READ.set(three);
                return fromJson(id, element.getAsJsonObject());
            } finally {
                READ.remove();
            }
        }));
    }

    /** The result with what the hook answers for its recipe. Null drops the recipe, as in 1.20.1; the game takes an empty result for one left out. */
    @SuppressWarnings("unchecked")
    static DataResult<?> answered(DataResult<?> result, UnaryOperator<Recipe<?>> hook) {
        return result.map(o -> !(o instanceof Optional<?> found) ? o : found.flatMap(w -> {
            WithConditions<Object> with = (WithConditions<Object>) w;
            Recipe<?> recipe = hook.apply((Recipe<?>) with.carrier());
            return recipe == null ? Optional.empty() : Optional.of(new WithConditions<>(with.conditions(), (Object) recipe));
        }));
    }
}
