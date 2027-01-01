package org.kylebeep.legacyconnector.compat.top;

import java.util.function.UnaryOperator;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.client.ElementTextRender;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/** Turns The One Probe's texts into components. */
public final class TopText1122 {
    private TopText1122() {}

    /**
     * A probe text as a component: {@code {=x=}} switches to style class x, {@code {*key*}} is replaced by {@code translate(key)} and the
     * section-sign codes of 1.12 work as before.
     */
    public static Component component(String text, UnaryOperator<String> translate) {
        MutableComponent root = Component.empty();
        if (text == null || text.isEmpty()) return root;
        text = ElementTextRender.mcc$styled(text, key -> {
            try {
                String translated = translate == null ? null : translate.apply(key);
                return translated == null || translated.isEmpty() ? key : translated;
            } catch (RuntimeException e) {
                return key;
            }
        });
        Style style = Style.EMPTY;
        StringBuilder run = new StringBuilder();
        int i = 0;
        int n = text.length();
        while (i < n) {
            char c = text.charAt(i);
            if (c == '§' && i + 1 < n) {
                ChatFormatting f = ChatFormatting.getByCode(Character.toLowerCase(text.charAt(i + 1)));
                if (f != null) {
                    flush(root, run, style);
                    style = f == ChatFormatting.RESET ? Style.EMPTY : f.isColor() ? Style.EMPTY.applyFormat(f) : style.applyFormat(f);
                    i += 2;
                    continue;
                }
            }
            run.append(c);
            i++;
        }
        flush(root, run, style);
        return root;
    }

    private static void flush(MutableComponent root, StringBuilder run, Style style) {
        if (run.length() == 0) return;
        root.append(Component.literal(run.toString()).withStyle(style));
        run.setLength(0);
    }
}
