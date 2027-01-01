package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.datafixers.util.Either;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import org.joml.Matrix4f;
import org.kylebeep.legacyconnector.v1_7_10.bridge.FontKeyPieces;
import org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyText;

/**
 * Tooltip lines that only a legacy font can draw. A mod that replaced {@code mc.fontRenderer} with its own (DragonAPI's delegate, which
 * draws text holding a font key with the font registered for it: ChromatiCraft's rune fonts) had its tooltip lines drawn by that font in
 * 1.7.10 ({@code GuiScreen.drawHoveringText}). The modern font cannot draw such fonts. A tooltip line whose legacy text has a font key
 * ({@link LegacyText#literal} tags it with the original text) is drawn by the legacy {@code mc.fontRenderer} instead, with that text, as
 * 1.7.10 drew it. Any other text the game draws (over the hotbar, a block tooltip, chat) comes through {@link #draw}. Without a replaced font renderer the line stays modern text (the key dropped).
 */
public final class LegacyFontLines {
    private LegacyFontLines() {}

    /** A tooltip line drawn by the legacy font renderer. */
    public record Line(String text) implements TooltipComponent {}

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterClientTooltipComponentFactoriesEvent e) -> e.register(Line.class, ClientLine::new));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(EventPriority.LOW, LegacyFontLines::onGather);
    }

    private static legacyconnector.v1_7_10.net.minecraft.client.gui.FontRenderer legacyFont() {
        try {
            var mc = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
            var font = mc == null ? null : mc.fontRenderer;
            return font == null || font == legacyconnector.v1_7_10.net.minecraft.client.gui.FontRenderer.INSTANCE ? null : font;
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    private static void onGather(RenderTooltipEvent.GatherComponents event) {
        var elements = event.getTooltipElements();
        if (legacyFont() == null) return;
        for (int i = 0; i < elements.size(); i++) {
            var left = elements.get(i).left();
            if (left.isEmpty()) continue;
            String original = LegacyText.fontKeyText(left.get());
            if (original != null) elements.set(i, Either.right(new Line(original)));
        }
    }

    /** Draws a text with a font key in it, that part by the legacy font renderer; null when it has none or the legacy renderer is the game's or failed. */
    public static Integer draw(Font game, FormattedCharSequence text, float x, float y, int color, boolean shadow, Matrix4f matrix, MultiBufferSource buffer,
            Font.DisplayMode mode, int background, int light) {
        List<FontKeyPieces> pieces = FontKeyPieces.of(text);
        LegacyFont1710 keyed = pieces == null ? null : keyedFont();
        if (keyed == null) return null;
        float pen = x;
        for (FontKeyPieces piece : pieces) {
            if (piece.key() == null || keyed.draw(piece.runs(), pen, y, color, shadow, matrix, buffer, light) == null) {
                game.drawInBatch(untagged(piece.text()), pen, y, color, shadow, matrix, buffer, mode, background, light);
                pen += game.width(untagged(piece.text()));
            } else pen += keyed.measure(piece.runs());
        }
        return (int) pen + (shadow ? 1 : 0);
    }

    /** The width {@link #draw} takes, or null as there. */
    public static Integer width(Font game, FormattedCharSequence text) {
        List<FontKeyPieces> pieces = FontKeyPieces.of(text);
        LegacyFont1710 keyed = pieces == null ? null : keyedFont();
        if (keyed == null) return null;
        int width = 0;
        for (FontKeyPieces piece : pieces) width += piece.key() == null ? game.width(piece.text()) : keyed.measure(piece.runs());
        return width;
    }

    /** The text without the font key's tag, so that drawing it does not come back here. */
    private static FormattedCharSequence untagged(FormattedCharSequence text) {
        return sink -> text.accept((index, style, codePoint) -> sink.accept(index, style.withInsertion(null), codePoint));
    }

    private static LegacyFont1710 keyedFont() {
        return LegacyFont1710.of(legacyFont()) instanceof LegacyFont1710 font ? font : null;
    }

    private static final class ClientLine implements ClientTooltipComponent {
        private final String text;

        ClientLine(Line line) {
            this.text = line.text();
        }

        @Override
        public int getHeight() {
            return 10;
        }

        @Override
        public int getWidth(Font font) {
            var legacy = legacyFont();
            try {
                return legacy != null ? legacy.getStringWidth(text) : font.width(LegacyText.stripLine(text));
            } catch (RuntimeException | LinkageError e) {
                return font.width(LegacyText.stripLine(text));
            }
        }

        @Override
        public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
            var legacy = legacyFont();
            if (legacy == null) {
                graphics.drawString(font, LegacyText.stripLine(text), x, y, -1, true);
                return;
            }
            RenderContext.beginGui(graphics);
            try {
                legacy.drawString(text, x, y, -1, true);
            } catch (RuntimeException | LinkageError e) {
                RenderContext.failed();
                RenderContext.end();
                graphics.drawString(font, LegacyText.stripLine(text), x, y, -1, true);
                return;
            }
            RenderContext.end();
        }
    }
}
