package org.kylepitcock.legacyconnector.v1_12_2.client;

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

    @Test
    void theShadowPassIsDarkerAndDrawnFirst() {
        RecordingRenderer font = new RecordingRenderer();
        font.drawString("a", 0, 0, 0xFFFFFF, true);
        assertEquals(List.of("a:63,63,63", "a:255,255,255"), font.drawn);
    }

    @Test
    void stylesBecomeLegacyCodes() {
        Component text = Component.literal("a").append(Component.literal("b").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
        assertEquals("a§r§c§lb", LegacyFont1122.legacyText(text.getVisualOrderText()));
        assertEquals("a§r§c§lb", LegacyFont1122.legacyText((net.minecraft.network.chat.FormattedText) text));
    }
}
