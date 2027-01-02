package org.kylebeep.legacyconnector.v1_20_1.migrate;

import javax.annotation.Nullable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.MultiLineLabel;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Stands in for 1.20.1's {@code WarningScreen}. 1.21.1 lays the screen out with layouts and asks its subclasses for an abstract
 * {@code Layout addFooterButtons()}; a 1.20.1 subclass overrides {@code initButtons(int)} instead and places its buttons itself, below the message, so
 * it could not be created (the abstract method had no body). Same behaviour as 1.20.1: the title at (25, 30), the message wrapped to the screen width
 * less 100 and drawn from y 70 at twice the font's line height, the optional "do not show again" box under it, and {@code initButtons} called with the
 * message's height.
 */
public abstract class LegacyWarningScreen extends Screen {
    private final Component content;
    @Nullable
    private final Component check;
    private final Component narration;
    @Nullable
    protected LegacyCheckbox stopShowing;
    private MultiLineLabel message = MultiLineLabel.EMPTY;
    /** The screen to go back to, which 1.17 to 1.18.2 passed in; none from 1.19 on. */
    @Nullable
    private Screen previous;

    protected LegacyWarningScreen(Component title, Component content, Component narration) {
        this(title, content, null, narration);
    }

    protected LegacyWarningScreen(Component title, Component content, @Nullable Component check, Component narration) {
        super(title);
        this.content = content;
        this.check = check;
        this.narration = narration;
    }

    /** 1.18.2's {@code WarningScreen(title, content, check, narration, previous)}: closing it goes back to the previous screen. */
    protected LegacyWarningScreen(Component title, Component content, @Nullable Component check, Component narration, @Nullable Screen previous) {
        this(title, content, check, narration);
        this.previous = previous;
    }

    @Override
    public void onClose() {
        if (previous != null && minecraft != null) minecraft.setScreen(previous);
        else super.onClose();
    }

    /** Adds the screen's buttons; {@code yOffset} is the height of the message, as 1.20.1 passed it. */
    protected abstract void initButtons(int yOffset);

    @Override
    protected void init() {
        super.init();
        message = MultiLineLabel.create(font, content, width - 100);
        int textHeight = (message.getLineCount() + 1) * getLineHeight();
        if (check != null) {
            int checkWidth = font.width(check);
            stopShowing = new LegacyCheckbox(width / 2 - checkWidth / 2 - 8, 76 + textHeight, checkWidth + 24, 20, check, false);
            addRenderableWidget(stopShowing);
        }
        initButtons(textHeight);
    }

    @Override
    public Component getNarrationMessage() {
        return narration;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // 1.21.1's Screen.render draws the background first, then the widgets; the text goes between, as 1.20.1 drew it before super.render
        renderBackground(graphics, mouseX, mouseY, partialTick);
        renderTitle(graphics);
        message.renderLeftAligned(graphics, width / 2 - message.getWidth() / 2, 70, getLineHeight(), 0xFFFFFF);
        for (var renderable : renderables) {
            renderable.render(graphics, mouseX, mouseY, partialTick);
        }
    }

    /** 1.20.1's render called {@code renderBackground(graphics)}: a subclass's own one is what draws the background. */
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (!ClientCompat.ownOldBackground(this, graphics)) super.renderBackground(graphics, mouseX, mouseY, partialTick);
    }

    protected void renderTitle(GuiGraphics graphics) {
        graphics.drawString(font, title, 25, 30, 0xFFFFFF);
    }

    protected int getLineHeight() {
        return font.lineHeight * 2;
    }
}
