package org.kylebeep.legacyconnector.v1_16_5.client;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.resources.Identifier;

/**
 * Forward stage A1, 1.16's {@code Minecraft.selectMainFont(forceUnicode)}: the font manager renamed the default font to the uniform (unicode) one
 * for every font it made, or took the rename back. Mods switched it on around their own text and off again each frame. 1.19 dropped it (the
 * option is applied as a font filter, which rebuilds the glyphs). Here the game's two fonts ({@code font}, {@code fontFilterFishy}) look the default
 * font up as {@code minecraft:uniform} while it is on, the same rename, without touching the option.
 */
public final class MainFont1165 {
    private static final Map<Font, Function<Identifier, FontSet>> ORIGINAL = new IdentityHashMap<>();

    private MainFont1165() {
    }

    public static void selectMainFont(Minecraft minecraft, boolean forceUnicode) {
        select(minecraft.font, forceUnicode);
        select(minecraft.fontFilterFishy, forceUnicode);
    }

    static synchronized void select(Font font, boolean forceUnicode) {
        if (font == null) return;
        Function<Identifier, FontSet> original = ORIGINAL.computeIfAbsent(font, f -> f.fonts);
        font.fonts = forceUnicode ? renamed(original) : original;
    }

    static Function<Identifier, FontSet> renamed(Function<Identifier, FontSet> original) {
        return id -> original.apply(Minecraft.DEFAULT_FONT.equals(id) ? Minecraft.UNIFORM_FONT : id);
    }
}
