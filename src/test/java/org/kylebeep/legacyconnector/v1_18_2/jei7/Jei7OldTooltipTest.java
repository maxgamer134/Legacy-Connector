package org.kylebeep.legacyconnector.v1_18_2.jei7;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

/** A 1.14 to 1.16 category answers its tooltip with strings; JEI 19 reads text components. */
class Jei7OldTooltipTest {
    @Test
    void stringsBecomeComponentsAndComponentsStay() {
        Component kept = Component.literal("kept");
        List<Component> lines = Jei7.lines(List.of("old", kept));
        assertEquals("old", lines.get(0).getString());
        assertEquals(kept, lines.get(1));
        assertEquals(List.of(), Jei7.lines(null));
    }
}
