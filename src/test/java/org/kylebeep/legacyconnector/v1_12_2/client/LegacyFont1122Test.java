package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

/** A mod's font renderer that overrides how characters are drawn runs through 1.12's character loop; styled text reaches it as § codes. */
class LegacyFont1122Test {
    /** Records each character and the colour it was drawn in; a marker character switches the colour to red, as mods' renderers do. */
    static final class RecordingRenderer extends FontRenderer {
        final List<String> drawn = new ArrayList<>();
        private float r = -1, g, b;

        @Override
        public void setColor(float red, float green, float blue, float alpha) {
            super.setColor(red, green, blue, alpha);
            r = red;
            g = green;
            b = blue;
        }

        @Override
        public float renderChar(char ch, boolean italic) {
            if (ch == '') {
                setColor(1, 0, 0, 1);
                return 0;
            }
            drawn.add(ch + ":" + Math.round(r * 255) + "," + Math.round(g * 255) + "," + Math.round(b * 255) + (italic ? "i" : ""));
            return 6;
        }
    }

    @Test
    void overriddenCharactersAreDrawnOneByOneWithTheirColours() {
        RecordingRenderer font = new RecordingRenderer();
        int end = font.drawString("a§cbc§od§re", 10, 0, 0xFFFFFF, false);
        // white a, §c (255,85,85) b, the marker's red c, §o italic d, §r back to the run's white e
        assertEquals(List.of("a:255,255,255", "b:255,85,85", "c:255,0,0", "d:255,0,0i", "e:255,255,255"), font.drawn);
        assertEquals(10 + 5 * 6, end);
    }

    /** Every character 6 wide. */
    static class Wide extends FontRenderer {
        @Override
        public int getCharWidth(char c) {
            return 6;
        }
    }

    @Test
    void aTextIsBrokenIntoOneTextWithLineBreaks() {
        var font = new Wide();
        assertEquals("§cDraw it\n§con", font.wrapFormattedStringToWidth("§cDraw it on", 45), "at the last blank, the colour goes on");
        assertEquals("abcd", font.wrapFormattedStringToWidth("abcd", 24), "fits");
        assertEquals("ab\ncd", font.wrapFormattedStringToWidth("abcd", 12), "no blank");
        assertEquals(List.of("§cDraw it", "§con"), font.listFormattedStringToWidth("§cDraw it on", 45));
        assertEquals(List.of("a", "", "b"), font.listFormattedStringToWidth("a\n\nb", 45));
        assertEquals(List.of("a"), font.listFormattedStringToWidth("a\n", 45), "no line after the last break");
        assertEquals(List.of("", "a"), font.listFormattedStringToWidth("a", 3), "narrower than a character");
    }

    /** The drawing of split text asks for the lines here: a mod's own way to break text is used. */
    @Test
    void aRendererThatBreaksTextItself() {
        var font = new Wide() {
            @Override
            public String wrapFormattedStringToWidth(String text, int width) {
                return text.replace('|', '\n');
            }
        };
        assertEquals(List.of("ab", "cd"), font.listFormattedStringToWidth("ab|cd", 500));
        assertEquals(2 * font.FONT_HEIGHT, font.getWordWrappedHeight("ab|cd", 500));
    }

    @Test
    void theShadowPassIsDarkerAndDrawnFirst() {
        RecordingRenderer font = new RecordingRenderer();
        font.drawString("a", 0, 0, 0xFFFFFF, true);
        assertEquals(List.of("a:63,63,63", "a:255,255,255"), font.drawn);
    }

    @Test
    void stylesBecomeLegacyCodes() {
        Component text = Component.literal("a").append(Component.literal("b").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
        assertEquals("a§r§c§lb", org.kylebeep.legacyconnector.core.FontRuns.text(text.getVisualOrderText()));
        assertEquals("a§r§c§lb", org.kylebeep.legacyconnector.core.FontRuns.text((net.minecraft.network.chat.FormattedText) text));
    }

    @Test
    void aRunsOwnColourReachesEachCharacter() {
        RecordingRenderer font = new RecordingRenderer();
        Component line = Component.literal("a").append(Component.literal("b").withColor(0xFF8000));
        int pen = 0;
        for (var run : org.kylebeep.legacyconnector.core.FontRuns.of(line.getVisualOrderText())) pen = font.drawString(run.text(), pen, 0, run.color(-1), false);
        assertEquals(List.of("a:255,255,255", "b:255,128,0"), font.drawn);
        assertEquals(12, pen);
    }

    /** A renderer that draws its glyphs itself (glBegin over its own sheet) draws them in the GL colour: the text's. */
    @Test
    void theTextColourIsTheGlColour() {
        java.nio.FloatBuffer seen = java.nio.FloatBuffer.allocate(4);
        new legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer() {
            @Override
            public float renderChar(char ch, boolean italic) {
                org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.currentColor(seen);
                return 6;
            }
        }.drawString("a", 0, 0, 0xFF0000, false);
        assertEquals(1.0F, seen.get(0));
        assertEquals(0.0F, seen.get(1));
    }
}
