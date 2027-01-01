package testmod1122;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen;

/** A mod that stands in for the two calls of {@code GuiScreen.handleInput}, as a mixin's redirects do. */
public final class InputHooks {
    public static final List<String> SEEN = new ArrayList<>();
    public static boolean take;

    private InputHooks() {}

    public static void mouse(GuiScreen mixin, GuiScreen screen) throws IOException {
        SEEN.add("mouse");
        if (!take) screen.handleMouseInput();
    }

    public static void key(GuiScreen mixin, GuiScreen screen) throws IOException {
        SEEN.add("key");
        if (!take) screen.handleKeyboardInput();
    }
}
