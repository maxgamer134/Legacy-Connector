package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.OreIngredient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** An ore name's list is the dictionary's own: one object, with what comes later, and what is taken out of it is no longer the ore. */
class OreLists1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        EnchantmentRules1122Test.bootstrap();
    }

    @Test
    void aListKeptEarlyHasWhatIsRegisteredLater() {
        var kept = OreDictionary.getOres("testKeptEarly");
        assertTrue(kept.isEmpty());
        OreDictionary.registerOre("testKeptEarly", Items.STICK);
        assertSame(kept, OreDictionary.getOres("testKeptEarly"));
        assertSame(kept, OreDictionary.getOres("testKeptEarly", false));
        assertEquals(1, kept.size());
        assertSame(Items.STICK, kept.get(0).getItem());
    }

    /** CraftTweaker's MCOreDictEntry.getFromIngredient. */
    @Test
    void anIngredientsNameIsFoundByItsList() throws Exception {
        OreDictionary.registerOre("testByList", Items.APPLE);
        OreDictionary.registerOre("testByListToo", Items.APPLE);
        var field = OreIngredient.class.getDeclaredField("ores");
        field.setAccessible(true);
        Object ores = field.get(new OreIngredient("testByList"));
        assertSame(OreDictionary.getOres("testByList", false), ores);
        assertNotSame(OreDictionary.getOres("testByListToo", false), ores);
    }

    /** CraftTweaker's ActionOreDictRemoveItem: the stack found in one answer is removed from the next. */
    @Test
    void whatIsTakenOutIsNoLongerTheOre() {
        OreDictionary.registerOre("testTakenOut", Items.STICK);
        OreDictionary.registerOre("testTakenOut", Items.APPLE);
        var ingredient = new OreIngredient("testTakenOut");
        assertTrue(ingredient.apply(new ItemStack(Items.STICK)));
        ItemStack stick = OreDictionary.getOres("testTakenOut").iterator().next();
        assertTrue(OreDictionary.getOres("testTakenOut", false).remove(stick));
        assertFalse(ingredient.apply(new ItemStack(Items.STICK)));
        assertTrue(ingredient.apply(new ItemStack(Items.APPLE)));
        assertEquals(1, ingredient.getMatchingStacks().length);
        int id = OreDictionary.getOreID("testTakenOut");
        assertFalse(java.util.Arrays.stream(OreDictionary.getOreIDs(new ItemStack(Items.STICK))).anyMatch(i -> i == id));
        OreDictionary.registerOre("testTakenOut", Items.STICK);
        assertTrue(ingredient.apply(new ItemStack(Items.STICK)));
    }

    /** The ore blocks of a tag are registered when the tags are bound; that must not bring back what a mod or script took out before. */
    @Test
    void aTakenOutOreIsNotPublishedAgain() {
        String name = "oreTakenOutTest1122", other = "oreTakenOutTestOther1122";
        var ore = List.of(net.minecraft.world.item.Items.IRON_ORE);
        var tags = java.util.Map.of(org.kylebeep.legacyconnector.v1_7_10.bridge.OreDictBridge.tagFor(name), ore, org.kylebeep.legacyconnector.v1_7_10.bridge.OreDictBridge.tagFor(other), ore);
        try (var bound = new org.kylebeep.legacyconnector.BoundItemTags(tags)) {
            var list = OreDictionary.getOres(name);
            assertEquals(1, list.size());
            list.remove(0);
            assertEquals(0, ModernOres1122.publish(name));
            assertTrue(list.isEmpty());
            assertEquals(1, ModernOres1122.publish(other));
        }
    }

    @Test
    void writesReachTheDictionary() {
        var list = OreDictionary.getOres("testWrites");
        list.add(new ItemStack(Items.STICK));
        list.add(new ItemStack(Items.APPLE));
        assertEquals(2, OreDictionary.mcc$registrations().get("testWrites").size());
        list.set(0, new ItemStack(Items.DIAMOND));
        assertSame(Items.DIAMOND, list.get(0).getItem());
        assertSame(Items.APPLE, list.get(1).getItem());
        list.removeIf(s -> s.getItem() == Items.APPLE);
        assertEquals(1, list.size());
        list.clear();
        assertTrue(list.isEmpty());
        assertTrue(OreDictionary.mcc$registrations().get("testWrites").isEmpty());
    }

    /** RebornCore's OreUtil.remove and CraftTweaker's mirror put another list at the id. */
    @Test
    @SuppressWarnings("unchecked")
    void aListPutInItsPlaceCounts() throws Exception {
        var field = OreDictionary.class.getDeclaredField("idToStack");
        field.setAccessible(true);
        var table = (List<NonNullList<ItemStack>>) field.get(null);
        OreDictionary.registerOre("testReplaced", Items.STICK);
        NonNullList<ItemStack> other = NonNullList.create();
        other.add(new ItemStack(Items.APPLE));
        table.set(OreDictionary.getOreID("testReplaced"), other);
        assertSame(Items.APPLE, OreDictionary.getOres("testReplaced").get(0).getItem());
        assertSame(OreDictionary.getOres("testReplaced"), OreDictionary.getOres("testReplaced"));
        OreDictionary.registerOre("testReplaced", Items.DIAMOND);
        assertArrayEquals(new Object[] {Items.APPLE, Items.DIAMOND}, OreDictionary.getOres("testReplaced").stream().map(ItemStack::getItem).toArray());
        OreDictionary.registerOre("testMirrored", Items.STICK);
        table.set(OreDictionary.getOreID("testMirrored"), table.get(OreDictionary.getOreID("testReplaced")));
        assertSame(OreDictionary.getOres("testReplaced"), OreDictionary.getOres("testMirrored"));
    }

    @Test
    void anUnknownNameHasTheSharedEmptyList() {
        assertSame(OreDictionary.EMPTY_LIST, OreDictionary.getOres("testNobodyHasThis", false));
        assertFalse(OreDictionary.doesOreNameExist("testNobodyHasThis"));
    }

    /** The ids of a stack come from an index; every way a list can change has to reach it. */
    @Test
    @SuppressWarnings("unchecked")
    void idsFollowEveryChangeOfTheLists() throws Exception {
        ItemStack arrow = new ItemStack(Items.ARROW);
        int byCall = OreDictionary.getOreID("testIndexCall"), byList = OreDictionary.getOreID("testIndexList");
        int byOwn = OreDictionary.getOreID("testIndexOwn"), bySet = OreDictionary.getOreID("testIndexSet");
        assertFalse(has(arrow, byCall));
        OreDictionary.registerOre("testIndexCall", Items.ARROW);
        assertTrue(has(arrow, byCall));

        OreDictionary.getOres("testIndexList").add(new ItemStack(Items.ARROW));
        assertTrue(has(arrow, byList));
        OreDictionary.getOres("testIndexList").clear();
        assertFalse(has(arrow, byList));

        OreDictionary.registerOre("testIndexSet", Items.APPLE);
        OreDictionary.getOres("testIndexSet").set(0, new ItemStack(Items.ARROW));
        assertTrue(has(arrow, bySet));
        assertFalse(has(new ItemStack(Items.APPLE), bySet));

        // a list of the mod's own at the id, changed behind the dictionary's back, before and after getOres has seen it
        var field = OreDictionary.class.getDeclaredField("idToStack");
        field.setAccessible(true);
        NonNullList<ItemStack> own = NonNullList.create();
        ((List<NonNullList<ItemStack>>) field.get(null)).set(byOwn, own);
        assertFalse(has(arrow, byOwn));
        own.add(new ItemStack(Items.ARROW));
        assertTrue(has(arrow, byOwn));
        own.clear();
        OreDictionary.getOres("testIndexOwn");
        assertFalse(has(arrow, byOwn));
        own.add(new ItemStack(Items.ARROW));
        assertTrue(has(arrow, byOwn));
        assertTrue(has(arrow, byCall));
    }

    private static boolean has(ItemStack stack, int id) {
        for (int i : OreDictionary.getOreIDs(stack)) if (i == id) return true;
        return false;
    }
}
