package org.kylebeep.legacyconnector.v1_16_5.client.gui;

import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.ShareToLanScreen;
import net.minecraft.network.chat.Component;

/**
 * 1.16's {@code ShareToLanScreen.modeButton} and {@code commandsButton}. They are cycle buttons now, which are no {@code Button}: the first time a mod
 * asks, a button that draws and presses the cycle button takes its place on the screen, so what the mod changes on it (shown, place, text) counts.
 */
public final class LanButton1165 extends Button {
    private final CycleButton<?> shown;
    private final int order;

    private LanButton1165(CycleButton<?> shown, int order) {
        super(shown.getX(), shown.getY(), shown.getWidth(), shown.getHeight(), shown.getMessage(), b -> {}, DEFAULT_NARRATION);
        this.shown = shown;
        this.order = order;
        this.active = shown.active;
        this.visible = shown.visible;
    }

    public static Button mode(ShareToLanScreen screen) {
        return button(screen, 0);
    }

    public static Button commands(ShareToLanScreen screen) {
        return button(screen, 1);
    }

    /** The button that stands for the screen's cycle button number {@code order}; null before the screen was laid out, as the field was. */
    private static Button button(ShareToLanScreen screen, int order) {
        int at = 0;
        for (GuiEventListener child : List.copyOf(screen.children())) {
            if (child instanceof LanButton1165 made) {
                if (made.order == order) return made;
                at++;
            } else if (child instanceof CycleButton<?> cycle && at++ == order) {
                LanButton1165 made = new LanButton1165(cycle, order);
                replace(screen.children, cycle, made);
                replace(screen.renderables, cycle, made);
                replace(screen.narratables, cycle, made);
                return made;
            }
        }
        return null;
    }

    private static <T> void replace(List<T> list, Object old, T made) {
        int i = list.indexOf(old);
        if (i >= 0) list.set(i, made);
    }

    @Override
    public void onPress() {
        shown.onPress();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return shown.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public Component getMessage() {
        return shown == null ? super.getMessage() : shown.getMessage();
    }

    @Override
    public void setMessage(Component message) {
        if (shown != null) shown.setMessage(message);
    }

    @Override
    protected void renderWidget(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        shown.setX(getX());
        shown.setY(getY());
        shown.setWidth(getWidth());
        shown.setHeight(getHeight());
        shown.setAlpha(alpha);
        shown.setFocused(isFocused());
        shown.active = active;
        shown.visible = visible;
        shown.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void updateWidgetNarration(NarrationElementOutput output) {
        shown.updateWidgetNarration(output);
    }
}
