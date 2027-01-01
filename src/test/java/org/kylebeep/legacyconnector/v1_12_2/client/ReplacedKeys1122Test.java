package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.client.settings.KeyBinding;
import net.minecraft.client.KeyMapping;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.input.ReplacedKeys.Presses;

/** 1.12.2 asked the binding that stands in the options' field, whoever put it there. */
class ReplacedKeys1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static class Toggled extends KeyBinding {
        boolean down;
        int presses;

        Toggled(String name) {
            super(name, 0, "key.categories.misc");
        }

        @Override
        public boolean isKeyDown() {
            return down;
        }

        @Override
        public boolean isPressed() {
            return presses-- > 0;
        }
    }

    /** The tick asks 1.7.10's options first, then 1.12.2's, where the game's own binding stands. */
    @Test
    void whatA1710ModHoldsIsNotLetGoHere() {
        var own = new KeyMapping("key.test.sneak_both", 0, "key.categories.misc");
        org.kylebeep.legacyconnector.core.input.ReplacedKeys.ask(org.kylebeep.legacyconnector.v1_7_10.client.ReplacedKeys1710.class, () -> true, () -> false, own, Presses.NONE, true);
        ReplacedKeys1122.ask(KeyBinding.mcc$vanilla(own), own, Presses.NONE, true);
        assertTrue(own.isDown());
    }

    /** A binding of a 1.12.2 mod that changes nothing stands beside one of a 1.7.10 mod that holds the key. */
    @Test
    void aBindingThatOnlyRepeatsLetsNothingGo() {
        var own = new KeyMapping("key.test.sneak_two_mods", 0, "key.categories.misc");
        org.kylebeep.legacyconnector.core.input.ReplacedKeys.ask(org.kylebeep.legacyconnector.v1_7_10.client.ReplacedKeys1710.class, () -> true, () -> false, own, Presses.NONE, true);
        ReplacedKeys1122.ask(new KeyBinding("key.test.repeats1122", 0, "key.categories.misc"), own, Presses.NONE, true);
        assertTrue(own.isDown());
    }

    @Test
    void theGameAsksTheBindingAModPutInTheField() {
        var own = new KeyMapping("key.test.sneak1122", 0, "key.categories.misc");
        var games = KeyBinding.mcc$vanilla(own);
        var mods = new Toggled("key.test.toggled1122");
        mods.down = true;
        ReplacedKeys1122.ask(mods, own, Presses.NONE, true);
        assertTrue(own.isDown());
        mods.presses = 2;
        ReplacedKeys1122.ask(mods, own, Presses.ALL, true);
        assertTrue(own.consumeClick() && own.consumeClick());
        assertFalse(own.consumeClick());
        ReplacedKeys1122.ask(games, own, Presses.NONE, true);
        assertFalse(own.isDown(), "the mod gave the key back while its own binding held it");
        own.setDown(true);
        ReplacedKeys1122.ask(games, own, Presses.NONE, true);
        assertTrue(own.isDown(), "the game's own binding changes nothing");
    }
}
