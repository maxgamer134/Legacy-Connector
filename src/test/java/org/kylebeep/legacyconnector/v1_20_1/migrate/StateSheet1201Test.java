package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** The region a 1.20.1 {@code StateSwitchingButton} shows: to the right when on, below under the mouse; the game's cut recipe book sheet is replaced by the whole one. */
class StateSheet1201Test {
    @Test
    void theRegionFollowsTheState() {
        StateSheet1201 filter = new StateSheet1201(Identifier.withDefaultNamespace("textures/gui/x.png"), 152, 41, 28, 18);
        assertEquals(152, filter.u(false));
        assertEquals(180, filter.u(true));
        assertEquals(41, filter.v(false));
        assertEquals(59, filter.v(true));
    }

    @Test
    void onlyTheGamesRecipeBookIsReplaced() {
        Identifier own = Identifier.fromNamespaceAndPath("examplemod", "textures/gui/recipe_book.png");
        assertEquals(own, StateSheet1201.whole(own));
        assertEquals("minecraft:textures/gui/legacy_recipe_book.png", StateSheet1201.whole(Identifier.withDefaultNamespace("textures/gui/recipe_book.png")).toString());
    }
}
