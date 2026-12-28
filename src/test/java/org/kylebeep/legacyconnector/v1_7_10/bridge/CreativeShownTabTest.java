package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.7.10's selected tab index follows the tab the modern screen shows, also to a tab 1.7.10 has none for: a mod's button for its own tab stayed there (#151). */
class CreativeShownTabTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void aTabUnknownToTheOldGameIsNoLegacyTab() {
        assertSame(CreativeTabs.tabCombat, shown(CreativeModeTabs.COMBAT));
        CreativeTabs unknown = shown(CreativeModeTabs.COLORED_BLOCKS);
        for (CreativeTabs t : CreativeTabs.creativeTabArray) if (t != unknown) assertNotEquals(t.getTabIndex(), unknown.getTabIndex());
        // a real entry of the array, as mods look the selected tab up there, and no modern tab is made for it
        assertSame(unknown, CreativeTabs.creativeTabArray[unknown.getTabIndex()]);
        assertNull(CreativeTabBridge.modernTabId(unknown));
        assertNull(unknown.mcc$vanillaTab());
        // the same one each time, and back
        assertSame(unknown, shown(CreativeModeTabs.SPAWN_EGGS));
        assertSame(CreativeTabs.tabCombat, shown(CreativeModeTabs.COMBAT));
    }

    private static CreativeTabs shown(ResourceKey<CreativeModeTab> tab) {
        return CoremodSitesClientGui.shownTab(BuiltInRegistries.CREATIVE_MODE_TAB.getValue(tab));
    }
}
