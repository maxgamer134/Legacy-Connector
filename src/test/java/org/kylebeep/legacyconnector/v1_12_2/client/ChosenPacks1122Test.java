package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 1.12.2 mods take names out of {@code GameSettings.resourcePacks} in place. */
class ChosenPacks1122Test {
    private List<String> options = new ArrayList<>(List.of("vanilla", "file/a.zip", "mod_resources", "file/b.zip"));
    private final List<String> packs = new ChosenPacks1122(() -> options,
            id -> id.equals("vanilla") || id.equals("mod_resources"), name -> "file/" + name);

    @Test
    void anIteratorRemoveChangesTheChoiceAndLeavesTheRequiredPacks() {
        assertEquals(List.of("a.zip", "b.zip"), new ArrayList<>(packs));
        for (var it = packs.iterator(); it.hasNext(); ) if (it.next().equals("a.zip")) it.remove();
        assertEquals(List.of("vanilla", "mod_resources", "file/b.zip"), options);
    }

    @Test
    void addAndSetUseTheModernIds() {
        packs.add("c.zip");
        packs.set(0, "d.zip");
        assertEquals(List.of("vanilla", "file/d.zip", "mod_resources", "file/b.zip", "file/c.zip"), options);
    }

    @Test
    void aWriteOfTheWholeFieldShows() {
        options = new ArrayList<>(List.of("vanilla"));
        assertEquals(0, packs.size());
    }
}
