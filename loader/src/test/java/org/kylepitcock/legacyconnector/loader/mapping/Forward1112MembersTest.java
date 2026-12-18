package org.kylepitcock.legacyconnector.loader.mapping;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;
import org.kylepitcock.legacyconnector.loader.LegacyVersion;

/** The 1.11.2 member table: read through the 1.11.2 tables (ForwardCalls is given them for a 1.11.2 jar), field reads 1.12 retyped become shim getters. */
class Forward1112MembersTest {
    @Test
    void theShapedRecipeArrayReadBecomesTheShimsView() {
        String[] rule = ForwardMembers.forVersion(LegacyVersion.V1_11_2).fieldCallRules().get("net/minecraft/item/crafting/ShapedRecipes.recipeItems");
        assertNotNull(rule);
        assertEquals("[Lnet/minecraft/item/ItemStack;", rule[3]);
        assertEquals("mcc$recipeItems1112", rule[5]);
    }

    @Test
    void theTypedEnchantedBookConstantReadsTheLayersTypedCopy() {
        String[] rule = ForwardMembers.forVersion(LegacyVersion.V1_11_2).fieldCallRules().get("net/minecraft/init/Items.ENCHANTED_BOOK");
        assertNotNull(rule);
        assertEquals("sfield", rule[4]);
        assertEquals("org/kylepitcock/legacyconnector/v1_11_2/bridge/Items1112", rule[5]);
    }
}
