package legacyconnector.v1_12_2.net.minecraftforge.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The values Forge's own config starts with, which mods read from ForgeModContainer's fields. */
class ForgeModDefaults1122Test {
    @Test
    void emissiveItemsAreAllowed() {
        assertTrue(ForgeModContainer.allowEmissiveItems);
    }

    @Test
    void forgeCloudsAreOn() {
        assertTrue(ForgeModContainer.forgeCloudsEnabled);
    }

    @Test
    void oneZombieInTwentyIsABaby() {
        assertEquals(0.05F, ForgeModContainer.zombieBabyChance);
    }
}
