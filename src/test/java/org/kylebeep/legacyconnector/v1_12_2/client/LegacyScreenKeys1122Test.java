package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen;
import net.neoforged.fml.loading.FMLPaths;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;
import org.lwjgl.glfw.GLFW;

/** A screen with its own handleInput gets the keys of a tick after its mouse events, as 1.12.2's handleInput read the two queues. */
class LegacyScreenKeys1122Test {
    @BeforeAll
    static void boot(@TempDir Path dir) {
        GameForTests.boot();
        if (FMLPaths.GAMEDIR.get() == null) FMLPaths.loadAbsolutePaths(dir);
    }

    private final List<String> calls = new ArrayList<>();

    private class Plain extends GuiScreen {
        @Override
        public void handleMouseInput() throws IOException {
            calls.add("mouse");
        }

        @Override
        public void handleKeyboardInput() throws IOException {
            calls.add("key " + InputEvent1122.eventKey + (InputEvent1122.eventKeyState ? " down " : " up ") + (int) InputEvent1122.eventCharacter);
        }
    }

    private final class Own extends Plain {
        @Override
        public void handleInput() throws IOException {
            calls.add("input");
            super.handleInput();
        }
    }

    @Test
    void keysWaitForTheTickAndComeAfterTheMouse() {
        var screen = new Own();
        var host = new LegacyScreen1122(screen);
        host.keyPressed(GLFW.GLFW_KEY_LEFT, 0, 0);
        host.keyReleased(GLFW.GLFW_KEY_LEFT, 0, 0);
        host.keyPressed(GLFW.GLFW_KEY_E, 0, 0);
        host.charTyped('e', 0);
        host.mouseClicked(1, 1, 0);
        assertEquals(List.of(), calls, "the screen takes its input in the tick");
        screen.mcc$tick(() -> screen);
        // LWJGL 2: left is 203, E is 18
        assertEquals(List.of("input", "mouse", "key 203 down 0", "key 203 up 0", "key 18 down 101"), calls);
    }

    @Test
    void aScreenWithoutItsOwnHandleInputGetsKeysAtOnce() {
        new LegacyScreen1122(new Plain()).keyPressed(GLFW.GLFW_KEY_LEFT, 0, 0);
        assertEquals(List.of("key 203 down 0"), calls);
    }
}
