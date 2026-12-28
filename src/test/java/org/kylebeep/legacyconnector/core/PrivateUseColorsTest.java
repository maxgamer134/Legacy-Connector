package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PrivateUseColorsTest {
    private static String triple(int r, int g, int b) {
        return "" + (char) (0xE700 + r) + (char) (0xE700 + g) + (char) (0xE700 + b);
    }

    @Test
    void tripleBecomesAColourAndLeavesNoBoxes() {
        String text = triple(255, 128, 0) + "Holy";
        assertTrue(PrivateUseColors.has(text));
        var c = PrivateUseColors.decode(text);
        assertEquals("Holy", c.getString());
        assertEquals(0xFF8000, c.getSiblings().get(0).getStyle().getColor().getValue());
    }

    @Test
    void aTripleTakenApartHasNoWidth() {
        String text = triple(255, 128, 0) + "Copper";
        assertEquals("Copper", PrivateUseColors.strip(text));
        assertFalse(PrivateUseColors.has(text.substring(0, 1)));
        assertEquals("\u00a70", PrivateUseColors.strip("\u00a70" + text.charAt(1)), "a book measures a formatting code and one character");
        assertEquals(0, new legacyconnector.v1_12_2.net.minecraft.client.gui.FontRenderer().getCharWidth(text.charAt(2)));
    }

    /** A recipe viewer's tooltip lines: as JEI 4 prefixed them (grey), a line without such a colour stays as it is, a null line is left out. */
    @Test
    void tooltipLinesOfARecipeViewer() {
        var lines = PrivateUseColors.components(java.util.Arrays.asList("\u00a77" + triple(255, 128, 0) + "Holy" + "\u00a7r II", null, "\u00a7aplain", ""));
        assertEquals(3, lines.size());
        assertEquals("Holy II", lines.get(0).getString());
        assertEquals(0xFF8000, lines.get(0).getSiblings().get(0).getStyle().getColor().getValue());
        assertEquals("\u00a7aplain", lines.get(1).getString());
        assertEquals("", lines.get(2).getString());
    }

    /** The unicode font reaches every part of a decoded text, and plain text in the game's font needs no component. */
    @Test
    void coloursKeepTheFontTheTextIsDrawnIn() {
        var uniform = net.minecraft.network.chat.Style.EMPTY.withFont(net.minecraft.resources.Identifier.withDefaultNamespace("uniform"));
        assertEquals(null, PrivateUseColors.styled("plain", net.minecraft.network.chat.Style.EMPTY));
        assertEquals(uniform.getFont(), PrivateUseColors.styled("plain", uniform).getStyle().getFont());
        java.util.List<net.minecraft.network.chat.Style> seen = new java.util.ArrayList<>();
        PrivateUseColors.styled("a" + triple(1, 2, 3) + "b", uniform).visit((style, text) -> {
            seen.add(style);
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        assertEquals(2, seen.size());
        for (var style : seen) assertEquals(uniform.getFont(), style.getFont());
        assertEquals(0x010203, seen.get(1).getColor().getValue());
    }

    @Test
    void sectionCodesStillWorkAndPlainTextIsUntouched() {
        assertFalse(PrivateUseColors.has("plain \u00a7a text"));
        assertEquals("a b", PrivateUseColors.decode("a \u00a7cb").getString());
    }
}
