package org.kylebeep.legacyconnector.compat.top;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/** Turns The One Probe's texts into components, and flattens its layout tree into the lines Jade's tooltip is made of. */
public final class TopText1122 {
    private TopText1122() {}

    /** TOP's default colours for its style classes ({@code {=m=}} mod name, {@code {=n=}} name, {@code {=i=}} info, ...). */
    static Style styleOf(char code) {
        return switch (code) {
            case 'm' -> Style.EMPTY.applyFormat(ChatFormatting.BLUE).applyFormat(ChatFormatting.ITALIC);
            case 'n' -> Style.EMPTY.applyFormat(ChatFormatting.WHITE);
            case 'i' -> Style.EMPTY.applyFormat(ChatFormatting.WHITE);
            case 'I' -> Style.EMPTY.applyFormat(ChatFormatting.YELLOW);
            case 'w' -> Style.EMPTY.applyFormat(ChatFormatting.RED);
            case 'e' -> Style.EMPTY.applyFormat(ChatFormatting.RED).applyFormat(ChatFormatting.BOLD);
            case 'O' -> Style.EMPTY.applyFormat(ChatFormatting.RED).applyFormat(ChatFormatting.STRIKETHROUGH);
            case 'l' -> Style.EMPTY.applyFormat(ChatFormatting.GRAY);
            case 'o' -> Style.EMPTY.applyFormat(ChatFormatting.GREEN);
            case 'p' -> Style.EMPTY.applyFormat(ChatFormatting.GOLD);
            default -> Style.EMPTY;
        };
    }

    /**
     * A probe text as a component: {@code {=x=}} switches to style class x, {@code {*key*}} is replaced by {@code translate(key)} and the
     * section-sign codes of 1.12 work as before.
     */
    public static Component component(String text, UnaryOperator<String> translate) {
        MutableComponent root = Component.empty();
        if (text == null || text.isEmpty()) return root;
        Style base = Style.EMPTY;
        Style style = base;
        StringBuilder run = new StringBuilder();
        int i = 0;
        int n = text.length();
        while (i < n) {
            char c = text.charAt(i);
            if (c == '{' && i + 3 < n && text.charAt(i + 1) == '=') {
                int end = text.indexOf("=}", i + 2);
                if (end > i + 2) {
                    flush(root, run, style);
                    String code = text.substring(i + 2, end);
                    base = code.length() == 1 ? styleOf(code.charAt(0)) : Style.EMPTY;
                    style = base;
                    i = end + 2;
                    continue;
                }
            }
            if (c == '{' && i + 3 < n && text.charAt(i + 1) == '*') {
                int end = text.indexOf("*}", i + 2);
                if (end > i + 2) {
                    String key = text.substring(i + 2, end);
                    String translated = null;
                    try {
                        translated = translate == null ? null : translate.apply(key);
                    } catch (RuntimeException e) {
                        // keep the key
                    }
                    run.append(translated == null || translated.isEmpty() ? key : translated);
                    i = end + 2;
                    continue;
                }
            }
            if (c == '§' && i + 1 < n) {
                ChatFormatting f = ChatFormatting.getByCode(Character.toLowerCase(text.charAt(i + 1)));
                if (f != null) {
                    flush(root, run, style);
                    style = f == ChatFormatting.RESET ? base : f.isColor() ? base.applyFormat(f) : style.applyFormat(f);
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

    /**
     * Flattens a layout tree into tooltip lines: a vertical layout stacks its children, a horizontal one puts them on one line; a vertical child inside a
     * horizontal one contributes its first line to the current line and the rest below it.
     */
    public static List<List<TopNode>> flatten(TopNode node) {
        List<List<TopNode>> lines = new ArrayList<>();
        if (node == null) return lines;
        if (!(node instanceof TopNode.Layout layout)) {
            List<TopNode> one = new ArrayList<>();
            one.add(node);
            lines.add(one);
            return lines;
        }
        if (layout.vertical()) {
            for (TopNode child : layout.children()) lines.addAll(flatten(child));
            return lines;
        }
        List<TopNode> current = new ArrayList<>();
        lines.add(current);
        for (TopNode child : layout.children()) {
            List<List<TopNode>> sub = flatten(child);
            if (sub.isEmpty()) continue;
            current.addAll(sub.get(0));
            for (int k = 1; k < sub.size(); k++) {
                current = new ArrayList<>(sub.get(k));
                lines.add(current);
            }
        }
        lines.removeIf(List::isEmpty);
        return lines;
    }
}
