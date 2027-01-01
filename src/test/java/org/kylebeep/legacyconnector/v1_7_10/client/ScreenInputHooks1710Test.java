package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesInput;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ListedHooks;
import org.lwjgl.glfw.GLFW;
import testmod1710.HoverGui1710;
import testmod1710.InputHooks;

/** A mod that stands in for the two calls of {@code GuiScreen.handleInput} gets every mouse and key event, and decides whether the screen has it. */
class ScreenInputHooks1710Test {
    private static final String DESC = "(Lnet/minecraft/client/gui/GuiScreen;Lnet/minecraft/client/gui/GuiScreen;)V", AT = "net/minecraft/client/gui/GuiScreen.func_146269_k()V#replace:";
    private ListedHooks hooks;

    @BeforeEach
    void list() throws ReflectiveOperationException {
        GameForTests.boot();
        InputHooks.SEEN.clear();
        InputHooks.take = InputHooks.fail = false;
        hooks = new ListedHooks("1.7.10", InputHooks.class).add(CoremodSitesInput.MOUSE, AT + "func_146274_d()V", InputHooks.class, "mouse", DESC)
                .add(CoremodSitesInput.KEY, AT + "func_146282_l()V", InputHooks.class, "key", DESC);
    }

    @AfterEach
    void unlist() throws ReflectiveOperationException {
        hooks.close();
    }

    /** Counts what reaches the screen's own methods. */
    private static class Counting extends GuiScreen {
        final List<String> got = new ArrayList<>();

        @Override
        public void handleMouseInput() {
            got.add("mouse");
        }

        @Override
        public void handleKeyboardInput() {
            got.add("key");
        }
    }

    @Test
    void anEventLetThroughReachesTheScreenOnce() {
        var gui = new Counting();
        gui.mcc$mouseClicked(5, 6, 0);
        gui.mcc$mouseScrolled(5, 6, 1);
        gui.mcc$keyTyped('a', 30);
        assertEquals(List.of("mouse 0 down", "mouse -1 up", "key 30 down"), InputHooks.SEEN);
        assertEquals(List.of("mouse", "mouse", "key"), gui.got);
    }

    @Test
    void anEventTheModTookDoesNotReachTheScreen() {
        InputHooks.take = true;
        var gui = new Counting();
        gui.mcc$mouseClicked(5, 6, 0);
        gui.mcc$mouseReleased(5, 6, 0);
        gui.mcc$keyTyped('a', 30);
        assertEquals(List.of("mouse 0 down", "mouse 0 up", "key 30 down"), InputHooks.SEEN);
        assertEquals(List.of(), gui.got);
    }

    /** The patched call stands inside the method: a failure after the screen had its event does not give it a second time. */
    @Test
    void aFailingHookDoesNotRepeatTheEvent() {
        InputHooks.fail = true;
        var gui = new Counting();
        assertThrows(IllegalStateException.class, () -> gui.mcc$mouseClicked(5, 6, 0));
        assertEquals(List.of("mouse"), gui.got);
    }

    /** What mods changed in GuiScreen.handleInput is not part of an override that does not call it. */
    @Test
    void anOverrideWithoutTheSuperCallIsNotPatched() {
        var gui = new Counting() {
            @Override
            public void handleInput() {}
        };
        gui.mcc$input.event(() -> gui.mcc$mouseClicked(5, 6, 0));
        gui.mcc$tick(() -> gui);
        assertEquals(List.of(), InputHooks.SEEN);
        assertEquals(List.of("mouse"), gui.got);
    }

    /** A screen of the game stands behind a plain old one: taken there means the game's screen does not get the event. */
    @Test
    void aScreenOfTheGameIsOfferedToo() {
        var view = new GuiScreen();
        assertFalse(view.mcc$offerMouse(5, 6, 0, true, 0), "let through");
        assertFalse(view.mcc$offerKey('a', 30, true));
        InputHooks.take = true;
        assertTrue(view.mcc$offerMouse(5, 6, 0, true, 0), "taken");
        assertTrue(view.mcc$offerKey('a', 30, true));
        assertEquals(4, InputHooks.SEEN.size());
    }

    /** A container window without keys of its own: the hook gets its keys, Escape among them, as it did when 1.7.10 read the keyboard. */
    @Test
    void aContainerWindowsKeysReachTheHook() throws ReflectiveOperationException {
        InputHooks.take = true;
        var screen = Allocated.of(LegacyContainerScreen.class);
        Allocated.set(screen, LegacyContainerScreen.class, "legacy", new HoverGui1710());
        Allocated.set(screen, LegacyContainerScreen.class, "keyPairing", new LegacyKeyPairing());
        assertTrue(screen.keyPressed(GLFW.GLFW_KEY_E, 0, 0));
        assertTrue(screen.charTyped('e', 0));
        assertTrue(screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0));
        assertEquals(List.of("key 18 down", "key 1 down"), InputHooks.SEEN);
    }
}
