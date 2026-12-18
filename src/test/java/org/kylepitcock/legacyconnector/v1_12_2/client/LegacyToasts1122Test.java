package org.kylepitcock.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.AdvancementToast;
import legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.GuiToast;
import legacyconnector.v1_12_2.net.minecraft.client.gui.toasts.SystemToast;
import org.junit.jupiter.api.Test;

/** 1.12 vanilla toasts are shown as the modern toasts they are, unless a mod's subclass draws them itself. */
class LegacyToasts1122Test {
    /** A mod's toast that keeps the vanilla drawing. */
    static class PlainHint extends SystemToast {
        PlainHint() {
            super(Type.TUTORIAL_HINT, null, null);
        }
    }

    /** A mod's toast with its own drawing. */
    static class OwnDrawing extends SystemToast {
        OwnDrawing() {
            super(Type.TUTORIAL_HINT, null, null);
        }

        @Override
        public Visibility draw(GuiToast toastGui, long delta) {
            return Visibility.HIDE;
        }
    }

    @Test
    void vanillaToastsAreModern() {
        assertTrue(LegacyToasts1122.drawnByLayer(SystemToast.class));
        assertTrue(LegacyToasts1122.drawnByLayer(AdvancementToast.class));
        assertTrue(LegacyToasts1122.drawnByLayer(PlainHint.class));
    }

    @Test
    void ownDrawingStaysTheMods() {
        assertFalse(LegacyToasts1122.drawnByLayer(OwnDrawing.class));
    }

    @Test
    void systemToastIsOneModernToastFoundByKind() {
        var legacy = new PlainHint();
        var modern = LegacyToasts1122.modernOf(legacy);
        assertSame(legacy.mcc$modern(), modern);
        assertSame(SystemToast.mcc$modernClass(), modern.getClass());
        assertEquals(SystemToast.Type.TUTORIAL_HINT, ((net.minecraft.client.gui.components.toasts.Toast) modern).getToken());
        assertSame(legacy, SystemToast.mcc$owner(modern));
    }
}
