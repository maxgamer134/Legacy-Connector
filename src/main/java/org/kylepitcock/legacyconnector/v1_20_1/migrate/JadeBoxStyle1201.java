package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import snownee.jade.api.ui.BoxStyle;

/**
 * Jade 11's (1.20.1) {@code snownee.jade.api.ui.BoxStyle} and {@code IBoxStyle} as translated code sees them (lib-classes.tsv maps both names to this
 * class): a mutable style with public fields ({@code bgColor}, {@code borderColor}, {@code borderWidth}, {@code roundCorner}, {@code progressColor},
 * {@code progress}) and the shared {@link #DEFAULT} that plugins pass to {@code IElementHelper.progress} and {@code box}, and sometimes change
 * (GregTech sets its border colour). Jade 15 styles are themed and built from codecs, so a legacy style is handed to Jade as a copy of Jade 15's nested
 * box ({@link #toJade}) carrying what the legacy style says: background, border width, round corners, and the border colour once a plugin set one.
 *
 * <p>Not carried over: the box-level progress bar ({@code progressColor}, {@code progress}, {@code tag}), which Jade 15 draws from its theme's palette;
 * none of the surveyed plugins sets it.
 */
public class JadeBoxStyle1201 {
    /** A border colour no plugin has set: Jade's theme decides (Jade 11's default box had no colour of its own until the theme or a plugin set one). */
    static final int THEME = 0x00ABCDEF;

    public static final JadeBoxStyle1201 DEFAULT = new JadeBoxStyle1201();

    static {
        DEFAULT.borderWidth = 1;
    }

    public int bgColor;
    public int borderColor;
    public float borderWidth;
    public boolean roundCorner;
    public int progressColor;
    public float progress;
    private ResourceLocation tag;

    /** As Jade 11: transparent, no border width, the border colour of {@link #DEFAULT}. */
    public JadeBoxStyle1201() {
        this.borderColor = DEFAULT == null ? THEME : DEFAULT.borderColor;
    }

    public float borderWidth() {
        return borderWidth;
    }

    public void tag(ResourceLocation tag) {
        this.tag = tag;
    }

    /** Jade 11's own drawing: the background, then the border. */
    public void render(GuiGraphics graphics, float x, float y, float w, float h) {
        int x0 = Mth.floor(x), y0 = Mth.floor(y), x1 = Mth.floor(x + w), y1 = Mth.floor(y + h);
        if (bgColor != 0) graphics.fill(x0, y0, x1, y1, bgColor);
        int b = Math.max(0, Math.round(borderWidth));
        if (b > 0 && borderColor != THEME && borderColor != 0) {
            graphics.fill(x0, y0, x1, y0 + b, borderColor);
            graphics.fill(x0, y1 - b, x1, y1, borderColor);
            graphics.fill(x0, y0 + b, x0 + b, y1 - b, borderColor);
            graphics.fill(x1 - b, y0 + b, x1, y1 - b, borderColor);
        }
    }

    /** The Jade 15 style for this legacy one (a fresh copy each time: Jade 15 styles are shared). */
    public BoxStyle toJade() {
        BoxStyle base = BoxStyle.getNestedBox();
        if (!(base instanceof BoxStyle.GradientBorder nested)) return base;
        BoxStyle.GradientBorder g = nested.clone();
        g.bgColor = bgColor;
        g.borderWidth = borderWidth;
        if (borderColor != THEME) g.borderColor = new int[] {borderColor, borderColor, borderColor, borderColor};
        if (roundCorner) g.roundCorner = Boolean.TRUE;
        return g;
    }

    /** A legacy style, or a Jade 15 one a plugin already holds (both reach the helpers through Object-typed paths). */
    public static BoxStyle toJade(Object style) {
        if (style instanceof JadeBoxStyle1201 s) return s.toJade();
        if (style instanceof BoxStyle s) return s;
        return BoxStyle.getNestedBox();
    }
}
