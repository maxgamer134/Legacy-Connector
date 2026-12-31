package org.kylebeep.legacyconnector.compat.kubejs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.minetweaker.api.item.IItemStack;
import legacyconnector.v1_7_10.minetweaker.api.minecraft.MineTweakerMC;
import legacyconnector.v1_7_10.minetweaker.mc1710.oredict.MCOreDictEntry;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BoundItemTags;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.OreDictBridge;

/** What a script does to an ore dictionary name whose modern tag has items too, and what the next run of the scripts takes back. */
class OreEntries1710Test {
    private BoundItemTags bound;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @AfterEach
    void unbind() {
        nextRun(() -> {}); // nothing of this test is left to undo
        if (bound != null) bound.close();
        OreDictBridge.tagsChanged();
    }

    private void tag(Map<String, List<net.minecraft.world.item.Item>> names) {
        Map<ResourceLocation, List<net.minecraft.world.item.Item>> tags = new HashMap<>();
        names.forEach((name, items) -> {
            assertEquals(name, OreDictBridge.oreNameFor(OreDictBridge.tagFor(name)));
            tags.put(OreDictBridge.tagFor(name), items);
        });
        bound = new BoundItemTags(tags);
        OreDictBridge.tagsChanged();
    }

    /** One run of the scripts; it starts by undoing what the one before did. */
    private static void nextRun(Runnable script) {
        ZenAddons.beginRun();
        try {
            script.run();
        } finally {
            ZenAddons.endRun();
        }
    }

    private static IItemStack of(Item item) {
        return MineTweakerMC.getIItemStack(new ItemStack(item, 1, 0));
    }

    private static List<Item> items(String name) {
        return OreDictionary.getOres(name).stream().map(ItemStack::getItem).toList();
    }

    private static List<String> names(Item item) {
        return Arrays.stream(OreDictionary.getOreIDs(new ItemStack(item, 1, 0))).mapToObj(OreDictionary::getOreName).toList();
    }

    @Test
    void whatAScriptRemovesStaysOutAlthoughTheTagHasIt() {
        String name = "ingotEntryTestRemoved", other = "ingotEntryTestOther";
        tag(Map.of(name, List.of(net.minecraft.world.item.Items.STICK, net.minecraft.world.item.Items.FEATHER), other, List.of(net.minecraft.world.item.Items.STICK)));
        MCOreDictEntry entry = new MCOreDictEntry(name);
        assertTrue(entry.contains(of(Items.stick)));
        assertTrue(names(Items.stick).contains(name));
        nextRun(() -> entry.remove(of(Items.stick)));
        for (int tagsBound = 0; tagsBound < 2; tagsBound++) {
            assertEquals(List.of(Items.feather), items(name));
            assertEquals(List.of(Items.feather), OreDictionary.getOres(name, false).stream().map(ItemStack::getItem).toList());
            assertFalse(entry.contains(of(Items.stick)));
            assertFalse(names(Items.stick).contains(name));
            // only for this name, and the tag is as it was
            assertTrue(names(Items.stick).contains(other));
            assertEquals(List.of(Items.stick), items(other));
            assertTrue(net.minecraft.world.item.Items.STICK.builtInRegistryHolder().is(TagKey.create(Registries.ITEM, OreDictBridge.tagFor(name))));
            OreDictBridge.tagsChanged();
        }
        nextRun(() -> {});
        assertTrue(entry.contains(of(Items.stick)));
        assertTrue(names(Items.stick).contains(name));
    }

    @Test
    void aStackRegisteredTwiceAndTaggedIsGoneAtOnce() {
        String name = "ingotEntryTestTwice";
        OreDictionary.registerOre(name, new ItemStack(Items.stick));
        OreDictionary.registerOre(name, new ItemStack(Items.bone));
        OreDictionary.registerOre(name, new ItemStack(Items.stick));
        tag(Map.of(name, List.of(net.minecraft.world.item.Items.STICK)));
        nextRun(() -> new MCOreDictEntry(name).remove(of(Items.stick)));
        assertEquals(List.of(Items.bone), items(name));
        assertFalse(names(Items.stick).contains(name));
        nextRun(() -> {});
        assertEquals(List.of(Items.stick, Items.bone, Items.stick), items(name));
        assertTrue(names(Items.stick).contains(name));
    }

    /** The first run of a start can come before the tags are bound. */
    @Test
    void aRemovalBeforeTheTagsAreBoundHolds() {
        String name = "ingotEntryTestEarly";
        nextRun(() -> new MCOreDictEntry(name).remove(of(Items.stick)));
        tag(Map.of(name, List.of(net.minecraft.world.item.Items.STICK, net.minecraft.world.item.Items.BONE)));
        assertEquals(List.of(Items.bone), items(name));
        OreDictionary.registerOre(name, new ItemStack(Items.stick));
        assertEquals(List.of(Items.stick, Items.bone), items(name), "a registration brings it back");
    }

    /** What a script adds is in the tag from the next data pack load on, as every registration is. */
    @Test
    void whatWasAddedIsGoneAfterTheUndoAlsoFromTheTag() {
        String name = "ingotEntryTestAdded", had = "ingotEntryTestHad";
        MCOreDictEntry entry = new MCOreDictEntry(name);
        nextRun(() -> entry.add(of(Items.stick)));
        tag(Map.of(name, List.of(net.minecraft.world.item.Items.STICK), had, List.of(net.minecraft.world.item.Items.STICK)));
        assertEquals(List.of(Items.stick), items(name));
        nextRun(() -> new MCOreDictEntry(had).add(of(Items.stick)));
        assertTrue(entry.isEmpty());
        assertFalse(names(Items.stick).contains(name));
        nextRun(() -> entry.add(of(Items.stick)));
        assertEquals(List.of(Items.stick), items(name));
        assertEquals(List.of(Items.stick), items(had), "the tag had it before the script did");
        assertTrue(names(Items.stick).contains(had));
    }

    @Test
    void aMirroredNameShowsTheOtherOnesListAlone() {
        String name = "ingotEntryTestTarget", from = "ingotEntryTestSource";
        OreDictionary.registerOre(name, new ItemStack(Items.feather));
        OreDictionary.registerOre(from, new ItemStack(Items.bone));
        tag(Map.of(name, List.of(net.minecraft.world.item.Items.STRING), from, List.of(net.minecraft.world.item.Items.STICK)));
        Heard heard = new Heard();
        MinecraftForge.EVENT_BUS.register(heard);
        try {
            nextRun(() -> new MCOreDictEntry(name).mirror(new MCOreDictEntry(from)));
            assertEquals(List.of(Items.bone, Items.stick), items(name));
            assertEquals(items(from), items(name));
            assertFalse(names(Items.string).contains(name));
            assertFalse(names(Items.feather).contains(name));
            for (Item item : List.of(Items.bone, Items.stick)) assertTrue(names(item).containsAll(List.of(name, from)));
            assertEquals(0, heard.count);
            OreDictionary.registerOre(from, new ItemStack(Items.slime_ball));
            assertEquals(List.of(Items.bone, Items.slime_ball, Items.stick), items(name), "it is one list");
            nextRun(() -> {});
            assertEquals(List.of(Items.feather, Items.string), items(name));
            assertEquals(List.of(Items.bone, Items.slime_ball, Items.stick), items(from));
            assertFalse(names(Items.bone).contains(name));
            assertTrue(names(Items.string).contains(name));
            assertEquals(1, heard.count);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(heard);
        }
    }

    public static class Heard {
        int count;

        @SubscribeEvent
        public void onOre(OreDictionary.OreRegisterEvent event) {
            if (event.Name.contains("EntryTest")) count++;
        }
    }

    private static Object own(String field) throws ReflectiveOperationException {
        var f = OreDictionary.class.getDeclaredField(field);
        f.setAccessible(true);
        return f.get(null);
    }

    /** MineTweaker put its list back; nothing was registered again. */
    @Test
    void anUndoRegistersNothing() throws ReflectiveOperationException {
        String name = "ingotEntryTestCounted";
        OreDictionary.registerOre(name, new ItemStack(Items.stick));
        OreDictionary.registerOre(name, new ItemStack(Items.bone));
        int id = OreDictionary.getOreID(name);
        List<ItemStack> before = List.copyOf(OreDictionary.getOres(name));
        Heard heard = new Heard();
        MinecraftForge.EVENT_BUS.register(heard);
        try {
            nextRun(() -> {
                MCOreDictEntry entry = new MCOreDictEntry(name);
                entry.remove(of(Items.stick));
                entry.add(of(Items.feather));
            });
            assertEquals(1, heard.count, "the added one only");
            assertEquals(List.of(Items.bone, Items.feather), items(name));
            counted(id, 2);
            nextRun(() -> {});
            assertEquals(1, heard.count);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(heard);
        }
        List<ItemStack> after = OreDictionary.getOres(name);
        assertEquals(2, after.size());
        for (int i = 0; i < 2; i++) assertSame(before.get(i), after.get(i));
        counted(id, 2);
        assertTrue(names(Items.stick).contains(name));
        assertFalse(names(Items.feather).contains(name));
    }

    /** Else the answers of every name are looked up anew each time. */
    private static void counted(int id, int size) throws ReflectiveOperationException {
        assertEquals(size, ((List<?>) own("registeredCount")).get(id));
        assertFalse(((Collection<?>) own("CHANGED")).contains(id), "not a list a mod changed");
    }
}
