package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesInput1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ListedHooks;
import testmod1122.InputHooks;

/** 1.12.2's twin of the 1.7.10 test: the two calls in {@code GuiScreen.handleInput}, between Forge's events. */
class ScreenInputHooks1122Test {
    private static final String DESC = "(Lnet/minecraft/client/gui/GuiScreen;Lnet/minecraft/client/gui/GuiScreen;)V", AT = "net/minecraft/client/gui/GuiScreen.func_146269_k()V#replace:";

    @Test
    void theHookDecidesWhetherTheScreenHasTheEvent() throws ReflectiveOperationException {
        GameForTests.boot();
        InputHooks.SEEN.clear();
        InputHooks.take = false;
        List<String> got = new ArrayList<>();
        var gui = new GuiScreen() {
            @Override
            public void handleMouseInput() {
                got.add("mouse");
            }

            @Override
            public void handleKeyboardInput() {
                got.add("key");
            }
        };
        try (var hooks = new ListedHooks("1.12.2", InputHooks.class)) {
            hooks.add(CoremodSitesInput1122.MOUSE, AT + "func_146274_d()V", InputHooks.class, "mouse", DESC)
                    .add(CoremodSitesInput1122.KEY, AT + "func_146282_l()V", InputHooks.class, "key", DESC);
            gui.mcc$mouseClicked(5, 6, 0);
            gui.mcc$keyTyped('a', 30);
            assertEquals(List.of("mouse", "key"), got);
            InputHooks.take = true;
            gui.mcc$mouseClicked(5, 6, 0);
            gui.mcc$keyTyped('a', 30);
            assertEquals(List.of("mouse", "key"), got, "taken by the hook");
            assertEquals(List.of("mouse", "key", "mouse", "key"), InputHooks.SEEN);
        }
    }
}
