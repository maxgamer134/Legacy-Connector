package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Jade 11's BoxStyle semantics on the stand-in: one shared DEFAULT (border width 1) whose border colour new styles copy. */
class JadeBoxStyle1201Test {
    private final int before = JadeBoxStyle1201.DEFAULT.borderColor;

    @AfterEach
    void restore() {
        JadeBoxStyle1201.DEFAULT.borderColor = before;
    }

    @Test
    void defaultIsJade11sDefault() {
        assertEquals(1f, JadeBoxStyle1201.DEFAULT.borderWidth());
        assertEquals(0, JadeBoxStyle1201.DEFAULT.bgColor);
        assertFalse(JadeBoxStyle1201.DEFAULT.roundCorner);
        assertEquals(JadeBoxStyle1201.THEME, before, "no plugin set a border colour yet: the theme decides");
    }

    @Test
    void newStylesCopyTheDefaultBorderColour() {
        JadeBoxStyle1201.DEFAULT.borderColor = 0xFF555555; // what GregTech does with Util.make(BoxStyle.DEFAULT, ...)
        JadeBoxStyle1201 style = new JadeBoxStyle1201();
        assertEquals(0xFF555555, style.borderColor);
        assertEquals(0f, style.borderWidth());
    }
}
