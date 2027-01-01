package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.lwjgl.glfw.GLFW;

/** What a 1.12.2 mod types into the sign editor ({@code GuiEditSign.keyTyped}) arrives in the editor that is open. */
class SignEditorKeys1122Test {
    private static final class Editor extends Screen {
        List<String> log;

        private Editor() {
            super(Component.empty());
        }

        @Override
        public boolean keyPressed(int key, int scan, int modifiers) {
            log.add("key " + key);
            return true;
        }

        @Override
        public boolean charTyped(char c, int modifiers) {
            log.add("char " + c);
            return true;
        }

        @Override
        public void onClose() {
            log.add("closed");
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void keysAndTheButtonReachTheOpenEditor() throws Exception {
        var editor = Allocated.of(Editor.class);
        editor.log = new ArrayList<>();
        var view = Allocated.of(ModernScreens1122.EditSignView.class);
        Allocated.set(view, ModernScreens1122.EditSignView.class, "modern", editor);
        view.keyTyped('a', 30);
        view.keyTyped('\b', 14);
        view.keyTyped('\r', 28);
        view.keyTyped('\0', 200);
        view.keyTyped('\0', 208);
        assertEquals(List.of("char a", "key " + GLFW.GLFW_KEY_BACKSPACE, "key " + GLFW.GLFW_KEY_DOWN, "key " + GLFW.GLFW_KEY_UP, "key " + GLFW.GLFW_KEY_DOWN), editor.log);
        editor.log.clear();
        view.keyTyped((char) 27, 1);
        assertEquals(List.of("closed"), editor.log);
        view.actionPerformed(new GuiButton(1, 0, 0, "another"));
        assertEquals(List.of("closed"), editor.log);
        view.actionPerformed(new GuiButton(0, 0, 0, "Done"));
        assertEquals(List.of("closed", "closed"), editor.log);
    }
}
