package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import mezz.jei.api.recipe.IRecipeLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A 1.20.1 plugin streaming a vanilla JEI type casts each element to the recipe: holders are answered as their recipes, anything else as is. */
class JeiLookupStream1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        if (net.neoforged.fml.loading.LoadingModList.get() == null)
            net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void holdersOfTheLookupAreAnsweredAsTheirRecipes() {
        Object recipe = Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {net.minecraft.world.item.crafting.CraftingRecipe.class}, (p, m, a) -> null);
        @SuppressWarnings({"rawtypes", "unchecked"})
        RecipeHolder<?> holder = new RecipeHolder(Identifier.fromNamespaceAndPath("test", "r"),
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
