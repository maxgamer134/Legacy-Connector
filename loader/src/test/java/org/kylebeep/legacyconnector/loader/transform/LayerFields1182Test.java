package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** MCA's mixin adds its listener to {@code Gui.chatListeners}, which the layer puts back: its shadow must not drop the injector. */
class LayerFields1182Test {
    @Test
    void theGuisChatListenersCountAsPresent() {
        assertTrue(Mixin1201.PUT_BACK_FIELDS.contains("net/minecraft/client/gui/Gui.chatListeners:Ljava/util/Map;"));
    }
}
