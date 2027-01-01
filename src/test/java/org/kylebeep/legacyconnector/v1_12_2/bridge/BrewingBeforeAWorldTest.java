package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.init.PotionTypes;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionType;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionUtils;
import legacyconnector.v1_12_2.net.minecraftforge.common.brewing.BrewingRecipeRegistry;
import net.minecraft.world.item.alchemy.PotionBrewing;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_9_4.bridge.Redirects194;

/** While mods load there is no world and no server, and the old games had their potion mixes already: a mod that asks gets them. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class BrewingBeforeAWorldTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        Registries1122R.registerVanillaPotionTypes();
        assertNull(net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer());
    }

    private static ItemStack bottle(Item item, PotionType type) {
        return PotionUtils.addPotionToItemStack(new ItemStack(item), type);
    }

    private static void holds(Item item, PotionType type, ItemStack stack) {
        assertSame(item, stack.getItem());
        assertSame(type, PotionUtils.getPotionFromItem(stack));
    }

    @Test
    void theGamesOwnMixes() {
        holds(Items.POTIONITEM, PotionTypes.AWKWARD, BrewingRecipeRegistry.getOutput(bottle(Items.POTIONITEM, PotionTypes.WATER), new ItemStack(Items.NETHER_WART)));
        holds(Items.SPLASH_POTION, PotionTypes.AWKWARD, BrewingRecipeRegistry.getOutput(bottle(Items.POTIONITEM, PotionTypes.AWKWARD), new ItemStack(Items.GUNPOWDER)));
        assertTrue(BrewingRecipeRegistry.isValidIngredient(new ItemStack(Items.NETHER_WART)));
        assertTrue(BrewingRecipeRegistry.isValidInput(bottle(Items.POTIONITEM, PotionTypes.WATER)));
        assertFalse(BrewingRecipeRegistry.isValidIngredient(new ItemStack(Items.STICK)));
        assertTrue(BrewingRecipeRegistry.getOutput(bottle(Items.POTIONITEM, PotionTypes.AWKWARD), new ItemStack(Items.NETHER_WART)).isEmpty());
        // since 1.11 a bottle without a tag is no water bottle
        assertTrue(BrewingRecipeRegistry.getOutput(new ItemStack(Items.POTIONITEM), new ItemStack(Items.NETHER_WART)).isEmpty());
    }

    /** As a mod does it: the answer is the input of a recipe of its own, which answers at once and is in the world's table once. */
    @Test
    void aRecipeMadeFromTheAnswer() throws Exception {
        ItemStack awkward = BrewingRecipeRegistry.getOutput(bottle(Items.POTIONITEM, PotionTypes.WATER), new ItemStack(Items.NETHER_WART));
        assertFalse(awkward.isEmpty());
        assertTrue(BrewingRecipeRegistry.addRecipe(awkward, new ItemStack(Items.CLAY_BALL), new ItemStack(Items.SADDLE)));
        assertSame(Items.SADDLE, BrewingRecipeRegistry.getOutput(awkward, new ItemStack(Items.CLAY_BALL)).getItem());
        var builder = new PotionBrewing.Builder(net.minecraft.world.flag.FeatureFlags.VANILLA_SET);
        var register = Brewing1122.class.getDeclaredMethod("register", net.neoforged.neoforge.event.brewing.RegisterBrewingRecipesEvent.class);
        register.setAccessible(true);
        register.invoke(null, new net.neoforged.neoforge.event.brewing.RegisterBrewingRecipesEvent(builder, net.minecraft.core.RegistryAccess.EMPTY));
        var clay = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CLAY_BALL);
        var in = Stacks1122.toModern(awkward);
        assertEquals(1, builder.build().getRecipes().stream().filter(r -> r.getOutput(in, clay).is(net.minecraft.world.item.Items.SADDLE)).count());
    }

    @Test
    void untilTenABottleWithoutATagIsWater() {
        var untagged = new ItemStack(Items.POTIONITEM);
        assertSame(PotionTypes.WATER, Redirects194.potionOf(untagged));
        assertSame(PotionTypes.EMPTY, PotionUtils.getPotionFromItem(untagged));
        assertSame(PotionTypes.AWKWARD, Redirects194.potionOf(bottle(Items.POTIONITEM, PotionTypes.AWKWARD)));
        holds(Items.POTIONITEM, PotionTypes.AWKWARD, Redirects194.brewed(untagged, new ItemStack(Items.NETHER_WART)));
        holds(Items.SPLASH_POTION, PotionTypes.WATER, Redirects194.brewed(untagged, new ItemStack(Items.GUNPOWDER)));
        assertTrue(Redirects194.brews(untagged, new ItemStack(Items.NETHER_WART)));
        assertFalse(Redirects194.brews(untagged, new ItemStack(Items.STICK)));
        holds(Items.POTIONITEM, PotionTypes.AWKWARD, Redirects194.reaction(new ItemStack(Items.NETHER_WART), untagged));
        assertSame(untagged, Redirects194.reaction(new ItemStack(Items.STICK), untagged));
        assertTrue(Redirects194.reacts(untagged, new ItemStack(Items.NETHER_WART)));
        assertFalse(untagged.hasTagCompound());
    }
}
