package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A resource closed as a plain {@code Closeable}, which it was until 1.18.2, with the real Mixin ({@link ResourceCloseableRun}). */
class ResourceCloseableMixinTest {
    private static final String RESOURCE = "net.minecraft.server.packs.resources.Resource";

    @TempDir
    Path dir;

    private List<String> closed(boolean layer) throws Exception {
        Path root = FakePlayers1201MixinTest.root(dir);
        if (layer) {
            Files.writeString(root.resolve("layer.json"), "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"required\":true,\"compatibilityLevel\":\"JAVA_21\","
                    + "\"mixins\":[\"ResourceCloseable1182Mixin\"],\"injectors\":{\"defaultRequire\":1}}");
            FakePlayers1201MixinTest.run(dir, "apply", root, "-Dmixin.service=" + FixtureMixinService.class.getName(), GameMixinRun.class.getName(),
                    dir.resolve("Resource.class").toString(), "layer.json", RESOURCE);
            Path target = root.resolve(RESOURCE.replace('.', '/') + ".class");
            Files.createDirectories(target.getParent());
            Files.move(dir.resolve("Resource.class"), target);
        }
        return FakePlayers1201MixinTest.run(dir, "ask", root, "-Dfile.encoding=UTF-8", ResourceCloseableRun.class.getName()).stream()
                .filter(l -> l.startsWith("CLOSE ")).map(l -> l.substring(6)).toList();
    }

    @Test
    void aResourceInAListIsClosedThere() throws Exception {
        assertEquals(List.of("the game's closed opens after it true", "both closed own 1"), closed(true));
    }

    /** The control: 1.21.1's class is no {@code Closeable}. */
    @Test
    void withoutTheLayerTheListFails() throws Exception {
        assertEquals(List.of("the game's not Closeable opens after it true", "both not Closeable own 0"), closed(false));
    }
}
