package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** An effect named by an item that is made before the effect is registered: in a game of its own, since the registry gets an entry. */
class LateEffectsTest {
    @Test
    void theEffectOfAFoodIsTheRegisteredOne(@TempDir Path dir) throws Exception {
        List<String> said = FakePlayers1201MixinTest.run(dir, "late", FakePlayers1201MixinTest.root(dir), "-Dfile.encoding=UTF-8", LateEffectsRun.class.getName());
        for (String line : List.of("itself before true", "active true", "saved late:own", "registered true")) {
            assertTrue(said.contains(line), () -> line + " expected in " + String.join(" | ", said));
        }
    }
}
