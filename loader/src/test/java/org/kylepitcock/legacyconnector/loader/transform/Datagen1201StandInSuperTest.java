package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class Datagen1201StandInSuperTest {
    /** A loot modifier serializer nested in a provider (Forge 36: a datagen package) extends the layer's stand-in: it runs in the game. */
    @Test void layerStandInIsARuntimeSuper() {
        assertTrue(Datagen1201.runtimeGameSuper("org/kylepitcock/legacyconnector/v1_18_2/loot/GlobalLootModifierSerializer1182"));
        assertTrue(Datagen1201.runtimeGameSuper("net/neoforged/neoforge/common/loot/LootModifier"));
        assertFalse(Datagen1201.runtimeGameSuper("net/minecraft/data/recipes/RecipeProvider"));
        assertFalse(Datagen1201.runtimeGameSuper("com/example/Thing"));
    }
}
