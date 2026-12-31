package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.FurnaceRecipes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The furnace slot asks with the smelted result: its item's own experience, else that of the recipe that makes it. */
class SmeltingExperience1710Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static final class Rich extends Item {
        @Override
        public float getSmeltingExperience(ItemStack stack) {
            return 2.5F;
        }
    }

    @Test
    void lateResultsCannotReachTheNextManagersCache() throws Exception {
        var owner = FurnaceRecipes.class.getDeclaredField("mcc$cacheOwner");
        var results = FurnaceRecipes.class.getDeclaredField("MCC$MODERN");
        owner.setAccessible(true);
        results.setAccessible(true);
        for (Runnable reset : java.util.List.<Runnable>of(org.kylebeep.legacyconnector.core.WorldStateReset::clientLoggedOut,
                org.kylebeep.legacyconnector.core.WorldStateReset::serverStopped)) {
            owner.set(null, new Object());
            @SuppressWarnings("unchecked")
            var old = (java.util.Map<net.minecraft.world.item.Item, net.minecraft.world.item.ItemStack>) results.get(null);
            reset.run();
            old.put(net.minecraft.world.item.Items.STICK, net.minecraft.world.item.ItemStack.EMPTY);
            org.junit.jupiter.api.Assertions.assertNull(owner.get(null));
            org.junit.jupiter.api.Assertions.assertTrue(((java.util.Map<?, ?>) results.get(null)).isEmpty());
        }
    }

    @Test
    void theItemsOwnAnswerComesFirst() {
        ItemStack rich = new ItemStack(new Rich(), 1, 0);
        assertEquals(2.5F, FurnaceRecipes.smelting().getSmeltingExperience(rich));
        assertEquals(2.5F, FurnaceRecipes.mcc$experience(rich, 0.1F));
        assertEquals(0.1F, FurnaceRecipes.mcc$experience(new ItemStack(Items.iron_ingot, 1, 0), 0.1F));
    }

    @Test
    void aResultIsWorthWhatItsRecipeGives() {
        assertEquals(0.7F, FurnaceRecipes.smelting().getSmeltingExperience(new ItemStack(Items.iron_ingot, 1, 0)));
        assertEquals(0.0F, FurnaceRecipes.smelting().getSmeltingExperience(new ItemStack(Items.stick, 1, 0)));
    }
}
