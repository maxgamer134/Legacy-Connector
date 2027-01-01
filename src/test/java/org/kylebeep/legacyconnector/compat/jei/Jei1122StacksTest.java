package org.kylebeep.legacyconnector.compat.jei;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import legacyconnector.v1_12_2.mezz.jei.Internal;
import legacyconnector.v1_12_2.mezz.jei.api.ingredients.VanillaTypes;
import legacyconnector.v1_12_2.mezz.jei.startup.StackHelper;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What JEI 4 (1.12.2) said of stacks: their subtypes, their ids, the blacklist and the lists of fuels and potion ingredients. */
class Jei1122StacksTest {
    private static final Jei1122Host.Helpers HELPERS = Jei1122Host.Helpers.INSTANCE;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        Internal.setIngredientRegistry(Jei1122Host.Helpers.INGREDIENTS);
    }

    @AfterEach
    void nothingHidden() {
        Jei1122Host.Helpers.BLACKLIST.clear();
    }

    private static ItemStack tagged(String key, String value) {
        var stack = new ItemStack(Items.STICK);
        var tag = new NBTTagCompound();
        tag.setString(key, value);
        stack.setTagCompound(tag);
        return stack;
    }

    @Test
    void theWildcardDamageIsEverySubtype() {
        var planks = HELPERS.getStackHelper().getSubtypes(new ItemStack(Blocks.PLANKS, 3, 32767));
        assertEquals(6, planks.size());
        assertEquals(List.of(0, 1, 2, 3, 4, 5), planks.stream().map(ItemStack::getMetadata).toList());
        assertTrue(planks.stream().allMatch(s -> s.getCount() == 3), "the amount is that of the stack");
        assertEquals(6, HELPERS.getStackHelper().toItemStackList(new ItemStack(Blocks.PLANKS, 1, 32767)).size());
        assertEquals(1, HELPERS.getStackHelper().getSubtypes(new ItemStack(Blocks.PLANKS, 1, 2)).size());
        assertTrue(HELPERS.getStackHelper().getSubtypes(ItemStack.EMPTY).isEmpty());
    }

    @Test
    void aSlotOfAnyPlanksShowsAllOfThem() {
        var ingredients = new Jei1122Host.Ingredients();
        ingredients.setInputs(VanillaTypes.ITEM, List.of(new ItemStack(Blocks.PLANKS, 1, 32767)));
        assertEquals(6, ingredients.getInputs(VanillaTypes.ITEM).get(0).size());
        ingredients.setInputLists(VanillaTypes.ITEM, List.of(List.of(new ItemStack(Items.STICK), new ItemStack(Blocks.PLANKS, 1, 32767))));
        assertEquals(7, ingredients.getInputs(VanillaTypes.ITEM).get(0).size());
    }

    @Test
    void expandedInputsKeepTheirPlaces() {
        var slots = HELPERS.getStackHelper().expandRecipeItemStackInputs(Arrays.asList(new ItemStack(Items.APPLE), List.of(new ItemStack(Items.STICK), new ItemStack(Items.STICK)), null));
        assertEquals(3, slots.size());
        assertEquals(1, slots.get(1).size(), "each subtype once");
        assertTrue(slots.get(2).isEmpty());
    }

    @Test
    void idsNameTheItemAndItsSubtypeNotItsTag() {
        var helper = (StackHelper) HELPERS.getStackHelper();
        assertEquals("minecraft:stick", helper.getUniqueIdentifierForStack(new ItemStack(Items.STICK)));
        assertEquals("minecraft:planks:2", helper.getUniqueIdentifierForStack(new ItemStack(Blocks.PLANKS, 1, 2)));
        assertEquals("minecraft:planks", helper.getUniqueIdentifierForStack(new ItemStack(Blocks.PLANKS, 1, 32767)));
        assertEquals("minecraft:planks", helper.getUniqueIdentifierForStack(new ItemStack(Blocks.PLANKS, 1, 2), StackHelper.UidMode.WILDCARD));
        var worn = new ItemStack(Items.IRON_PICKAXE, 1, 7);
        assertTrue(helper.isEquivalent(new ItemStack(Items.IRON_PICKAXE), worn), "wear is no subtype");
        var red = tagged("colour", "red");
        assertTrue(helper.isEquivalent(new ItemStack(Items.STICK), red), "a tag nobody interprets does not count");
        assertNotEquals(helper.getUniqueIdentifierForStack(red, StackHelper.UidMode.FULL), helper.getUniqueIdentifierForStack(new ItemStack(Items.STICK), StackHelper.UidMode.FULL));
    }

    @Test
    void anInterpretersAnswerIsPartOfTheId() {
        var subtypes = new Jei1122Host.Subtypes();
        var helper = new StackHelper(subtypes);
        assertNull(subtypes.getSubtypeInfo(new ItemStack(Items.STICK)), "nothing interprets it");
        subtypes.registerSubtypeInterpreter(Items.STICK, s -> s.hasTagCompound() ? s.getTagCompound().getString("colour") : "");
        subtypes.registerSubtypeInterpreter(Items.STICK, s -> "second"); // the first stays
        var red = tagged("colour", "red");
        var blue = tagged("colour", "blue");
        assertEquals("minecraft:stick:red", helper.getUniqueIdentifierForStack(red));
        assertEquals("minecraft:stick", helper.getUniqueIdentifierForStack(new ItemStack(Items.STICK)));
        assertFalse(helper.isEquivalent(red, blue));
        assertSame(blue, helper.containsAnyStack(List.of(red, blue), List.of(tagged("colour", "blue"))));
    }

    /** JEI 4 registered its own for the game's items before it asked the mods. */
    @Test
    void theGamesOwnSubtypesAreNotReplaced() {
        var subtypes = new Jei1122Host.Subtypes();
        for (var item : List.of(Items.POTIONITEM, Items.TIPPED_ARROW, Items.ENCHANTED_BOOK, Items.BANNER, Items.SPAWN_EGG)) {
            subtypes.registerSubtypeInterpreter(item, s -> "of a mod");
            assertNotEquals("of a mod", subtypes.getSubtypeInfo(new ItemStack(item)));
            assertFalse(subtypes.interprets(item));
        }
    }

    @Test
    void theBlacklistKnowsAnIngredientByItsId() {
        var list = HELPERS.getIngredientBlacklist();
        list.addIngredientToBlacklist(new ItemStack(Items.STICK));
        assertTrue(list.isIngredientBlacklisted(new ItemStack(Items.STICK, 5)));
        assertFalse(list.isIngredientBlacklisted(new ItemStack(Items.APPLE)));
        assertTrue(HELPERS.getItemBlacklist().isItemBlacklisted(new ItemStack(Items.STICK)));
        list.removeIngredientFromBlacklist(new ItemStack(Items.STICK));
        assertFalse(list.isIngredientBlacklisted(new ItemStack(Items.STICK)));
        list.addIngredientToBlacklist(new ItemStack(Blocks.PLANKS, 1, 32767));
        assertTrue(list.isIngredientBlacklisted(new ItemStack(Blocks.PLANKS, 1, 4)), "every subtype of a wildcard");
        list.addIngredientToBlacklist(ItemStack.EMPTY); // an item that is not there any more: nothing
    }

    @Test
    void whatIsAddedOrRemovedAtRuntimeChangesTheBlacklist() {
        var registry = Jei1122Host.Helpers.INGREDIENTS;
        registry.removeIngredientsAtRuntime(ItemStack.class, List.of(new ItemStack(Items.STICK)));
        assertTrue(HELPERS.isIngredientBlacklisted(new ItemStack(Items.STICK)));
        registry.addIngredientsAtRuntime(ItemStack.class, List.of(new ItemStack(Items.STICK)));
        assertFalse(HELPERS.isIngredientBlacklisted(new ItemStack(Items.STICK)));
    }

    /** The viewers hide what this gives them; the mod's own types are among it. */
    @Test
    void theViewersGetWhatWasTakenOut() {
        HELPERS.addIngredientToBlacklist(new ItemStack(Items.STICK));
        HELPERS.addIngredientToBlacklist(new ItemStack(Items.STICK));
        List<net.minecraft.world.item.ItemStack> items = new ArrayList<>();
        Jei1122Host.blacklisted(items, new ArrayList<>(), new ArrayList<>());
        assertEquals(1, items.size());
        assertSame(net.minecraft.world.item.Items.STICK, items.get(0).getItem());
    }

    /** Gunpowder and dragon's breath change the bottle; the others need the game's brewing table, which only a world has. */
    @Test
    void potionIngredientsAreTheItemsThatBrew() {
        Jei1122Host.Helpers.potionIngredients = null;
        var brew = Jei1122Host.Helpers.INGREDIENTS.getPotionIngredients();
        assertTrue(brew.stream().anyMatch(s -> s.getItem() == Items.GUNPOWDER));
        assertFalse(brew.stream().anyMatch(s -> s.getItem() == Items.STICK));
    }
}
