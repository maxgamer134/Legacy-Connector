package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.FileNotFoundException;
import java.util.List;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import org.junit.jupiter.api.Test;

/**
 * A 1.21.1 atlas source may name a sprite that is no {@code textures/<name>.png} file (a generated banner permutation): 1.19.2's atlas steps read the
 * texture through that file name, and get the resource the source found; other files come from the atlas load (none without one).
 */
class TextureResources1192Test {
    @Test
    void theTexturesOldFileIsTheResourceTheSourceFound() throws FileNotFoundException {
        Identifier file = Identifier.parse("minecraft:textures/brown_banner.png");
        Resource found = new Resource(null, () -> new ByteArrayInputStream(new byte[0]));
        TextureResources1192 resources = new TextureResources1192(null, file, found);
        assertSame(found, resources.getResourceOrThrow(file));
        assertEquals(List.of(found), resources.getResourceStack(file));
        assertTrue(resources.getResource(Identifier.parse("minecraft:textures/other.png")).isEmpty());
        assertTrue(resources.listResources("textures", x -> true).isEmpty());
    }
}
