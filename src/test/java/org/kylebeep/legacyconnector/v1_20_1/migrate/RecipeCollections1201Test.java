package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** #728: a mod's recipe screen marks its own recipes in the recipe book's sets, which hold holders in 1.21.1; the view converts both ways. */
@SuppressWarnings({"rawtypes", "unchecked"})
class RecipeCollections1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        }
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static Recipe recipe(String name) {
        return (Recipe) java.lang.reflect.Proxy.newProxyInstance(Recipe.class.getClassLoader(), new Class<?>[] {Recipe.class}, (self, method, args) -> switch (method.getName()) {
            case "equals" -> self == args[0];
            case "hashCode" -> System.identityHashCode(self);
            case "toString" -> name;
            default -> null;
        });
    }

    private static RecipeHolder holder(String id, Recipe recipe) {
        return new RecipeHolder(Identifier.fromNamespaceAndPath("test", id), recipe);
    }

    @Test
    void aRecipeAddedToTheViewIsTheCollectionsHolderInTheRealSet() {
        Recipe a = recipe("a"), b = recipe("b");
        RecipeHolder ha = holder("a", a), hb = holder("b", b);
        Set real = new HashSet();
        Set view = new RecipeCollections1201.RecipeSetView(real, List.of(ha, hb));
        assertTrue(view.add(a));
        assertFalse(view.add(a));
        assertSame(ha, real.iterator().next());
        assertTrue(view.contains(a));
        assertFalse(view.contains(b));
        assertSame(a, view.iterator().next());
        real.add(hb);
        assertEquals(2, view.size(), "the view is live");
        assertTrue(view.remove(a));
        assertEquals(Set.of(hb), real);
    }

    @Test
    void handlersReadRecipesFromTheHoldersOfTheRecipeBook() {
        Recipe a = recipe("a"), b = recipe("b");
        List out = (List) RecipeCollections1201.recipesOf(List.of(holder("a", a), b));
        assertSame(a, out.get(0));
        assertSame(b, out.get(1), "a list that holds recipes already passes unchanged");
        out.add(a);   // the caller's own list
        assertEquals(3, out.size());
    }
}
