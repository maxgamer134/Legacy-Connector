package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A chunk says when it is given a block entity or loses one, and the client's chunk store names its chunks. */
class TilesChangedMixinTest {
    @Test
    void bothWaysAreTold(@TempDir Path dir) throws Exception {
        var chunk = DataVersions1122MixinTest.applied(dir, "LevelChunkTilesChangedMixin", "net.minecraft.world.level.chunk.LevelChunk");
        for (String method : new String[] {"setBlockEntity", "removeBlockEntity"}) {
            var calls = DataVersions1122MixinTest.calls(DataVersions1122MixinTest.method(chunk, method));
            assertTrue(calls.stream().anyMatch(c -> c.contains("legacyconnector$tilesChanged")), method + calls);
        }
        String mixins = Files.readString(Path.of("src/main/resources/legacyconnector.mixins.json"));
        assertEquals(1, mixins.split("\"LevelChunkTilesChangedMixin\"", -1).length - 1);
    }
}
