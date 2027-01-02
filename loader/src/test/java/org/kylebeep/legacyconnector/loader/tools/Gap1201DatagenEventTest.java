package org.kylebeep.legacyconnector.loader.tools;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class Gap1201DatagenEventTest {
    @Test
    void theHandlerOfTheDataGenerationEventIsDataGeneration() {
        for (String name : new String[] {"net/minecraftforge/fml/event/lifecycle/GatherDataEvent", "net/minecraftforge/forge/event/lifecycle/GatherDataEvent",
                "net/minecraftforge/data/event/GatherDataEvent", "net/neoforged/neoforge/data/event/GatherDataEvent",
                "legacyconnector/v1_20_1/net/minecraftforge/data/event/GatherDataEvent"}) {
            assertTrue(Gap1201.dataGenerationEvent(name), name);
        }
    }

    @Test
    void aModsOwnClassOfThatNameAndOtherEventsAreNot() {
        assertFalse(Gap1201.dataGenerationEvent("com/example/GatherDataEvent"));
        assertFalse(Gap1201.dataGenerationEvent("net/neoforged/fml/event/lifecycle/FMLCommonSetupEvent"));
    }

    @Test
    void aShadedCopyOfAGameLibraryIsNotTheModsCode() {
        java.util.Set<String> game = java.util.Set.of("com/google/gson", "net/minecraft/world");
        assertTrue(Gap1201.gamesLibraryClass("com/google/gson/Gson", game));
        assertFalse(Gap1201.gamesLibraryClass("com/google/gson/newthing/Added", game)); // a package the game's release lacks stays in the jar
        assertFalse(Gap1201.gamesLibraryClass("net/minecraft/world/Own", game));
        assertFalse(Gap1201.gamesLibraryClass("com/example/Own", game));
    }
}
