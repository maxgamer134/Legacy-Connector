package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.Test;

/** Forge's tab array: a tab made at another tab's id + 2 leaves no empty slot for mods that walk the array. */
class CreativeTabSlots1192Test {
    @org.junit.jupiter.api.BeforeAll
    static void bootstrap() throws Exception {
        Worldgen1192Test.bootstrap();
    }

    private static LegacyCreativeModeTab1192 tab(int index, String label) {
        return new LegacyCreativeModeTab1192(index, label, true) {
            @Override
            public ItemStack makeIcon() {
                return ItemStack.EMPTY;
            }
        };
    }

    @Test
    void aTabTwoPastAnotherLeavesAnEmptyTabBetweenUntilOneIsMadeThere() {
        LegacyCreativeModeTab1192 first = tab(-1, "lctest_first");
        assertEquals(LegacyCreativeModeTab1192.TABS.length - 1, first.getId(), "-1 appends, as in Forge");

        LegacyCreativeModeTab1192 later = tab(first.getId() + 2, "lctest_later");
        LegacyCreativeModeTab1192 between = LegacyCreativeModeTab1192.TABS[first.getId() + 1];
        assertNotNull(between, "a mod walking TABS meets no null");
        assertInstanceOf(LegacyCreativeModeTab1192.Empty.class, between);
        NonNullList<ItemStack> items = NonNullList.create();
        between.fillItemList(items);
        assertTrue(items.isEmpty());
        assertEquals(first.getId() + 1, between.getId());
        assertSame(later, LegacyCreativeModeTab1192.TABS[later.getId()]);

        LegacyCreativeModeTab1192 filled = tab(first.getId() + 1, "lctest_filled");
        assertSame(filled, LegacyCreativeModeTab1192.TABS[first.getId() + 1], "a tab made at that index takes the slot");
        assertEquals(later.getId() + 1, tab(-1, "lctest_next").getId(), "-1 still appends after the last slot");
    }

    /** The four methods of the creative screen that took a tab in 1.19.2 take today's in the shapes the rows name. */
    @Test
    void theScreensMethodsWithATabAreThere() {
        Class<?> tab = net.minecraft.world.item.CreativeModeTab.class, graphics = net.minecraft.client.gui.GuiGraphics.class;
        assertEquals(void.class, ClientGaps1192.tabMethod("selectTab", tab).getReturnType());
        assertEquals(boolean.class, ClientGaps1192.tabMethod("checkTabClicked", tab, double.class, double.class).getReturnType());
        assertEquals(boolean.class, ClientGaps1192.tabMethod("checkTabHovering", graphics, tab, int.class, int.class).getReturnType());
        assertEquals(void.class, ClientGaps1192.tabMethod("renderTabButton", graphics, tab).getReturnType());
    }

    /** What a hook of CreativeModeInventoryScreen.selectTab is given: today's tab as the old one, every tab in the array as in 1.19.2. */
    @Test
    void todaysTabIsTheOldOneOfItsContentOrOneOfItsOwn() {
        var tabs = net.minecraft.core.registries.BuiltInRegistries.CREATIVE_MODE_TAB;
        var combat = tabs.get(net.minecraft.world.item.CreativeModeTabs.COMBAT);
        assertSame(LegacyCreativeModeTab1192.TAB_COMBAT, Tabs1192.legacyOf(combat));
        assertSame(combat, Tabs1192.modernOf(LegacyCreativeModeTab1192.TAB_COMBAT));

        var eggs = tabs.get(net.minecraft.world.item.CreativeModeTabs.SPAWN_EGGS);
        LegacyCreativeModeTab1192 old = Tabs1192.legacyOf(eggs);
        assertNotNull(old, "a tab no 1.19.2 constant stands for");
        assertSame(old, Tabs1192.legacyOf(eggs));
        assertSame(old, LegacyCreativeModeTab1192.TABS[old.getId()]);
        assertSame(eggs, Tabs1192.modernOf(old));
        assertEquals(eggs.getDisplayName(), old.getDisplayName());
        org.junit.jupiter.api.Assertions.assertNull(Tabs1192.legacyOf(null));
    }
}
