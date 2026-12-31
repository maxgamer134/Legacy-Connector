package org.kylebeep.legacyconnector.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

/** The widgets of a screen follow the legacy button list while the screen is open, not only at its init events. */
class LateButtonsTest {
    private static final class Widget extends AbstractWidget implements LegacyWidgets.Added {
        final Object view, button;

        Widget(Object view, Object button) {
            super(0, 0, 10, 10, Component.empty());
            this.view = view;
            this.button = button;
        }

        @Override
        public boolean mcc$shown() {
            return true;
        }

        @Override
        public Object mcc$button() {
            return button;
        }

        @Override
        public Object mcc$view() {
            return view;
        }

        @Override
        public void mcc$inRow() {
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
        }
    }

    private final List<GuiEventListener> children = new ArrayList<>();
    private final List<Renderable> renderables = new ArrayList<>();
    private final List<NarratableEntry> narratables = new ArrayList<>();
    private final Object view = new Object();

    private void frame(List<?> buttons) {
        LegacyWidgets.follow(children, renderables, narratables, null, view, buttons, b -> b.equals("own") ? null : new Widget(view, b));
    }

    private List<Object> shown() {
        assertEquals(children, renderables);
        assertEquals(children, narratables);
        return children.stream().filter(c -> ((Widget) c).view == view).map(c -> ((Widget) c).button).toList();
    }

    @Test
    void aButtonAddedWhileTheScreenIsOpenIsShownOnce() {
        List<Object> buttons = new ArrayList<>(List.of("own"));
        frame(buttons);
        assertEquals(List.of(), shown());
        buttons.add("late");
        frame(buttons);
        Object made = children.get(0);
        frame(buttons);
        assertEquals(List.of("late"), shown());
        assertEquals(made, children.get(0));
    }

    @Test
    void aButtonTakenOutOfTheListGoes() {
        List<Object> buttons = new ArrayList<>(List.of("a", "b"));
        frame(buttons);
        buttons.remove("a");
        frame(buttons);
        assertEquals(List.of("b"), shown());
    }

    @Test
    void theWidgetsOfAnotherViewStay() {
        Widget other = new Widget(new Object(), "x");
        children.add(other);
        renderables.add(other);
        narratables.add(other);
        frame(List.of("a"));
        frame(List.of());
        assertEquals(List.of(other), children);
        assertEquals(List.of(), shown());
    }
}
