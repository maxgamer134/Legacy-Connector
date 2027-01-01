package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Forge 1.20.1's mod list answers for Forge itself under {@code "forge"} (mod file, container, isLoaded); NeoForge has that mod as {@code "neoforge"}.
 * A legacy lookup of {@code "forge"} finds NeoForge's (a conduit bundle's static initializer read Forge's mod info and failed on null).
 */
class ForgeModId1201Test {
    @Test
    void forgeIsNeoForge() {
        assertEquals("neoforge", Early1201.forgeModId("forge"));
    }

    /** What legacy code reads of that mod answers as Forge 1.20.1's own mod info: name "Forge", a 47.x version; other mods keep their own. */
    @Test
    void neoForgesModInfoReadsAsForges() {
        var neo = modInfo("neoforge", "NeoForge", "21.1.268");
        assertEquals("Forge", Early1201.modInfoDisplayName(neo));
        assertEquals(47, Early1201.modInfoVersion(neo).getMajorVersion());
        assertTrue(Early1201.modInfoVersion(neo).compareTo(new org.apache.maven.artifact.versioning.DefaultArtifactVersion("47.1.77")) >= 0);
        var other = modInfo("create", "Create", "6.0.6");
        assertEquals("Create", Early1201.modInfoDisplayName(other));
        assertEquals("6.0.6", Early1201.modInfoVersion(other).toString());
    }

    /** A mod that asks for the game's version gets the one it was written for, not the host's (a 1.18.2 recipe viewer switched itself off on 1.21.1). */
    @Test
    void theGameAnswersWithTheVersionTheModWasWrittenFor() {
        assertEquals("1.20.1", Early1201.modInfoVersion(modInfo("minecraft", "Minecraft", "1.21.1")).toString());
    }

    private static net.neoforged.neoforgespi.language.IModInfo modInfo(String id, String name, String version) {
        var v = new org.apache.maven.artifact.versioning.DefaultArtifactVersion(version);
        return (net.neoforged.neoforgespi.language.IModInfo) java.lang.reflect.Proxy.newProxyInstance(ForgeModId1201Test.class.getClassLoader(),
                new Class<?>[] {net.neoforged.neoforgespi.language.IModInfo.class}, (proxy, m, args) -> switch (m.getName()) {
                    case "getModId" -> id;
                    case "getDisplayName" -> name;
                    case "getVersion" -> v;
                    default -> throw new UnsupportedOperationException(m.getName());
                });
    }

    @Test
    void otherIdsStay() {
        assertEquals("neoforge", Early1201.forgeModId("neoforge"));
        assertEquals("forgeendertech", Early1201.forgeModId("forgeendertech"));
        assertEquals("Forge", Early1201.forgeModId("Forge"));
        assertNull(Early1201.forgeModId(null));
    }
}
