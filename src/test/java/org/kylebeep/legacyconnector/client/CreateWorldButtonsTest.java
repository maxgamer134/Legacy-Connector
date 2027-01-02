package org.kylebeep.legacyconnector.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

/** A mod's button on the world creation screen, which its mod puts back at its old place after every press. */
class CreateWorldButtonsTest {
    /** The modern Game tab at 427x240: name box, game mode, difficulty, allow commands. */
    private static final List<int[]> TAB = List.of(new int[] {109, 49, 210, 20}, new int[] {109, 77, 210, 20}, new int[] {109, 105, 210, 20},
            new int[] {109, 133, 210, 20});

    @Test
    void putBackAtItsOldPlaceItStandsWhereItStoodBefore() {
        var button = new Object();
        int[] old = {139, 100, 150, 20};
        int[] first = CreateWorldButtons.settle(button, old, TAB, 427, 240);
        assertFalse(ButtonPlacement.overlapsAny(first, TAB));
        assertArrayEquals(first, CreateWorldButtons.settle(button, first, TAB, 427, 240), "left alone it stays");
        assertArrayEquals(first, CreateWorldButtons.settle(button, old.clone(), TAB, 427, 240), "put back by its mod");
        assertArrayEquals(first, CreateWorldButtons.settle(button, first, TAB, 427, 240));
    }

    @Test
    void whereTheModWantedItIsKeptUntilThereIsRoom() {
        var button = new Object();
        int[] old = {139, 100, 150, 20};
        int[] moved = CreateWorldButtons.settle(button, old, TAB, 427, 240);
        assertArrayEquals(old, CreateWorldButtons.settle(button, moved, List.of(), 427, 240), "nothing in the way any more");
    }

    @Test
    void theGameModeButtonTellsTheGameTab() {
        Component name = Component.translatable("selectWorld.gameMode");
        assertTrue(CreateWorldButtons.isGameMode(CommonComponents.optionNameValue(name, Component.literal("Creative"))));
        assertTrue(CreateWorldButtons.isGameMode(name));
        assertFalse(CreateWorldButtons.isGameMode(CommonComponents.optionNameValue(Component.translatable("options.difficulty"), Component.literal("Normal"))));
        assertEquals(false, CreateWorldButtons.isGameMode(Component.literal("Game Mode")));
    }
}
