package org.kylebeep.legacyconnector.v1_16_5.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

/** 1.16 {@code Widget.queueNarration(delay)} and {@code nextNarration} (stage A1 rows send them to {@link ScreenFields1165}). */
class WidgetNarration1165Test {
    private static AbstractWidget widget() {
        return new AbstractWidget(0, 0, 10, 10, Component.empty()) {
            @Override
            protected void extractWidgetRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g, int x, int y, float t) {}

            @Override
            protected void updateWidgetNarration(NarrationElementOutput out) {}
        };
    }

    @Test
    void queueNarrationSetsTheTimeAfterTheDelay() {
        AbstractWidget w = widget();
        assertEquals(Long.MAX_VALUE, ScreenFields1165.nextNarration(w)); // nothing queued
        long before = net.minecraft.util.Util.getMillis();
        ScreenFields1165.queueNarration(w, 500);
        long at = ScreenFields1165.nextNarration(w);
        assertTrue(at >= before + 500 && at <= net.minecraft.util.Util.getMillis() + 500, "queued at " + at);
    }
}
