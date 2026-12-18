package org.kylepitcock.legacyconnector.v1_12_2.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.kylepitcock.legacyconnector.mixin.FontAccess;
import org.kylepitcock.legacyconnector.v1_7_10.client.RenderContext;

/**
 * A modern font that draws and measures through a mod's 1.12 font renderer: the font Forge's {@code Item.getFontRenderer} gave a stack
 * for its tooltip and count. Styled text is handed over as the {@code §} codes 1.12 renderers read; line breaking stays the game's.
 */
public final class LegacyFont1122 extends Font {
    private static final Map<legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer, LegacyFont1122> FONTS = new WeakHashMap<>();
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Fonts");
    private static boolean warned;

    private final legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer legacy;

    private LegacyFont1122(Font game, legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer legacy) {
        super(((FontAccess) game).legacyconnector$fonts(), false);
        this.legacy = legacy;
    }

    /** The font of a hosted 1.12 item's stack, or null when the item draws in the game's font. */
    public static Font forItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer renderer = null;
        if (stack.getItem() instanceof org.kylepitcock.legacyconnector.v1_12_2.adapter.Legacy1122Item item) renderer = item.mcc$fontRenderer(stack);
        else if (stack.getItem() instanceof org.kylepitcock.legacyconnector.v1_12_2.adapter.Legacy1122BlockItem item) renderer = item.mcc$fontRenderer(stack);
        return of(renderer);
    }

    /** The modern font for a legacy renderer; null for none or the game's own, which the game's font already is. */
    public static Font of(legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer renderer) {
        if (renderer == null || renderer == legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer.mcc$INSTANCE) return null;
        Font game = Minecraft.getInstance().font;
        if (game == null) return null;
        synchronized (FONTS) {
            return FONTS.computeIfAbsent(renderer, r -> new LegacyFont1122(game, r));
        }
    }

    /** The legacy renderer behind this font. */
    public legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer legacy() {
        return legacy;
    }

    @Override
    public int drawInBatch(String text, float x, float y, int color, boolean dropShadow, Matrix4f matrix, MultiBufferSource buffer, DisplayMode mode,
            int backgroundColor, int light, boolean bidirectional) {
        Integer end = draw(text, x, y, color, dropShadow, matrix, buffer, light);
        return end != null ? end : super.drawInBatch(text, x, y, color, dropShadow, matrix, buffer, mode, backgroundColor, light, bidirectional);
    }

    @Override
    public int drawInBatch(FormattedCharSequence text, float x, float y, int color, boolean dropShadow, Matrix4f matrix, MultiBufferSource buffer,
            DisplayMode mode, int backgroundColor, int light) {
        Integer end = draw(legacyText(text), x, y, color, dropShadow, matrix, buffer, light);
        return end != null ? end : super.drawInBatch(text, x, y, color, dropShadow, matrix, buffer, mode, backgroundColor, light);
    }

    private Integer draw(String text, float x, float y, int color, boolean dropShadow, Matrix4f matrix, MultiBufferSource buffer, int light) {
        PoseStack pose = new PoseStack();
        pose.last().pose().set(matrix);
        RenderContext.beginWorld(pose, buffer, light, OverlayTexture.NO_OVERLAY);
        try {
            return legacy.drawString(text, x, y, color, dropShadow);
        } catch (RuntimeException | LinkageError e) {
            warn(e);
            return null;
        } finally {
            RenderContext.end();
        }
    }

    @Override
    public int width(String text) {
        return measure(text);
    }

    @Override
    public int width(FormattedText text) {
        return measure(legacyText(text));
    }

    @Override
    public int width(FormattedCharSequence text) {
        return measure(legacyText(text));
    }

    private int measure(String text) {
        try {
            return legacy.getStringWidth(text);
        } catch (RuntimeException | LinkageError e) {
            warn(e);
            return super.width(text);
        }
    }

    private void warn(Throwable e) {
        if (warned) return;
        warned = true;
        LOG.warn("A legacy item font ({}) failed; drawing that text in the game font", legacy.getClass().getName(), e);
    }

    /** Styled text as a 1.12 string: each change of style becomes {@code §r}, the colour code, then the style codes. */
    public static String legacyText(FormattedCharSequence text) {
        StringBuilder out = new StringBuilder();
        Style[] last = {Style.EMPTY};
        text.accept((index, style, codePoint) -> {
            if (!style.equals(last[0])) {
                out.append(codes(style));
                last[0] = style;
            }
            out.appendCodePoint(codePoint);
            return true;
        });
        return out.toString();
    }

    public static String legacyText(FormattedText text) {
        StringBuilder out = new StringBuilder();
        Style[] last = {Style.EMPTY};
        text.visit((style, part) -> {
            if (!style.equals(last[0])) {
                out.append(codes(style));
                last[0] = style;
            }
            out.append(part);
            return java.util.Optional.empty();
        }, Style.EMPTY);
        return out.toString();
    }

    private static String codes(Style style) {
        StringBuilder b = new StringBuilder("§r");
        TextColor color = style.getColor();
        ChatFormatting format = color == null ? null : ChatFormatting.getByName(color.serialize());
        if (format != null && format.isColor()) b.append('§').append(format.getChar());
        if (style.isObfuscated()) b.append("§k");
        if (style.isBold()) b.append("§l");
        if (style.isStrikethrough()) b.append("§m");
        if (style.isUnderlined()) b.append("§n");
        if (style.isItalic()) b.append("§o");
        return b.toString();
    }
}
