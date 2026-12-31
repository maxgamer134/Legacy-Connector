package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonObject;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import com.simibubi.create.content.processing.recipe.ProcessingRecipeParams;
import com.simibubi.create.content.processing.recipe.StandardProcessingRecipe;
import com.simibubi.create.foundation.recipe.IRecipeTypeInfo;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeInput;

/**
 * Create's {@code ProcessingRecipe} of 1.20.1 (the base class of an addon's own machine recipes), as the layer's stand-in on Create 6 for 1.21.1: a
 * {@link StandardProcessingRecipe} with the 1.20.1 constructor and the parameterless {@code rollResults()} the addons override or call. A translated
 * recipe class that extends {@code ProcessingRecipe} extends this instead ({@code Mc1201Migration.swapProcessingRecipeSuper}); the other 1.20.1 types of
 * the family are renamed to their Create 6 counterparts ({@code lib-classes.tsv}).
 */
public abstract class LegacyProcessingRecipe<T extends RecipeInput> extends StandardProcessingRecipe<T> {
    /** The recipe's id (Create 6 keeps none): the one the params were made with, else that of the file being read. Subclasses read the field. */
    protected ResourceLocation id;

    public LegacyProcessingRecipe(IRecipeTypeInfo typeInfo, ProcessingRecipeParams params) {
        super(typeInfo, params);
        ResourceLocation given = params instanceof LegacyProcessingRecipeParams own ? own.id : null;
        id = given != null ? given : RecipeCompat.idForSerializer();
    }

    public ResourceLocation getId() {
        return id;
    }

    void legacyconnector$setId(ResourceLocation read) {
        if (read != null) id = read;
    }

    /** What a recipe class reads and writes beside the standard fields; called by {@link LegacyProcessingRecipeSerializer}. */
    public void readAdditional(JsonObject json) {
    }

    public void readAdditional(FriendlyByteBuf buffer) {
    }

    public void writeAdditional(JsonObject json) {
    }

    public void writeAdditional(FriendlyByteBuf buffer) {
    }

    /** 1.20.1's roll of a list of outputs without a random. */
    public List<ItemStack> rollResults(List<ProcessingOutput> outputs) {
        return super.rollResults(outputs, RandomSource.create());
    }

    /** 1.20.1 rolled with a random of its own; an addon overriding this one is the one Create 6 reaches through the {@code RandomSource} variant. */
    public List<ItemStack> rollResults() {
        return super.rollResults(RandomSource.create());
    }

    @Override
    public List<ItemStack> rollResults(RandomSource random) {
        return rollResults();
    }
}
