package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** An old name today's game has for something else (stone_stairs were the cobblestone ones) is the old item's, also when today's is asked for first. */
class OldNamesKeepTheirItem1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @SuppressWarnings("unchecked")
    private static Map<net.minecraft.world.item.Item, Item> wrappers(String field) throws ReflectiveOperationException {
        var f = Vanilla1122.class.getDeclaredField(field);
        f.setAccessible(true);
        return (Map<net.minecraft.world.item.Item, Item>) f.get(null);
    }

    @Test
    void todaysItemAskedForFirstDoesNotTakeTheName() throws Exception {
        Map<String, net.minecraft.world.item.Item> rightful = new java.util.TreeMap<>();
        for (var item : BuiltInRegistries.ITEM) {
            String old = Vanilla1122.oldName(item);
            if (old != null) rightful.put(old, item);
        }
        List<String> tried = new ArrayList<>(), wrong = new ArrayList<>();
        for (var e : rightful.entrySet()) {
            var id = net.minecraft.resources.ResourceLocation.withDefaultNamespace(e.getKey());
            if (!BuiltInRegistries.ITEM.containsKey(id)) continue;
            var today = BuiltInRegistries.ITEM.get(id);
            if (today == e.getValue() || Vanilla1122.oldName(today) != null) continue;
            tried.add(e.getKey());
            String fault = first(e.getKey(), today, e.getValue());
            if (fault != null) wrong.add(e.getKey() + ": " + fault);
        }
        assertTrue(tried.contains("stone_stairs"), tried.toString());
        assertEquals(List.of(), wrong);
    }

    /** As in a game where nobody has asked for either of the two yet; everything is put back. */
    private static String first(String name, net.minecraft.world.item.Item today, net.minecraft.world.item.Item old) throws Exception {
        var key = new ResourceLocation("minecraft", name);
        var reverse = wrappers("ITEM_REVERSE");
        var standIns = wrappers("STAND_INS");
        var reverseBefore = new IdentityHashMap<>(reverse);
        var standInsBefore = new IdentityHashMap<>(standIns);
        Item before = Registries1122.ITEMS.remove(key);
        try {
            for (var map : List.of(reverse, standIns)) {
                map.remove(today);
                map.remove(old);
            }
            Item asked = Vanilla1122.itemForModern(today);
            if (asked.mcc$vanillaModern != today) return "today's reads as " + asked.mcc$vanillaModern;
            Item named = Item.getByNameOrId("minecraft:" + name);
            if (named == null || named.mcc$vanillaModern != old) return "the name leads to " + (named == null ? null : named.mcc$vanillaModern);
            var tag = new NBTTagCompound();
            SavedItems1122.write(tag, asked);
            if (!tag.getString(SavedItems1122.WAS).equals("minecraft:" + name)) return "a saved stack of today's does not say so";
            tag = new NBTTagCompound();
            SavedItems1122.write(tag, named);
            return tag.hasKey(SavedItems1122.WAS) ? "a saved stack of the old one is marked" : null;
        } finally {
            Registries1122.ITEMS.remove(key);
            reverse.clear();
            reverse.putAll(reverseBefore);
            standIns.clear();
            standIns.putAll(standInsBefore);
            if (before != null) Registries1122.ITEMS.mcc$registerAs(name, before);
        }
    }
}
