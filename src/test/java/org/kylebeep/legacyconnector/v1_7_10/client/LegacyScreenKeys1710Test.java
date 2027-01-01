package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiTextField;
import legacyconnector.v1_7_10.org.lwjgl.input.Keyboard;
import legacyconnector.v1_7_10.org.lwjgl.input.Mouse;
import net.neoforged.fml.loading.FMLPaths;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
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

    /** Every key pressed and released, its character in between as GLFW sends it: one event with both, then the release. */
    @Test
    void everyKeyComesOnceWithItsCharacter() throws Exception {
        var expected = new TreeMap<String, List<String>>();
        var actual = new TreeMap<String, List<String>>();
        for (var key : Lwjgl2Keys.glfw().entrySet()) {
            String name = key.getValue();
            int glfw = key.getKey();
            char typed = Lwjgl2Keys.types(glfw, name);
            int code = Lwjgl2Keys.code(name) != null ? Lwjgl2Keys.code(name) : LegacyKeys.toLegacy(glfw);
            expected.put(name, List.of("key " + code + " down " + (int) (typed != 0 ? typed : Lwjgl2Keys.control(name)), "key " + code + " up 0"));
            calls.clear();
            var host = new LegacyScreen(new Plain());
            host.keyPressed(glfw, 0, 0);
            if (typed != 0) host.charTyped(typed, 0);
            host.keyReleased(glfw, 0, 0);
            actual.put(name, List.copyOf(calls));
        }
        assertEquals(expected, actual);
    }

    /** Alt, AltGr (Control and Alt together) and Control: the character some systems send is not a second event. */
    @Test
    void charactersWithControlAndAlt() {
        var host = new LegacyScreen(new Plain());
        int control = GLFW.GLFW_MOD_CONTROL, alt = GLFW.GLFW_MOD_ALT;
        host.keyPressed(GLFW.GLFW_KEY_Q, 0, control | alt);
        host.charTyped('@', control | alt);
        host.keyPressed(GLFW.GLFW_KEY_COMMA, 0, alt);
        host.charTyped(',', alt);
        host.keyPressed(GLFW.GLFW_KEY_SPACE, 0, control);
        host.charTyped(' ', control);
        host.keyPressed(GLFW.GLFW_KEY_C, 0, control);
        host.charTyped('c', control);
        host.keyPressed(GLFW.GLFW_KEY_C, 0, 0);
        host.charTyped('c', 0);
        assertEquals(List.of("key 16 down 64", "key 51 down 44", "key 57 down 32", "key 46 down 3", "key 46 down 99"), calls);
    }

    /** The keypad without NumLock types nothing: the key comes alone, once, before the next event. */
    @Test
    void aKeyWithoutItsCharacterComesAlone() {
        var host = new LegacyScreen(new Plain());
        host.keyPressed(GLFW.GLFW_KEY_KP_5, 0, 0);
        host.keyPressed(GLFW.GLFW_KEY_LEFT, 0, 0);
        host.keyReleased(GLFW.GLFW_KEY_KP_5, 0, 0);
        assertEquals(List.of("key 76 down 0", "key 203 down 0", "key 76 up 0"), calls);
    }

    /** A screen with a text field, as a mod writes it: what is typed arrives once, and the screen's own keys see the codes. */
    @Test
    void aTextFieldTakesTheKeypadAndTheComma() {
        var field = new GuiTextField(null, 0, 0, 100, 20);
        field.setFocused(true);
        var screen = new GuiScreen() {
            @Override
            public void keyTyped(char c, int key) {
                calls.add(key + " " + c);
                field.textboxKeyTyped(c, key);
            }
        };
        type(new LegacyScreen(screen));
        assertEquals("5,/<b", field.getText());
        assertEquals(List.of("76 5", "51 ,", "181 /", "167 <", "48 b"), calls);
    }

    private static void type(net.minecraft.client.gui.screens.Screen host) {
        Object[] typed = {GLFW.GLFW_KEY_KP_5, '5', GLFW.GLFW_KEY_COMMA, ',', GLFW.GLFW_KEY_KP_DIVIDE, '/', GLFW.GLFW_KEY_WORLD_1, '<', GLFW.GLFW_KEY_B, 'b'};
        for (int i = 0; i < typed.length; i += 2) {
            host.keyPressed((Integer) typed[i], 0, 0);
            host.charTyped((Character) typed[i + 1], 0);
            host.keyReleased((Integer) typed[i], 0, 0);
        }
    }

    /** The two hosts of container screens: the same typing, the same events. */
    @Test
    void containerScreensTypeTheSame() throws ReflectiveOperationException {
        var gui = new testmod1710.HoverGui1710() {
            @Override
            public void keyTyped(char c, int key) {
                calls.add(key + " " + c);
            }
        };
        var container = Allocated.of(LegacyContainerScreen.class);
        Allocated.set(container, LegacyContainerScreen.class, "legacy", gui);
        Allocated.set(container, LegacyContainerScreen.class, "customKeys", true);
        Allocated.set(container, LegacyContainerScreen.class, "keyPairing", new LegacyKeyPairing());
        type(container);
        assertEquals(List.of("76 5", "51 ,", "181 /", "167 <", "48 b"), calls);
        calls.clear();
        var hosted = Allocated.of(LegacyHostedScreen.class);
        Allocated.set(hosted, LegacyHostedScreen.class, "legacy", gui);
        Allocated.set(hosted, LegacyHostedScreen.class, "keyPairing", new LegacyKeyPairing());
        type(hosted);
        hosted.keyPressed(GLFW.GLFW_KEY_KP_ENTER, 0, 0);
        hosted.keyPressed(GLFW.GLFW_KEY_RIGHT_ALT, 0, 0);
        assertEquals(List.of("76 5", "51 ,", "181 /", "167 <", "48 b", "156 \r", "184 \0"), calls);
    }

    /** A focused field keeps Backspace from the container's own keys, now that it comes with its character. */
    @Test
    void aFocusedFieldReservesTheKeysItUses() {
        var field = new GuiTextField(null, 0, 0, 100, 20);
        field.setFocused(true);
        field.setText("ab");
        var screen = new GuiScreen() {
            @Override
            public void keyTyped(char c, int key) {
                field.textboxKeyTyped(c, key);
            }
        };
        assertEquals(true, screen.mcc$keyPressed('\b', 14));
        assertEquals("a", field.getText());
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
