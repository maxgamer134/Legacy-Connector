package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The vanilla cooking form a mod's serializer inherited (written for its own fromNetwork) has the category only from 1.19.3 on: 1.16.5-1.19.2
 * subclasses read group, ingredient, result, experience, time (pack client run 35).
 */
class CookingNetworkCategoryTest {
    @Test
    void olderSourcesHaveNoCategory() {
        for (String v : new String[] {"1.16.5", "1.17.1", "1.18.2", "1.19", "1.19.2"}) assertFalse(RecipeCompat.cookingWithCategory(v), v);
    }

    @Test
    void newerSourcesAndUnknownHaveIt() {
        for (String v : new String[] {"1.19.3", "1.19.4", "1.20.1", "", "odd"}) assertTrue(RecipeCompat.cookingWithCategory(v), v);
        assertTrue(RecipeCompat.cookingWithCategory((String) null));
    }
}
