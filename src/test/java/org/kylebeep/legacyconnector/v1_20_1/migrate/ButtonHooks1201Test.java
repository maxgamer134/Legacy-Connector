package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** The row of 1.20.1's widgets sheet for each sprite of a button; another widget's sprite is no cut of that sheet. */
class ButtonHooks1201Test {
    @Test
    void eachStateOfAButtonHasItsRow() {
        assertEquals(46, ButtonHooks1201.v(Identifier.withDefaultNamespace("widget/button_disabled")));
        assertEquals(66, ButtonHooks1201.v(Identifier.withDefaultNamespace("widget/button")));
        assertEquals(86, ButtonHooks1201.v(Identifier.withDefaultNamespace("widget/button_highlighted")));
    }

    @Test
    void aSliderKeepsItsSprite() {
        Identifier slider = Identifier.withDefaultNamespace("widget/slider");
        assertEquals(slider, ButtonHooks1201.sheet(slider));
    }
}
