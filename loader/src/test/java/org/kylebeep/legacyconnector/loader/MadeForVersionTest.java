package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** A mod that another version hosts is told about its own version. */
class MadeForVersionTest {
    @Test
    void theMissingDependencyHintNamesTheModsOwnVersion() {
        LegacyJar jar = new LegacyJar(Path.of("m.jar"));
        jar.version = LegacyVersion.V1_4_7;
        jar.sourceVersion = LegacyVersion.V1_2_5;
        LegacyModDecl mod = new LegacyModDecl();
        mod.legacyId = "mod_Addon";
        mod.name = "Addon";
        jar.mods.add(mod);
        var problem = new LegacyDependencies.Problem(mod, new LegacyDependencies.Dep("required-after", "mod_Base", ""), "x", true);
        String args = String.valueOf(LegacyDependencies.missingDependencyIssue(problem, jar).translationArgs());
        assertTrue(args.contains("for Minecraft 1.2.5 into mods/1.2.5/"), args);
    }
}
