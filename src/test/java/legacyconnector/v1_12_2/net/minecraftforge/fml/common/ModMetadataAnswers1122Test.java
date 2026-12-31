package legacyconnector.v1_12_2.net.minecraftforge.fml.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What a mod's metadata starts with and what it reads from {@code mcmod.info}. */
class ModMetadataAnswers1122Test {
    @Test
    void newMetadataHasAnEmptyListOfSubModsToAddTo() {
        var metadata = new ModMetadata();
        assertEquals(List.of(), metadata.childMods);
        var child = new DummyModContainer();
        metadata.childMods.add(child);
        assertEquals(List.of(child), metadata.childMods);
    }

    @Test
    void theSubModsAreListedByNameAndTheSortingRulesAreEmpty() {
        var metadata = new ModMetadata();
        assertEquals("", metadata.getChildModList());
        for (String name : List.of("One", "Two")) {
            var own = new ModMetadata();
            own.modId = own.name = name;
            metadata.childMods.add(new DummyModContainer(own));
        }
        assertEquals("One, Two", metadata.getChildModList());
        assertEquals("", metadata.printableSortingRules());
    }

    @Test
    void newMetadataHasNoParentMod() {
        assertNull(new ModMetadata().parentMod);
    }

    /** FML reads the whole object with Gson, the update checker's address too. */
    @Test
    void theUpdateCheckerAddressIsReadFromModInfo() {
        GameForTests.boot();
        var json = "[{\"modid\":\"testmod\",\"updateJSON\":\"https://example.invalid/update.json\"}]";
        var read = MetadataCollection.from(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)), "mcmod.info");
        assertEquals("https://example.invalid/update.json", read.getMetadataForId("testmod", Map.of()).updateJSON);
    }
}
