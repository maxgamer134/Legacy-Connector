package legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** FML hands out its own two lists ({@code ignoredModFiles}, {@code candidateModFiles}): coremods add to them. */
class CoreModLists1122Test {
    @Test
    void whatIsAddedStays() {
        CoreModManager.getIgnoredMods().add("viewtest-ignored.jar");
        CoreModManager.getReparseableCoremods().add("viewtest-reparsed.jar");
        assertTrue(CoreModManager.getIgnoredMods().contains("viewtest-ignored.jar"));
        assertTrue(CoreModManager.getReparseableCoremods().contains("viewtest-reparsed.jar"));
    }
}
