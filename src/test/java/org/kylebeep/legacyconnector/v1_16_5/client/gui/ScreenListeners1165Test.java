package org.kylebeep.legacyconnector.v1_16_5.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

/** 1.16's {@code Screen.addWidget} for listeners of every kind ({@link Gui1165#addWidget}). */
class ScreenListeners1165Test {
    @Test
    void aListenerWithNothingToNarrateGetsTheClicksOnly() {
        Screen screen = new Screen(Component.empty()) {};
        GuiEventListener plain = new GuiEventListener() {
            @Override
            public void setFocused(boolean focused) {}

            @Override
            public boolean isFocused() {
                return false;
            }
        };
        AbstractWidget widget = new AbstractWidget(0, 0, 10, 10, Component.empty()) {
            @Override
            protected void extractWidgetRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g, int x, int y, float t) {}

            @Override
            protected void updateWidgetNarration(NarrationElementOutput out) {}
        };
        assertSame(plain, Gui1165.addWidget(screen, plain));
        assertSame(widget, Gui1165.addWidget(screen, widget));
        assertEquals(List.of(plain, widget), screen.children());
        assertEquals(List.of(widget), screen.narratables);
        assertEquals(List.of(), screen.renderables);
    }
}
