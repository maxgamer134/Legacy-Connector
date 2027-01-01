package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Proxy;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** An entry of the game's own recipe collections as a mod for 1.20.1 or older casts it: the recipe, which still knows its id. */
class ListedRecipe1201Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    @Test
    void aHolderAnswersItsRecipeWithTheId() {
        Recipe<?> recipe = (Recipe<?>) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {Recipe.class}, (self, m, args) -> switch (m.getName()) {
            case "hashCode" -> System.identityHashCode(self);
            case "equals" -> self == args[0];
            case "toString" -> "recipe";
            default -> null;
        });
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("test", "listed");
        assertSame(recipe, RecipeCompat.listed(new RecipeHolder<>(id, recipe)));
        assertEquals(id, RecipeCompat.getId(recipe));
        assertSame(recipe, RecipeCompat.listed(recipe));
        assertEquals("other", RecipeCompat.listed("other"));
        assertNull(RecipeCompat.listed(null));
    }
}
