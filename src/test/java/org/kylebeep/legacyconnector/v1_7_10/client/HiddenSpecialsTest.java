package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.entity.layers.ArrowLayer;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.layers.Deadmau5EarsLayer;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** What {@code RenderPlayerEvent.Specials.Pre} hides, as {@code RenderPlayer.renderEquippedItems} of 1.7.10 read it. */
class HiddenSpecialsTest {
    private RemotePlayer one;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void player() throws ReflectiveOperationException {
        one = Allocated.of(RemotePlayer.class);
    }

    @AfterEach
    void reset() {
        HiddenSpecials.clear(one);
    }

    @Test
    void eachFlagHidesItsOwnPart() throws ReflectiveOperationException {
        var head = Allocated.of(CustomHeadLayer.class);
        var cape = Allocated.of(CapeLayer.class);
        var hand = Allocated.of(PlayerItemInHandLayer.class);
        var ears = Allocated.of(Deadmau5EarsLayer.class);
        HiddenSpecials.told(one, false, true, false, true);
        assertTrue(HiddenSpecials.hides(cape, one));
        assertFalse(HiddenSpecials.hides(head, one) || HiddenSpecials.hides(hand, one) || HiddenSpecials.hides(ears, one));
        HiddenSpecials.told(one, false, false, true, false);
        assertTrue(HiddenSpecials.hides(head, one) && HiddenSpecials.hides(hand, one));
        assertFalse(HiddenSpecials.hides(cape, one) || HiddenSpecials.hides(ears, one));
    }

    @Test
    void aCancelledEventHidesThemAllForThisPlayerOnly() throws ReflectiveOperationException {
        var cape = Allocated.of(CapeLayer.class);
        var ears = Allocated.of(Deadmau5EarsLayer.class);
        var arrows = Allocated.of(ArrowLayer.class);
        HiddenSpecials.told(one, false, false, false, false);
        assertFalse(HiddenSpecials.hides(arrows, one), "no flag was for them");
        HiddenSpecials.told(one, true, true, true, true);
        assertTrue(HiddenSpecials.hides(cape, one) && HiddenSpecials.hides(ears, one) && HiddenSpecials.hides(arrows, one));
        assertTrue(HiddenSpecials.takeRefused(one));
        assertFalse(HiddenSpecials.hides(cape, one) || HiddenSpecials.hides(ears, one), "drawn whole the next time");
        assertFalse(HiddenSpecials.takeRefused(one));
    }

    /** What draws the first one's held item draws another player in between. */
    @Test
    void anotherPlayerDrawnInBetweenChangesNothing() throws ReflectiveOperationException {
        var cape = Allocated.of(CapeLayer.class);
        var other = Allocated.of(RemotePlayer.class);
        HiddenSpecials.told(one, false, true, false, true);
        HiddenSpecials.clear(other);
        assertFalse(HiddenSpecials.hides(cape, other));
        HiddenSpecials.told(other, false, true, true, true);
        assertFalse(HiddenSpecials.takeRefused(other));
        assertTrue(HiddenSpecials.hides(cape, one));
    }
}
