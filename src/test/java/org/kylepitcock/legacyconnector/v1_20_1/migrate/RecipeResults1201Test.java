package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.junit.jupiter.api.Test;

/** A legacy getRecipeFor handler reads and sets Optional<Recipe>; the caller gets Optional<RecipeHolder>. */
class RecipeResults1201Test {
    @org.junit.jupiter.api.BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static Recipe<?> recipe() {
        return (Recipe<?>) Proxy.newProxyInstance(Recipe.class.getClassLoader(), new Class<?>[] {Recipe.class}, (p, m, a) -> switch (m.getName()) {
            case "hashCode" -> System.identityHashCode(p);
            case "equals" -> p == a[0];
            case "toString" -> "recipe";
            default -> null;
        });
    }

    @Test
    void holdersAndRecipesConvert() {
        Recipe<?> r = recipe();
        RecipeHolder<?> h = new RecipeHolder<>(ResourceLocation.fromNamespaceAndPath("mod", "r"), r);
        assertEquals(Optional.of(r), RecipeResults1201.recipeOptional(Optional.of(h)));
        assertEquals(Optional.empty(), RecipeResults1201.recipeOptional(Optional.empty()));
        Optional<RecipeHolder<?>> original = Optional.of(h);
        assertSame(original, RecipeResults1201.holderOptional(Optional.of(r), original));
        Recipe<?> other = recipe();
        Object chosen = RecipeResults1201.holderOptional(Optional.of(other), original);
        assertTrue(chosen instanceof Optional<?> o && o.get() instanceof RecipeHolder<?> rh && rh.value() == other);
        assertEquals(Optional.empty(), RecipeResults1201.holderOptional(Optional.empty(), original));
    }
}
