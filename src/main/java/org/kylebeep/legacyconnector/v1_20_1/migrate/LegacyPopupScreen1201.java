package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.common.collect.ImmutableList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineLabel;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * 1.20.1's {@code net.minecraft.client.gui.screens.PopupScreen}: a title, the messages and a row of buttons, centred. 1.21.1 has another screen of
 * that name (built by a builder, over a background screen), which a subclass cannot extend.
 */
public class LegacyPopupScreen1201 extends Screen {
    private final Component message;
    private final ImmutableList<ButtonOption> options;
    private MultiLineLabel lines = MultiLineLabel.EMPTY;
    private int contentTop;

    public LegacyPopupScreen1201(Component title, List<Component> messages, ImmutableList<ButtonOption> buttons) {
        super(title);
        MutableComponent text = Component.empty();
        for (int i = 0; i < messages.size(); i++) {
            if (i > 0) text.append("\n\n");
            text.append(messages.get(i));
        }
        this.message = text;
        this.options = buttons;
    }

    @Override
    protected void init() {
        super.init();
        int buttonWidth = 0;
        for (ButtonOption option : options) buttonWidth = Math.max(buttonWidth, 40 + font.width(option.message));
        int step = buttonWidth + 10;
        int row = step * options.size();
        lines = MultiLineLabel.create(font, message, Math.max(1, Math.min(row, width - 20)));
        int textHeight = lines.getLineCount() * 9;
        contentTop = (height - textHeight) / 2;
        int x = (width - row) / 2 + 5;
        for (ButtonOption option : options) {
            addRenderableWidget(Button.builder(option.message, option.onPress).bounds(x, contentTop + textHeight + 18, buttonWidth, 20).build());
            x += step;
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(font, title, width / 2, contentTop - 18, -1);
        lines.renderCentered(graphics, width / 2, contentTop);
    }

    /** 1.20.1's {@code PopupScreen.ButtonOption}. */
    public static final class ButtonOption {
        final Component message;
        final Button.OnPress onPress;

        public ButtonOption(Component message, Button.OnPress onPress) {
            this.message = message;
            this.onPress = onPress;
        }
    }
}
