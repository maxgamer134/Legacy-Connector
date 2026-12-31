package legacyconnector.v1_12_2.net.minecraft.client.resources;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** 1.12.2's list of resource packs is the player's folder: a mod opens the file behind each entry. */
class ListedPacks1122Test {
    @Test
    void onlyThePlayersPacksAreEntries() {
        assertTrue(ResourcePackRepository.mcc$listed("file/Faithful.zip"));
        for (String id : List.of("vanilla", "mod_resources", "mod/buildcraftlib", "legacyconnector_mod_packs", "server/1a2b")) assertFalse(ResourcePackRepository.mcc$listed(id), id);
    }

    @Test
    void theOtherPacksStayWhenAModChoosesNewOnes() {
        assertEquals(List.of("vanilla", "mod_resources", "high_contrast", "file/b.zip", "file/c.zip"),
                ResourcePackRepository.mcc$selection(List.of("vanilla", "mod_resources", "file/a.zip", "high_contrast"), List.of("file/b.zip", "file/c.zip", "file/b.zip")));
    }
}
