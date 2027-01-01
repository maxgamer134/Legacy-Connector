package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class PresentVersionsTest {
    private static LegacyModDecl mod(String id, String version) {
        LegacyModDecl mod = new LegacyModDecl();
        mod.legacyId = id;
        mod.version = version;
        return mod;
    }

    @Test
    void aLineForEachModWithAVersion() {
        LegacyJar old = new LegacyJar(Path.of("a.jar"));
        old.version = LegacyVersion.V1_6_4;
        old.mods.add(mod("Pipes", "0.7,4\tdev"));
        old.mods.add(mod("NoVersion", null));
        LegacyJar newer = new LegacyJar(Path.of("b.jar"));
        newer.version = LegacyVersion.V1_12_2;
        newer.mods.add(mod("computers", "1.80"));
        assertEquals(LegacyVersion.V1_6_4.family().id() + "\tPipes\t0.7,4 dev\n1.12.2\tcomputers\t1.80\n", LegacyModLocator.presentVersions(List.of(old, newer)));
    }

    @Test
    void aModThatIsNotLoadedHasNone() {
        LegacyJar loaded = new LegacyJar(Path.of("a.jar")), left = new LegacyJar(Path.of("b.jar"));
        for (LegacyJar jar : List.of(loaded, left)) jar.version = LegacyVersion.V1_12_2;
        loaded.mods.add(mod("computers", "1.80"));
        left.mods.add(mod("computers", "1.75"));
        left.otherVersionReason = "for another version";
        assertEquals("1.12.2\tcomputers\t1.80\n", LegacyModLocator.presentVersions(List.of(loaded, left)));
    }
}
