package testmod1710;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen;
import legacyconnector.v1_7_10.org.lwjgl.input.Keyboard;
import legacyconnector.v1_7_10.org.lwjgl.input.Mouse;

/** A mod that stands in for the two calls of {@code GuiScreen.handleInput}, as a mixin's redirects do: its own event first, then the call unless it took the event. */
public final class InputHooks {
    public static final List<String> SEEN = new ArrayList<>();
    public static boolean take, fail;

    private InputHooks() {}

    public static void mouse(GuiScreen mixin, GuiScreen screen) {
        SEEN.add("mouse " + Mouse.getEventButton() + (Mouse.getEventButtonState() ? " down" : " up"));
        if (!take) screen.handleMouseInput();
        if (fail) throw new IllegalStateException("made up");
    }

    public static void key(GuiScreen mixin, GuiScreen screen) {
        SEEN.add("key " + Keyboard.getEventKey() + (Keyboard.getEventKeyState() ? " down" : " up"));
        if (!take) screen.handleKeyboardInput();
    }
}
