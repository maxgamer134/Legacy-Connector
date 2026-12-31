package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen;
import legacyconnector.v1_7_10.org.lwjgl.input.Keyboard;
import legacyconnector.v1_7_10.org.lwjgl.input.Mouse;
import net.neoforged.fml.loading.FMLPaths;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;
import org.lwjgl.glfw.GLFW;

/** A screen with its own handleInput gets the keys of a tick after its mouse events, as 1.7.10's handleInput read the two queues. */
class LegacyScreenKeys1710Test {
    @BeforeAll
    static void boot(@TempDir Path dir) {
        GameForTests.boot();
        if (FMLPaths.GAMEDIR.get() == null) FMLPaths.loadAbsolutePaths(dir);
    }

    private final List<String> calls = new ArrayList<>();

    private class Plain extends GuiScreen {
        @Override
        public void handleMouseInput() {
            calls.add("mouse");
        }

        @Override
        public void handleKeyboardInput() {
            calls.add("key " + Keyboard.getEventKey() + (Keyboard.getEventKeyState() ? " down " : " up ") + (int) Keyboard.getEventCharacter());
        }
    }

    private final class Own extends Plain {
        @Override
        public void handleInput() {
            calls.add("input");
            super.handleInput();
        }
    }

    @Test
    void keysWaitForTheTickAndComeAfterTheMouse() {
        var screen = new Own();
        var host = new LegacyScreen(screen);
        try {
            host.keyPressed(GLFW.GLFW_KEY_LEFT, 0, 0);
            host.keyReleased(GLFW.GLFW_KEY_LEFT, 0, 0);
            host.keyPressed(GLFW.GLFW_KEY_E, 0, 0);
            host.charTyped('e', 0);
            host.mouseClicked(1, 1, 0);
            assertEquals(List.of(), calls, "the screen takes its input in the tick");
            screen.mcc$tick(() -> screen);
            // LWJGL 2: left is 203, E is 18
            assertEquals(List.of("input", "mouse", "key 203 down 0", "key 203 up 0", "key 18 down 101"), calls);
        } finally {
            Mouse.mcc$frameDrawn();
        }
    }

    @Test
    void aScreenWithoutItsOwnHandleInputGetsKeysAtOnce() {
        new LegacyScreen(new Plain()).keyPressed(GLFW.GLFW_KEY_LEFT, 0, 0);
        assertEquals(List.of("key 203 down 0"), calls);
    }
}
