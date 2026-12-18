package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;

/**
 * 1.16's {@code Component.visitSelf}: a component's own text, without its siblings (1.19 moved it to the component's contents,
 * {@code ComponentContents.visit}). {@code Component.visit} still visits the contents and then the siblings, as 1.16's did through {@code visitSelf}.
 */
public final class Text1165 {
    private Text1165() {}

    /** {@code visitSelf(consumer, style)}: the style is the one the caller already merged (1.16's {@code visit} passed {@code getStyle().applyTo(style)}). */
    public static <T> Optional<T> visitSelf(Component component, FormattedText.StyledContentConsumer<T> consumer, Style style) {
        return component.getContents().visit(consumer, style);
    }

    /** {@code visitSelf(consumer)}: the component's own text, unstyled. */
    public static <T> Optional<T> visitSelf(Component component, FormattedText.ContentConsumer<T> consumer) {
        return component.getContents().visit(consumer);
    }
}
