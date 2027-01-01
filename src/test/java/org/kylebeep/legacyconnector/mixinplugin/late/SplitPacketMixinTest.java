package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A packet of 5 MiB that does not shrink, and one that does, over a connection whose frames are vanilla's ({@link SplitPacketRun}). */
class SplitPacketMixinTest {
    private static final String[] TRIPS = {"SERVERBOUND plain: ", "SERVERBOUND compressed: ", "CLIENTBOUND plain: ", "CLIENTBOUND compressed: "};

    @Test
    void arrivesWholeOnBothSides(@TempDir Path dir) throws Exception {
        String out = run(dir, "split.json");
        for (String trip : TRIPS) assertTrue(out.contains(trip + "3 frames, whole"), out);
    }

    /** One that fits a frame after compression goes as the game sends it, in one piece: a split one can be passed by a later packet. */
    @Test
    void whatShrinksIsNotSplit(@TempDir Path dir) throws Exception {
        String out = run(dir, "split.json");
        for (String way : new String[] {"SERVERBOUND", "CLIENTBOUND"}) {
            assertTrue(out.contains(way + " compressed even: 1 frames, whole"), out);
            assertTrue(out.contains(way + " plain even: 3 frames, whole"), out);
        }
    }

    /** What NeoForge does alone, why the mixin is there: too long a frame with compression, empty bytes behind the content without. */
    @Test
    void neoForgeAlone(@TempDir Path dir) throws Exception {
        String out = run(dir);
        for (String trip : TRIPS) assertTrue(out.contains(trip + (trip.contains("plain") ? "3 frames, changed, " : "not sent, Packet too large")), out);
    }

    private static String run(Path dir, String... config) throws Exception {
        Path root = dir.resolve("root"), log = dir.resolve("log.txt"), argFile = dir.resolve("args");
        Path services = root.resolve("META-INF/services/org.spongepowered.asm.service.IGlobalPropertyService");
        Files.createDirectories(services.getParent());
        Files.writeString(services, FixtureMixinService.Properties.class.getName());
        Files.writeString(root.resolve("split.json"), "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"compatibilityLevel\":\"JAVA_21\","
                + "\"mixins\":[\"GenericPacketSplitterMixin\"]}");
        // the class path is longer than a Windows command line takes
        String cp = (root + File.pathSeparator + System.getProperty("java.class.path")).replace('\\', '/');
        Files.writeString(argFile, "-Xmx512m\n-Dmixin.service=" + FixtureMixinService.class.getName() + "\n-cp\n\"" + cp + "\"\n");
        List<String> command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "@" + argFile,
                SplitPacketRun.class.getName()));
        command.addAll(List.of(config));
        Process p = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!p.waitFor(120, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new AssertionError("timed out: " + Files.readString(log));
        }
        assertEquals(0, p.exitValue(), Files.readString(log));
        return Files.readString(log);
    }
}
