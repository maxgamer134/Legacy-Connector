package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The runtime is told where each hosted mod's own jar lies in this launch: a kept translation names the place of the launch that made it. */
class InstalledFilesTest {
    @TempDir
    Path dir;

    private static LegacyJar jar(Path file, String... ids) {
        LegacyJar jar = new LegacyJar(file);
        for (String id : ids) {
            LegacyModDecl mod = new LegacyModDecl();
            mod.legacyId = id;
            jar.mods.add(mod);
        }
        return jar;
    }

    @Test
    void everyModWithItsJarOrFolder() throws Exception {
        Path two = Files.createFile(dir.resolve("two.jar")), made = Files.createFile(dir.resolve("made.jar")), folder = Files.createDirectory(dir.resolve("folder"));
        LegacyJar ofFolder = jar(made, "third");
        ofFolder.sourceDir = folder;
        var method = LegacyModLocator.class.getDeclaredMethod("installedFiles", Iterable.class);
        method.setAccessible(true);
        assertEquals("first\t" + two.toAbsolutePath() + "\nsecond\t" + two.toAbsolutePath() + "\nthird\t" + folder.toAbsolutePath() + "\n",
                method.invoke(null, List.of(jar(two, "first", "second"), ofFolder)));
    }
}
