package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Which of a download's builds are left out, by side ({@link DownloadLayouts#otherBuilds}). */
class DownloadBuildsTest {
    private static List<String> kept(String side, String... names) {
        var dropped = DownloadLayouts.otherBuilds(List.of(names), side);
        return java.util.Arrays.stream(names).filter(n -> !dropped.containsKey(n)).toList();
    }

    @Test
    void theSideAndTheLoaderChooseTheBuild() {
        String[] mp = {"SwiftClimbing Standalone ab.zip", "SwiftClimbing for ModLoader.zip", "SwiftClimbing Client for ModLoaderMp.zip", "SwiftClimbing Server for ModLoaderMp.zip"};
        assertEquals(List.of(mp[2]), kept("CLIENT", mp));
        assertEquals(List.of(mp[3]), kept("SERVER", mp));
        String[] forge = {"Swift Climbing Client for ModLoader.zip", "Swift Climbing Server for ModLoaderMp.zip", "Swift Climbing Server for Minecraft Forge.zip"};
        assertEquals(List.of(forge[0]), kept("CLIENT", forge));
        assertEquals(List.of(forge[2]), kept("SERVER", forge));
    }

    @Test
    void aModuleForBothSidesIsNeverAnotherBuild() {
        String[] core = {"Orchard.zip", "Orchard Client.zip", "Orchard Server.zip"};
        assertEquals(List.of(core[0], core[1]), kept("CLIENT", core));
        assertEquals(List.of(core[0], core[2]), kept("SERVER", core));
        String[] words = {"orchard-core.zip", "orchard-client.zip", "orchard-observer.zip"};
        assertEquals(List.of(words), kept("CLIENT", words), "observer is not server");
        String[] two = {"Orchard Apples Client.zip", "Orchard Apples Server.zip", "Orchard Bees for ModLoaderMp.zip", "Orchard Pears for Forge.zip"};
        assertEquals(List.of(two[0], two[2], two[3]), kept("CLIENT", two), "each module has builds of its own");
    }

    @Test
    void theFolderSaysTheSideToo() {
        String[] f = {"client/Orchard.zip", "server/Orchard.zip"};
        assertEquals(List.of(f[0]), kept("CLIENT", f));
        assertEquals(List.of(f[1]), kept("SERVER", f));
    }

    @Test
    void modulesOfOneModAreAllKept() {
        String[] modules = {"orchard-apples-2.0.zip", "orchard-bees-2.0.zip", "orchard-core-2.0.zip"};
        assertEquals(List.of(modules), kept("CLIENT", modules));
        String[] unrelated = {"Lagoon for MC 1.4.6.jar", "Weather for MC 1.4.6.zip"};
        assertEquals(List.of(unrelated), kept("SERVER", unrelated));
        assertTrue(DownloadLayouts.otherBuilds(List.of("SwiftClimbing Standalone.zip"), "CLIENT").isEmpty(), "the only one there is stays");
    }
}
