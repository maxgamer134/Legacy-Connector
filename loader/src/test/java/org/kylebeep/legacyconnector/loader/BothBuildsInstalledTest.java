package org.kylebeep.legacyconnector.loader;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Both builds of a mod from before Minecraft 1.3 in one mods folder, the client's and the server's: they hold the same mod id and say the same version, so they are no
 * two copies of which the newer file wins. The build of the running side loads, whichever file is newer.
 */
class BothBuildsInstalledTest {
    @TempDir
    Path dir;

    private LegacyJar jar(String file, char side, int age, String version, String... ids) throws IOException {
        Path path = dir.resolve(file);
        Files.writeString(path, file);
        Files.setLastModifiedTime(path, FileTime.fromMillis(1_700_000_000_000L - age * 60_000L));
        LegacyJar j = new LegacyJar(path);
        j.version = LegacyVersion.V1_4_7;
        j.sourceVersion = LegacyVersion.V1_2_5;
        j.notchSide = side;
        for (String id : ids) {
            LegacyModDecl d = new LegacyModDecl();
            d.legacyId = id;
            d.mainClass = id;
            d.version = version;
            j.mods.add(d);
        }
        return j;
    }

    private static List<String> loaded(String side, LegacyJar... jars) {
        List<LegacyJar> all = List.of(jars);
        LegacyModLocator.dropDuplicateMods(all, true, side);
        var otherSide = LegacyModLocator.otherSideBuilds(all, side);
        List<String> out = new ArrayList<>();
        for (LegacyJar j : all) if (!LegacyModLocator.isDuplicate(j) && !otherSide.containsKey(j)) out.add(j.fileName());
        return out;
    }

    @Test
    void theRunningSidesBuildLoadsWhicheverFileIsNewer() throws IOException {
        for (int clientAge : new int[] {0, 2}) {
            LegacyJar client = jar("x-client.zip", 'c', clientAge, "1.103", "mod_X");
            LegacyJar server = jar("x-server.zip", 's', 1, "1.103", "mod_X");
            assertEquals(List.of("x-server.zip"), loaded("SERVER", client, server), "client file " + clientAge + " minutes old");
            assertEquals(List.of("x-client.zip"), loaded("CLIENT", client, server), "client file " + clientAge + " minutes old");
        }
    }

    @Test
    void ofTwoVersionsForThisSideTheNewerOneLoads() throws IOException {
        // the old one has more classes or an earlier name: that must not bring it back after the version decided
        LegacyJar old = jar("a-client-1.0.zip", 'c', 0, "1.0", "mod_X");
        LegacyJar now = jar("b-client-1.1.zip", 'c', 3, "1.1", "mod_X");
        LegacyJar server = jar("c-server-1.1.zip", 's', 1, "1.1", "mod_X");
        assertEquals(List.of("b-client-1.1.zip"), loaded("CLIENT", old, now, server));
        assertEquals(List.of("c-server-1.1.zip"), loaded("SERVER", old, now, server));
    }

    @Test
    void aBuildForTheOtherSideAloneStillLoads() throws IOException {
        assertEquals(List.of("x-client.zip"), loaded("SERVER", jar("x-client.zip", 'c', 0, "1", "mod_X")));
    }

    @Test
    void twoCopiesOfAnOrdinaryModKeepTheNewerOne() throws IOException {
        LegacyJar a = jar("a.zip", 'c', 0, "1.0", "mod_X"), b = jar("b.zip", 's', 1, "1.1", "mod_X");
        a.sourceVersion = null;
        b.sourceVersion = null;
        assertEquals(List.of("b.zip"), loaded("CLIENT", a, b));
    }

    /** Beta 1.7.3 mods came the same way; which side a jar is for is noted when the jar is read. */
    @Test
    @SuppressWarnings("unchecked")
    void theServerBuildOfABetaModIsNoOlderCopy() throws IOException, ReflectiveOperationException {
        LegacyJar client = jar("x-client.zip", 'c', 0, "1", "mod_X"), server = jar("x-server.zip", 'c', 1, "1", "mod_X");
        client.version = server.version = LegacyVersion.VB1_7_3;
        client.sourceVersion = server.sourceVersion = null;
        var field = BetaJars.class.getDeclaredField("SIDES");
        field.setAccessible(true);
        var sides = (java.util.Map<Path, org.kylebeep.legacyconnector.loader.mapping.BetaMappings.Side>) field.get(null);
        sides.put(server.path, org.kylebeep.legacyconnector.loader.mapping.BetaMappings.Side.SERVER);
        try {
            LegacyModLocator.dropDuplicateMods(List.of(client, server), true, "SERVER");
            assertFalse(LegacyModLocator.isDuplicate(server), "the server's build must be left to load on a server");
        } finally {
            sides.remove(server.path);
        }
    }
}
