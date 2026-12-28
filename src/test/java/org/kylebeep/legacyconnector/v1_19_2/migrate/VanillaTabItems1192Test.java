package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.Test;

/**
 * A 1.19.2 recipe viewer builds its item list by walking {@code CreativeModeTab.TABS} and calling {@code fillItemList}. On Forge vanilla's items named
 * their tab; in 1.21.1 they have none, so the legacy vanilla tabs listed only the mods' items and the viewer showed no vanilla item (ATM8: no stone, no
 * diamond sword in JEI). The legacy vanilla tabs now also list what the 1.21.1 tab shows (built here from vanilla's registries; in the game the layer
 * builds it with the world's when nothing has yet).
 */
class VanillaTabItems1192Test {
    private static boolean madeTheModList;

    @org.junit.jupiter.api.BeforeAll
    static void bootstrap() throws Exception {
        Worldgen1192Test.bootstrap();
        // building 1.21.1's tab contents posts NeoForge's tab event, which walks the mod list (an empty one here, unless another test made one)
        if (net.neoforged.fml.ModList.get() == null) {
            madeTheModList = true;
            net.neoforged.fml.ModList.of(java.util.List.of(), java.util.List.of());
            var set = net.neoforged.fml.ModList.class.getDeclaredMethod("setLoadedMods", java.util.List.class);
            set.setAccessible(true);
            set.invoke(net.neoforged.fml.ModList.get(), java.util.List.of());
        }
    }

    /** An empty list left behind has no "minecraft" either, which later tests' code asks a list for that is there. */
    @org.junit.jupiter.api.AfterAll
    static void forgetTheModList() throws Exception {
        if (!madeTheModList) return;
        var list = net.neoforged.fml.ModList.class.getDeclaredField("INSTANCE");
        list.setAccessible(true);
        list.set(null, null);
    }

    private static Set<String> ids(LegacyCreativeModeTab1192 tab) {
        NonNullList<ItemStack> items = NonNullList.create();
        tab.fillItemList(items);
        return items.stream().map(s -> BuiltInRegistries.ITEM.getKey(s.getItem()).toString()).collect(Collectors.toSet());
    }

    @Test
    void theLegacyVanillaTabsListVanillasItems() {
        // three of 1.21.1's tabs as a running game builds them (from vanilla's own registries: the test has no world and no tags)
        var params = new net.minecraft.world.item.CreativeModeTab.ItemDisplayParameters(net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS, false,
                net.minecraft.data.registries.VanillaRegistries.createLookup());
        for (var key : java.util.List.of(net.minecraft.world.item.CreativeModeTabs.BUILDING_BLOCKS, net.minecraft.world.item.CreativeModeTabs.COMBAT,
                net.minecraft.world.item.CreativeModeTabs.SEARCH)) { // the search tab gathers the others' items
            BuiltInRegistries.CREATIVE_MODE_TAB.getValueOrThrow(key).buildContents(params);
        }
        Set<String> building = ids(LegacyCreativeModeTab1192.TAB_BUILDING_BLOCKS);
        assertTrue(building.contains("minecraft:stone"), "building blocks: " + building.size() + " items");
        Set<String> combat = ids(LegacyCreativeModeTab1192.TAB_COMBAT);
        assertTrue(combat.contains("minecraft:diamond_sword"), "combat: " + combat.size() + " items");
        Set<String> search = ids(LegacyCreativeModeTab1192.TAB_SEARCH);
        assertTrue(search.contains("minecraft:stone") && search.contains("minecraft:diamond_sword"), "search: " + search.size() + " items");
    }
}
