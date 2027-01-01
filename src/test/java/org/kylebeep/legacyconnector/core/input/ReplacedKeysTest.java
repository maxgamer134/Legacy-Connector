package org.kylebeep.legacyconnector.core.input;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.ToggleKeyMapping;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.input.ReplacedKeys.Presses;

/** A key of the game while a mod's binding stands in its place, and after the mod gave it back. */
class ReplacedKeysTest {
    /** Two of those who ask, as 1.7.10 and 1.12.2 do, one after the other in every tick. */
    private static final Class<?> A = ReplacedKeysTest.class, B = Object.class;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static void held(KeyMapping own, boolean down) {
        ReplacedKeys.ask(A, () -> down, () -> false, own, Presses.NONE, true);
    }

    @Test
    void aKeyGivenBackIsAsTheHandHoldsIt() {
        var own = new KeyMapping("key.test.given_back", 0, "key.categories.misc");
        held(own, true);
        ReplacedKeys.own(A, own, true, k -> false);
        assertFalse(own.isDown(), "nobody holds it");
        held(own, false);
        ReplacedKeys.own(A, own, true, k -> true);
        assertTrue(own.isDown(), "the player holds it");
        ReplacedKeys.own(A, own, true, k -> false);
        assertTrue(own.isDown(), "given back once, then the game's key events decide");
    }

    @Test
    void aKeyNoModReplacedIsLeftAlone() {
        var own = new KeyMapping("key.test.never_replaced", 0, "key.categories.misc");
        own.setDown(true);
        ReplacedKeys.own(A, own, true, k -> false);
        assertTrue(own.isDown());
    }

    @Test
    void aKeyIsGivenBackAfterTheScreen() {
        var own = new KeyMapping("key.test.behind_a_screen", 0, "key.categories.misc");
        held(own, true);
        ReplacedKeys.own(A, own, false, k -> false);
        assertTrue(own.isDown(), "a screen is open");
        ReplacedKeys.own(A, own, true, k -> false);
        assertFalse(own.isDown());
    }

    @Test
    void aKeySetToToggleIsLetGoToo() {
        var own = new ToggleKeyMapping("key.test.toggled_back", 0, "key.categories.misc", () -> true);
        held(own, true);
        assertTrue(own.isDown());
        ReplacedKeys.own(A, own, true, k -> false);
        assertFalse(own.isDown());
    }

    @Test
    void theOtherVersionsOwnKeyLetsNothingGo() {
        var own = new KeyMapping("key.test.two_versions", 0, "key.categories.misc");
        held(own, true);
        ReplacedKeys.own(B, own, true, k -> false);
        assertTrue(own.isDown(), "only the version whose mod holds the key gives it back");
        ReplacedKeys.own(A, own, true, k -> false);
        assertFalse(own.isDown());
    }
}
