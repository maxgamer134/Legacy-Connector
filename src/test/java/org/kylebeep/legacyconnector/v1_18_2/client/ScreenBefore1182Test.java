package org.kylebeep.legacyconnector.v1_18_2.client;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;

class ScreenBefore1182Test {
    @Test
    void aNewWorldsScreenComesFromTheWorldList() throws Exception {
        var mc = Allocated.of(Minecraft.class);
        var message = Allocated.of(GenericMessageScreen.class);
        var list = Allocated.of(SelectWorldScreen.class);
        var title = Allocated.of(TitleScreen.class);
        ScreenBefore1182.leaving(mc, list);
        mc.screen = message;
        ScreenBefore1182.opening(() -> {
            assertSame(list, ScreenBefore1182.screen(mc));
            mc.screen = title; // shown by now
            assertSame(title, ScreenBefore1182.screen(mc));
        });
        mc.screen = message;
        assertSame(message, ScreenBefore1182.screen(mc), "a message at any other time is the game's");
        mc.screen = list; // no world yet: the empty list opens it and names no screen
        ScreenBefore1182.leaving(mc, null);
        mc.screen = message;
        ScreenBefore1182.opening(() -> assertSame(list, ScreenBefore1182.screen(mc)));
        ScreenBefore1182.leaving(mc, list);
        assertThrows(IllegalStateException.class, () -> ScreenBefore1182.opening(() -> { throw new IllegalStateException(); }));
        assertSame(message, ScreenBefore1182.screen(mc));
    }
}
