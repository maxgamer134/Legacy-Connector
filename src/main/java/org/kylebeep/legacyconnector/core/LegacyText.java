package org.kylebeep.legacyconnector.core;

import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

/** Text of the versions that kept a stack's name and lore as plain strings with section-sign codes (up to 1.12.2). */
public final class LegacyText {
    private static final ChatFormatting[] FORMATS = {ChatFormatting.OBFUSCATED, ChatFormatting.BOLD, ChatFormatting.STRIKETHROUGH,
            ChatFormatting.UNDERLINE, ChatFormatting.ITALIC};

    private LegacyText() {}

    private static final String CODES = "0123456789abcdefklmnor";

    /** The text with every unknown code as the one for white, which is what the old font made of it (styles ended too); the game's font leaves it out. */
    public static String knownCodes(String text) {
        StringBuilder out = null;
        for (int i = text.indexOf('\u00a7'); i >= 0 && i + 1 < text.length(); i = text.indexOf('\u00a7', i + 2)) {
            if (CODES.indexOf(Character.toLowerCase(text.charAt(i + 1))) >= 0) continue;
            if (out == null) out = new StringBuilder(text);
            out.setCharAt(i + 1, 'f');
        }
        return out == null ? text : out.toString();
    }

    /** The colour the old font had set when it was done with a text: that of its last colour code ({@code palette}), or its own after none or a reset. */
    public static int colorAfter(String text, int argb, int[] palette) {
        int color = argb;
        for (int i = text.indexOf('\u00a7'); i >= 0 && i + 1 < text.length(); i = text.indexOf('\u00a7', i + 2)) {
            int code = CODES.indexOf(Character.toLowerCase(text.charAt(i + 1)));
            if (code < 16) color = argb & 0xFF000000 | palette[code < 0 ? 15 : code] & 0xFFFFFF;
            else if (code == 21) color = argb;
        }
        return color;
    }

    private static final String RESET = ChatFormatting.RESET.toString();

    /** What the old font drew after a reset code: neither tilted nor coloured, whatever stood before it. */
    private static final Style AFTER_RESET = Style.EMPTY.withItalic(false).withColor(ChatFormatting.WHITE);

    /**
     * An old name or lore line, codes included. The old game put its own codes for a renamed item's tilt and a rarity's colour in front of the text, so a reset
     * code in it ended them too, and mods start names with one to have them straight. The game's font goes back to the tilt instead: the part from the
     * first reset code on says itself that it is straight and white. {@link #of} gives the same string back.
     */
    public static MutableComponent text(String old) {
        int reset = old.indexOf(RESET);
        int upper = old.indexOf("\u00a7R");
        if (reset < 0 || upper >= 0 && upper < reset) reset = upper;
        if (reset < 0) return Component.literal(old);
        MutableComponent rest = Component.literal(old.substring(reset)).withStyle(AFTER_RESET);
        return reset == 0 ? rest : Component.literal(old.substring(0, reset)).append(rest);
    }

    /** The text as the old string: styles become section-sign codes, a colour the nearest of the 16. Unstyled text comes back as it is, codes included. */
    public static String of(Component text) {
        StringBuilder out = new StringBuilder();
        Style[] active = {Style.EMPTY};
        text.visit((style, run) -> {
            if (!run.isEmpty()) {
                if (!run.regionMatches(true, 0, RESET, 0, RESET.length())) change(active[0], style, out); // a reset in the text says it all
                active[0] = style;
                out.append(run);
            }
            return Optional.empty();
        }, Style.EMPTY);
        return out.toString();
    }

    private static void change(Style from, Style to, StringBuilder out) {
        ChatFormatting was = colour(from.getColor()), now = colour(to.getColor());
        boolean restart = was != now;
        for (ChatFormatting f : FORMATS) restart |= has(from, f) && !has(to, f);
        if (restart) out.append(now == null ? ChatFormatting.RESET : now); // a colour code ends the formats before it
        for (ChatFormatting f : FORMATS) if (has(to, f) && (restart || !has(from, f))) out.append(f);
    }

    private static boolean has(Style style, ChatFormatting format) {
        return switch (format) {
            case OBFUSCATED -> style.isObfuscated();
            case BOLD -> style.isBold();
            case STRIKETHROUGH -> style.isStrikethrough();
            case UNDERLINE -> style.isUnderlined();
            default -> style.isItalic();
        };
    }

    private static ChatFormatting colour(TextColor colour) {
        if (colour == null) return null;
        ChatFormatting best = null;
        int distance = Integer.MAX_VALUE;
        for (ChatFormatting f : ChatFormatting.values()) {
            if (!f.isColor()) continue;
            int r = (f.getColor() >> 16 & 255) - (colour.getValue() >> 16 & 255), g = (f.getColor() >> 8 & 255) - (colour.getValue() >> 8 & 255),
                    b = (f.getColor() & 255) - (colour.getValue() & 255);
            int d = r * r + g * g + b * b;
            if (d < distance) {
                distance = d;
                best = f;
            }
        }
        return best;
    }
}
