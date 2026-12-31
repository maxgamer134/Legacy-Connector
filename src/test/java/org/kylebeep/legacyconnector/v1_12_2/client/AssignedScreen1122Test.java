package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.screens.Screen;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code Minecraft.currentScreen = ...} of a 1.12.2 mod while a modern mod's screen is open. */
class AssignedScreen1122Test {
    /** The game without its window: which screen it shows. */
    static class Shown extends net.minecraft.client.Minecraft {
        int opened;

        Shown() {
            super(null);
        }

        @Override
        public boolean isSameThread() {
            return true;
        }

        @Override
        public void setScreen(Screen next) {
            opened++;
            screen = next;
        }
    }

    private Shown game;
    private net.minecraft.client.Minecraft before;

    @BeforeAll
    static void boot(@org.junit.jupiter.api.io.TempDir java.nio.file.Path gameDir) {
        GameForTests.boot();
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(gameDir);
    }

    @BeforeEach
    void start() throws Exception {
        before = net.minecraft.client.Minecraft.getInstance();
        game = Allocated.of(Shown.class);
        put(game);
    }

    @AfterEach
    void stop() throws Exception {
        put(before);
    }

    private static void put(net.minecraft.client.Minecraft value) throws Exception {
        var f = net.minecraft.client.Minecraft.class.getDeclaredField("instance");
        f.setAccessible(true);
        f.set(null, value);
    }

    @Test
    void nullClosesTheModsOwn() {
        GuiScreen own = new GuiScreen() {};
        Minecraft.mcc$set$currentScreen(null, own);
        assertSame(own, ((LegacyScreen1122) game.screen).legacy());
        Minecraft.mcc$set$currentScreen(null, null);
        assertNull(game.screen);
    }

    @Test
    void aModernModsScreenIsNotClosedOrBroughtBack() throws Exception {
        Screen modern = modernmod.ModernScreenForTests.make();
        game.screen = modern;
        GuiScreen seen = Minecraft.mcc$get$currentScreen(null);
        assertNotNull(seen, "old code sees that a screen is open");
        Minecraft.mcc$set$currentScreen(null, null);
        assertSame(modern, game.screen, "null does not close it");
        assertEquals(0, game.opened);
        game.screen = null; // it closed itself
        Minecraft.mcc$set$currentScreen(null, seen);
        assertNull(game.screen, "a view kept from before does not bring it back");
    }

    @Test
    void aModernModsScreenComesBackAfterTheModsOwn() throws Exception {
        Screen modern = modernmod.ModernScreenForTests.make();
        game.screen = modern;
        GuiScreen seen = Minecraft.mcc$get$currentScreen(null);
        Minecraft.mcc$set$currentScreen(null, new GuiScreen() {});
        assertNotSame(modern, game.screen);
        Minecraft.mcc$set$currentScreen(null, seen);
        assertSame(modern, game.screen);
    }
}
