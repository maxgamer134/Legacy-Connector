package org.kylepitcock.legacyconnector.loader.transform.mixin1201;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import org.junit.jupiter.api.Test;

/** A 1.19.2 injection into a GUI method that took a PoseStack follows the overload that takes a GuiGraphics in its place. */
class GraphicsOverload1201Test {
    private static final String PS = "Lcom/mojang/blaze3d/vertex/PoseStack;";
    private static final String GG = "Lnet/minecraft/client/gui/GuiGraphics;";

    @Test
    void poseStackBecomesGuiGraphics() {
        assertEquals("(" + GG + ")V", InjectionRepair.graphicsOverload("(" + PS + ")V", List.of("(" + GG + ")V"), true));
        assertEquals("(" + GG + "IIF)V", InjectionRepair.graphicsOverload("(" + PS + "IIF)V", List.of("(" + GG + "IIF)V", "(IIF)V"), true));
    }

    @Test
    void otherChangesAreNotThisRule() {
        assertNull(InjectionRepair.graphicsOverload("(" + PS + "I)V", List.of("(" + GG + "F)V"), true));
        assertNull(InjectionRepair.graphicsOverload("(" + PS + ")V", List.of("(" + GG + "I)V"), true));
        assertNull(InjectionRepair.graphicsOverload("(" + PS + ")V", List.of("(" + PS + ")V"), true));
        assertNull(InjectionRepair.graphicsOverload("(" + PS + ")I", List.of("(" + GG + ")V"), false));
    }
}
