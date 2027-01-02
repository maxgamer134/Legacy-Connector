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

    /** The registry's default was water until 1.10.2: a renamed bottle and one with an unknown potion too. */
    @Test
    void untilTenABottleWithoutAKnownNameIsWater() {
        assertSame(PotionTypes.WATER, Redirects194.potionNamed(""));
        assertSame(PotionTypes.WATER, Redirects194.potionNamed("nobody:knows_it"));
        assertSame(PotionTypes.EMPTY, Redirects194.potionNamed("empty"));
        assertSame(PotionTypes.EMPTY, Redirects194.potionNamed("minecraft:empty"));
        assertSame(PotionTypes.AWKWARD, Redirects194.potionNamed("awkward"));
        var wart = new ItemStack(Items.NETHER_WART);
        var renamed = new ItemStack(Items.POTIONITEM).setStackDisplayName("Flask");
        var unknown = new ItemStack(Items.POTIONITEM);
        unknown.setTagCompound(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound());
        unknown.getTagCompound().setString("Potion", "nobody:knows_it");
        for (ItemStack bottle : java.util.List.of(renamed, unknown)) {
            var before = bottle.getTagCompound().copy();
            assertSame(PotionTypes.WATER, Redirects194.potionOf(bottle));
            assertSame(PotionTypes.WATER, Redirects194.potionOf(bottle.getTagCompound()));
            assertSame(PotionTypes.EMPTY, PotionUtils.getPotionFromItem(bottle));
            holds(Items.POTIONITEM, PotionTypes.AWKWARD, Redirects194.brewed(bottle, wart));
            holds(Items.POTIONITEM, PotionTypes.AWKWARD, Redirects194.reaction(wart, bottle));
            assertTrue(Redirects194.reacts(bottle, wart));
            assertEquals(before, bottle.getTagCompound());
        }
        var empty = new ItemStack(Items.POTIONITEM);
        empty.setTagCompound(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound());
        empty.getTagCompound().setString("Potion", "minecraft:empty");
        assertTrue(Redirects194.brewed(empty, wart).isEmpty());
    }

    /** A machine of a mod for 1.8.9 to 1.10.2 brews in an array, null for an empty slot. */
    @Test
    void untilTenAnArrayIsBrewed() {
        var wart = new ItemStack(Items.NETHER_WART);
        ItemStack[] slots = {new ItemStack(Items.POTIONITEM), null, bottle(Items.POTIONITEM, PotionTypes.AWKWARD), bottle(Items.POTIONITEM, PotionTypes.WATER)};
        var awkward = slots[2];
        var untouched = slots[3];
        assertFalse(Redirects194.canBrew(slots, wart, new int[] {1, 2}));
        assertFalse(Redirects194.canBrew(slots, null, new int[] {0}));
        assertTrue(Redirects194.canBrew(slots, wart, new int[] {0, 1, 2}));
        Redirects194.brewPotions(slots, wart, new int[] {0, 1, 2});
        holds(Items.POTIONITEM, PotionTypes.AWKWARD, slots[0]);
        assertNull(slots[1]);
        assertSame(awkward, slots[2]);
        assertSame(untouched, slots[3], "no slot that was not named");
    }
}
