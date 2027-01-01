package org.kylebeep.legacyconnector.compat.nei;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.compat.nei.ItemGroups.Entry;
import org.kylebeep.legacyconnector.compat.nei.ItemGroups.Group;

class ItemGroupsTest {
    private static final String[] METALS = {"Iron", "Gold", "Tin", "Copper", "Lead", "RedAlloy"};

    private static Entry kind(Object item, String id, String name, String... ores) {
        return new Entry(id, item, List.of(name), Set.of(ores));
    }

    @Test
    void theFacadesOfOneItemAreAGroupAndFewStacksAreNot() {
        List<String> facades = List.of("Cable Facade - Stone", "Cable Facade - Dirt", "Cable Facade - Oak Planks", "Cable Facade - Sand", "Cable Facade - Glass");
        List<Group> groups = ItemGroups.stacks(List.of(new Entry("a:facade", "facade", facades, Set.of()), new Entry("a:cell", "cell", facades.subList(0, 4), Set.of()),
                new Entry("modern:tool", null, facades, Set.of())), new HashSet<>());
        assertEquals(1, groups.size());
        assertEquals(List.of("a:facade"), groups.get(0).ids());
        assertEquals("Cable Facade", ItemGroups.title(groups.get(0).name()));
    }

    @Test
    void aFormOfTheOreDictionaryIsAGroupAndTheSmallDustIsNoDust() {
        List<Entry> entries = new ArrayList<>();
        for (String metal : METALS) {
            for (String form : List.of("dust", "dustSmall", "gear")) entries.add(kind(form, "m:" + form.toLowerCase() + metal.toLowerCase(), metal, form + metal));
        }
        entries.add(kind("log", "m:log", "Log", "logWood"));
        Map<String, String> forms = ItemGroups.formsOf(entries.stream().flatMap(e -> e.ores().stream()).toList());
        assertEquals("dustSmall", forms.get("dustSmallIron"));
        assertEquals("dust", forms.get("dustRedAlloy"));
        assertNull(forms.get("logWood"));
        List<Group> groups = ItemGroups.forms(entries, new HashSet<>());
        assertEquals(List.of("form/dust", "form/dustsmall", "form/gear"), groups.stream().map(Group::key).toList());
        assertEquals("Dust Small", groups.get(1).name());
        for (Group g : groups) assertEquals(METALS.length, g.ids().size());
    }

    @Test
    void aFormOfModernItemsAloneIsLeftToTheViewer() {
        List<Entry> entries = new ArrayList<>();
        for (String metal : METALS) for (String form : List.of("gear", "rod")) entries.add(new Entry("x:" + form + metal, null, List.of(), Set.of(form + metal)));
        assertTrue(ItemGroups.forms(entries, new HashSet<>()).isEmpty());
    }

    @Test
    void theColoursOfOneItemAreAGroupAndTheRestOfItStays() {
        Object item = new Object();
        List<Entry> entries = new ArrayList<>();
        for (String colour : List.of("White", "Orange", "Magenta", "Light Blue", "Yellow")) entries.add(kind(item, "a:c" + entries.size(), colour + " Tallow Candle"));
        entries.add(kind(item, "a:other", "Broken Seal"));
        entries.add(kind(new Object(), "b:candle", "Blue Tallow Candle"));
        Set<String> taken = new HashSet<>();
        List<Group> groups = ItemGroups.kinds(entries, taken);
        assertEquals(1, groups.size());
        assertEquals("Tallow Candle", groups.get(0).name());
        assertEquals(5, taken.size());
    }

    @Test
    void anItemThatIsInAGroupIsInNoOther() {
        Object item = new Object();
        List<Entry> entries = new ArrayList<>();
        for (String metal : METALS) {
            entries.add(kind(item, "m:gear" + entries.size(), metal + " Gear", "gear" + metal));
            entries.add(kind(new Object(), "m:rod" + entries.size(), metal + " Rod", "rod" + metal));
        }
        Set<String> taken = new HashSet<>();
        assertEquals(2, ItemGroups.forms(entries, taken).size());
        assertTrue(ItemGroups.kinds(entries, taken).isEmpty());
    }

    @Test
    void titlesAreWords() {
        assertEquals("Resonant", ItemGroups.title("(Resonant)"));
        assertEquals("Cell (Basic)", ItemGroups.title("Cell (Basic)"));
        assertEquals("Augment", ItemGroups.title("Augment:"));
        assertEquals("Machine", ItemGroups.words("somemod:machine"));
        assertEquals("Plate Dense", ItemGroups.words("plateDense"));
    }

    @Test
    void keysAreResourcePaths() {
        assertEquals("kinds/a/b_c/tallow_candle", "kinds/" + ItemGroups.path("a:b c") + "/" + ItemGroups.path("Tallow Candle"));
        assertTrue(ItemGroups.path("\u58c1").matches("[a-z0-9/._-]+"));
    }
}
