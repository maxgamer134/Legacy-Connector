package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.layers.Deadmau5EarsLayer;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** What {@code RenderPlayerEvent.Specials.Pre} hides, as {@code RenderPlayer.renderEquippedItems} of 1.7.10 read it. */
class HiddenSpecialsTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @AfterEach
    void reset() {
        HiddenSpecials.clear();
    }

    @Test
    void eachFlagHidesItsOwnPart() throws ReflectiveOperationException {
        var head = Allocated.of(CustomHeadLayer.class);
        var cape = Allocated.of(CapeLayer.class);
        var hand = Allocated.of(PlayerItemInHandLayer.class);
        var ears = Allocated.of(Deadmau5EarsLayer.class);
        HiddenSpecials.told(false, true, false, true);
        assertTrue(HiddenSpecials.hides(cape));
        assertFalse(HiddenSpecials.hides(head) || HiddenSpecials.hides(hand) || HiddenSpecials.hides(ears));
        HiddenSpecials.told(false, false, true, false);
        assertTrue(HiddenSpecials.hides(head) && HiddenSpecials.hides(hand));
        assertFalse(HiddenSpecials.hides(cape) || HiddenSpecials.hides(ears));
    }

    @Test
    void aCancelledEventHidesThemAllForThisPlayerOnly() throws ReflectiveOperationException {
        var cape = Allocated.of(CapeLayer.class);
        var ears = Allocated.of(Deadmau5EarsLayer.class);
        HiddenSpecials.told(true, true, true, true);
        assertTrue(HiddenSpecials.hides(cape) && HiddenSpecials.hides(ears));
        assertTrue(HiddenSpecials.takeRefused());
        assertFalse(HiddenSpecials.hides(cape) || HiddenSpecials.hides(ears), "the next player is drawn whole");
        assertFalse(HiddenSpecials.takeRefused());
    }
}
