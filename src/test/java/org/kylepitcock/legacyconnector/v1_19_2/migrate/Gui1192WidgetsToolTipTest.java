package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

/** 1.19.2 widget tooltips: a translated widget's own renderToolTip is found on it and on its subclasses; vanilla widgets have none. */
class Gui1192WidgetsToolTipTest {
    abstract static class ModButton extends Button {
        ModButton() {
            super(0, 0, 1, 1, Component.empty(), b -> {}, DEFAULT_NARRATION);
        }

        public void renderToolTip(PoseStack pose, int mouseX, int mouseY) {
        }
    }

    abstract static class ModButtonChild extends ModButton {
    }

    abstract static class PlainModButton extends Button {
        PlainModButton() {
            super(0, 0, 1, 1, Component.empty(), b -> {}, DEFAULT_NARRATION);
        }
    }

    @Test
    void findsTheOverrideOfATranslatedClass() {
        assertTrue(Gui1192Widgets.hasLegacyToolTip(ModButton.class));
        assertTrue(Gui1192Widgets.hasLegacyToolTip(ModButtonChild.class), "inherited from a translated class");
        assertFalse(Gui1192Widgets.hasLegacyToolTip(PlainModButton.class));
        assertFalse(Gui1192Widgets.hasLegacyToolTip(Button.class));
        assertFalse(Gui1192Widgets.hasLegacyToolTip(LegacyButton1192.class), "the layer's button runs its OnTooltip itself");
    }
}
