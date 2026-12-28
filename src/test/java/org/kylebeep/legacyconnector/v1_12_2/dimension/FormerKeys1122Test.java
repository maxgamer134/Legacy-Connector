package org.kylebeep.legacyconnector.v1_12_2.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Which dimension of a world saved by an older version gets the folder with the plain name. */
class FormerKeys1122Test {
    private static final Identifier TYPE = key("somemod:some_dimension"), CLASS = key("somemod:generic");

    private static Identifier key(String s) {
        return Identifier.parse(s);
    }

    private static FormerKeys1122.Entry entry(int id) {
        return new FormerKeys1122.Entry(id, key("somemod:generic_" + id), List.of(TYPE, CLASS));
    }

    private static void save(Path world, Identifier key) throws IOException {
        Path region = FormerKeys1122.folder(world, key).resolve("region");
        Files.createDirectories(region);
        Files.writeString(region.resolve("r.0.0.mca"), key.toString());
    }

    private static String saved(Path world, Identifier key) throws IOException {
        return Files.readString(FormerKeys1122.folder(world, key).resolve("region").resolve("r.0.0.mca"));
    }

    @Test
    void plainFoldersGoToTheFirstDimensionsWithoutOneAndStayTheirs(@TempDir Path world) throws IOException {
        save(world, TYPE);
        save(world, CLASS);
        save(world, key("somemod:generic_5"));
        var first = FormerKeys1122.adopt(world, List.of(entry(7), entry(5), entry(3), entry(4)), k -> false);
        assertEquals(Map.of(3, TYPE, 4, CLASS), first);
        assertEquals(TYPE.toString(), saved(world, key("somemod:generic_3")));
        assertEquals(CLASS.toString(), saved(world, key("somemod:generic_4")));
        assertEquals("somemod:generic_5", saved(world, key("somemod:generic_5")));
        assertFalse(Files.exists(FormerKeys1122.folder(world, TYPE)));
        // the next start: another dimension with a lower id changes nothing, the old keys are still known
        assertEquals(first, FormerKeys1122.adopt(world, List.of(entry(2), entry(3), entry(4), entry(5), entry(7)), k -> false));
        assertFalse(Files.exists(FormerKeys1122.folder(world, key("somemod:generic_2"))));
    }

    @Test
    void aLoadedDimensionsOwnFolderIsLeftAlone(@TempDir Path world) throws IOException {
        save(world, TYPE);
        assertTrue(FormerKeys1122.adopt(world, List.of(entry(3)), TYPE::equals).isEmpty());
        assertEquals(TYPE.toString(), saved(world, TYPE));
    }

    @Test
    void aFolderOfTheNumberedKeyIsStillUsed(@TempDir Path world) throws IOException {
        save(world, TYPE);
        save(world, key("legacyconnector:dim_3"));
        assertTrue(FormerKeys1122.adopt(world, List.of(entry(3)), k -> false).isEmpty());
    }
}
