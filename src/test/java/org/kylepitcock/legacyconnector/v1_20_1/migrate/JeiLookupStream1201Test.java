package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import mezz.jei.api.recipe.IRecipeLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.junit.jupiter.api.Test;

/** A 1.20.1 plugin streaming a vanilla JEI type casts each element to the recipe: holders are answered as their recipes, anything else as is. */
class JeiLookupStream1201Test {

    @Test
    void holdersOfTheLookupAreAnsweredAsTheirRecipes() {
        Object recipe = Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {net.minecraft.world.item.crafting.CraftingRecipe.class}, (p, m, a) -> null);
        @SuppressWarnings({"rawtypes", "unchecked"})
        RecipeHolder<?> holder = new RecipeHolder(ResourceLocation.fromNamespaceAndPath("test", "r"),
                (net.minecraft.world.item.crafting.Recipe) recipe);
        Object other = "a modded recipe object";
        IRecipeLookup<?> lookup = (IRecipeLookup<?>) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {IRecipeLookup.class},
                (p, m, a) -> m.getName().equals("get") ? Stream.of(holder, other) : p);

        List<?> out = JeiCompat.lookupStream(lookup).collect(Collectors.toList());

        assertEquals(2, out.size());
        assertSame(recipe, out.get(0));
        assertSame(other, out.get(1));
    }
}
