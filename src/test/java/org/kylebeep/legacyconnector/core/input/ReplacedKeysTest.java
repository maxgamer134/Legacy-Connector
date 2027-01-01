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

    /** One tick of two versions: what each binding says, and whether the player's hand is on the key. */
    private static boolean tick(KeyMapping own, boolean first, boolean second, boolean hand) {
        ReplacedKeys.ask(A, () -> first, () -> false, own, Presses.NONE, true, k -> hand);
        ReplacedKeys.ask(B, () -> second, () -> false, own, Presses.NONE, true, k -> hand);
        return own.isDown();
    }

    @Test
    void aBindingThatRepeatsTheHandUndoesNoOther() {
        var own = new KeyMapping("key.test.both_replaced", 0, "key.categories.misc");
        for (int i = 0; i < 2; i++) { // every tick anew
            assertTrue(tick(own, true, false, false), "the first holds it");
            assertTrue(tick(own, false, true, false), "the second holds it");
            assertFalse(tick(own, false, true, true), "the first takes the player's press away");
            assertFalse(tick(own, true, false, true), "the second does");
            assertTrue(tick(own, true, true, true), "both repeat the hand");
            assertFalse(tick(own, false, false, false));
        }
    }

    @Test
    void whatTheOtherSaysCountsWhenOneIsGivenBack() {
        var own = new KeyMapping("key.test.one_of_two_back", 0, "key.categories.misc");
        tick(own, true, true, false);
        ReplacedKeys.own(A, own, true, k -> false);
        assertTrue(own.isDown(), "the second still holds it");
        ReplacedKeys.own(B, own, true, k -> false);
        assertFalse(own.isDown(), "the hand again");
        tick(own, true, false, false);
        ReplacedKeys.own(A, own, true, k -> false);
        assertFalse(own.isDown(), "the second repeats the hand");
    }

    /** A binding of a mod that asks the one it took the place of: that is what the player does, not what the other mod holds. */
    @Test
    void theGamesBindingBehindAModsSaysWhatTheHandDoes() {
        var own = new KeyMapping("key.test.asks_the_games", 0, "key.categories.misc");
        for (boolean first : new boolean[] {true, false}) {
            ReplacedKeys.ask(A, () -> first, () -> false, own, Presses.NONE, true, k -> false);
            ReplacedKeys.ask(B, own::isDown, () -> false, own, Presses.NONE, true, k -> false);
            org.junit.jupiter.api.Assertions.assertEquals(first, own.isDown());
        }
    }

    /** The presses of one tick: what the player made, what each binding says, what the game gets. */
    private static int presses(KeyMapping own, int made, int first, int second) {
        KeyRepeats.set(own, made);
        int[] left = {first, second};
        ReplacedKeys.ask(A, () -> false, () -> left[0]-- > 0, own, Presses.ALL, true, k -> false);
        ReplacedKeys.ask(B, () -> false, () -> left[1]-- > 0, own, Presses.ALL, true, k -> false);
        int got = 0;
        while (own.consumeClick()) got++;
        return got;
    }

    @Test
    void pressesFollowTheSameRule() {
        var own = new KeyMapping("key.test.both_press", 0, "key.categories.misc");
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {1, 1, 0, 0, 2, 0}, new int[] {presses(own, 0, 1, 0), presses(own, 0, 0, 1),
                presses(own, 1, 0, 1), presses(own, 1, 1, 0), presses(own, 2, 2, 2), presses(own, 0, 0, 0)});
    }
}
