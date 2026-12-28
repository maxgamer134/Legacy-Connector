package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.Test;

/** A mod's tab describes its panel through Forge's getters; the real tab takes all of them. */
class CreativeTabPanel1192Test {
    private static final Identifier PANEL = Identifier.fromNamespaceAndPath("lctest", "textures/gui/tab.png");

    @org.junit.jupiter.api.BeforeAll
    static void bootstrap() throws Exception {
        Worldgen1192Test.bootstrap();
    }

    private static CreativeModeTab built(LegacyCreativeModeTab1192 tab) {
        var b = CreativeModeTab.builder().title(Component.literal("t"));
        Tabs1192.look(tab, b);
        return b.build();
    }

    @Test
    void theGettersAModOverridesAreAsked() {
        var made = built(new LegacyCreativeModeTab1192(-1, "lctest_panel", true) {
            @Override public ItemStack makeIcon() { return ItemStack.EMPTY; }
            @Override public boolean hasSearchBar() { return true; }
            @Override public int getSearchbarWidth() { return 70; }
            @Override public Identifier getBackgroundImage() { return PANEL; }
            @Override public int getLabelColor() { return 0x123456; }
            @Override public boolean showTitle() { return false; }
        });
        assertTrue(made.hasSearchBar());
        assertEquals(70, made.getSearchBarWidth());
        assertEquals(0x123456, made.getLabelColor());
        assertFalse(made.showTitle());
    }

    @Test
    void aPlainTabKeepsTheUsualPanel() {
        var made = built(new LegacyCreativeModeTab1192(-1, "lctest_plain", true) {
            @Override public ItemStack makeIcon() { return ItemStack.EMPTY; }
        });
        var usual = CreativeModeTab.builder().title(Component.literal("t")).build();
        assertFalse(made.hasSearchBar());
        assertTrue(made.showTitle() && made.canScroll());
        assertEquals(usual.getBackgroundTexture(), made.getBackgroundTexture());
        assertEquals(usual.getLabelColor(), made.getLabelColor());
        assertEquals(usual.getSlotColor(), made.getSlotColor());
    }
}
