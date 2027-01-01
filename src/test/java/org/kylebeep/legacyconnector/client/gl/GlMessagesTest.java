package org.kylebeep.legacyconnector.client.gl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Each message of the driver once, with a count and who caused it. */
class GlMessagesTest {
    private static GlMessages.Place place(String mod, String frame) {
        return new GlMessages.Place(mod, List.of(frame));
    }

    @Test
    void messagesThatDifferInANumberAreOne() {
        GlMessages m = new GlMessages();
        for (int i = 0; i < 3; i++) m.add("HIGH", "ERROR", "api, id 1282: texture " + (100 + i) + " is not complete\n", () -> place("oldmod", "a.B.draw:5"));
        m.add("HIGH", "ERROR", "api, id 1281: GL_TEXTURE0 is not a level", () -> place("othermod", "c.D.draw:7"));
        assertEquals(2, m.size());
        String text = m.text();
        assertTrue(text.contains("HIGH ERROR, 3 times: api, id 1282: texture 100 is not complete\n  mod: oldmod\n    at a.B.draw:5\n"), text);
        assertEquals(text.indexOf("oldmod"), text.lastIndexOf("oldmod"), "the same place stands there once");
        assertEquals("GL_TEXTURE0 # vec4 0x1F", GlMessages.withoutNumbers("GL_TEXTURE0 17 vec4 0x1F"), "names keep their digits");
    }

    /** A new kind of message is told: a grave one is written down before the draw that may end the game. */
    @Test
    void aNewKindIsToldOnce() {
        GlMessages m = new GlMessages();
        assertTrue(m.add("HIGH", "CHECK", "input 3 has no buffer", () -> null));
        assertFalse(m.add("HIGH", "CHECK", "input 4 has no buffer", () -> null), "only the number differs");
        assertTrue(m.add("MEDIUM", "CHECK", "input 4 has no buffer", () -> null));
    }

    @Test
    void theGravestComeFirst() {
        GlMessages m = new GlMessages();
        m.add("NOTIFICATION", "OTHER", "note", () -> null);
        m.add("LOW", "PERFORMANCE", "slow", () -> null);
        m.add("HIGH", "UNDEFINED BEHAVIOR", "undefined", () -> null);
        m.add("HIGH", "ERROR", "error", () -> null);
        String t = m.text();
        assertTrue(t.indexOf(": error") < t.indexOf(": undefined") && t.indexOf(": undefined") < t.indexOf(": slow") && t.indexOf(": slow") < t.indexOf(": note"), t);
    }

    @Test
    void theListIsBounded() {
        GlMessages m = new GlMessages();
        for (int i = 0; i < GlMessages.MAX + 5; i++) {
            StringBuilder letters = new StringBuilder(); // digits would make them one
            for (int k = i; k >= 0; k = k / 26 - 1) letters.append((char) ('a' + k % 26));
            m.add("LOW", "OTHER", "kind " + letters, () -> null);
        }
        assertEquals(GlMessages.MAX, m.size());
        assertTrue(m.text().contains("5 messages of further kinds"), "what is left out is counted");
    }

    @Test
    void aMixinsMethodNamesItsMod() {
        assertEquals("othermod", GlCaller.ofMixin("handler$zab000$othermod$draw"));
        assertNull(GlCaller.ofMixin("handler$zab000$legacyconnector$draw"));
        assertNull(GlCaller.ofMixin("lambda$render$3"));
        assertTrue(GlCaller.skipped("org.lwjgl.opengl.GL11C") && !GlCaller.skipped("com.mojang.blaze3d.platform.GlStateManager"));
    }
}
