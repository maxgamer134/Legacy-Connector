package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * The two places of the game where the data versions of mods' fixers are written beside its own data. Both mixins ask for no match, so a place that moved
 * would only show as data that is fixed twice: here Mixin applies them to the game's own classes.
 */
class DataVersions1122MixinTest {
    @Test
    void aPlayersDataEndsWithTheVersions(@TempDir Path dir) throws Exception {
        ClassNode player = applied(dir, "PlayerDataVersions1122Mixin", "net.minecraft.world.entity.player.Player");
        MethodNode save = method(player, "addAdditionalSaveData");
        List<String> calls = calls(save);
        String handler = handler(calls, "dataVersions");
        assertEquals(calls.size() - 1, calls.lastIndexOf(handler), "last of all: " + calls);
        assertTrue(calls(method(player, handler)).contains("stamp"));
    }

    @Test
    void levelDatHasThemBeforeItIsWritten(@TempDir Path dir) throws Exception {
        ClassNode access = applied(dir, "LevelDatLegacyKeysMixin1122", "net.minecraft.world.level.storage.LevelStorageSource$LevelStorageAccess");
        List<String> calls = calls(method(access, "saveLevelData"));
        String handler = handler(calls, "legacyLevelKeys");
        assertTrue(calls.indexOf(handler) < calls.indexOf("writeCompressed"), calls.toString());
        assertTrue(calls(method(access, handler)).contains("stampLevel"));
    }

    private static String handler(List<String> calls, String part) {
        List<String> found = calls.stream().filter(c -> c.contains(part)).distinct().toList();
        assertEquals(1, found.size(), calls.toString());
        return found.get(0);
    }

    private static MethodNode method(ClassNode node, String name) {
        MethodNode found = null;
        for (MethodNode m : node.methods) if (m.name.equals(name) && (m.access & Opcodes.ACC_BRIDGE) == 0) found = m;
        assertNotNull(found, name);
        return found;
    }

    /** The names of the methods it calls, in order. */
    private static List<String> calls(MethodNode method) {
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode insn : method.instructions) {
            if (insn instanceof MethodInsnNode c && !c.owner.startsWith("org/spongepowered/")) out.add(c.name);
        }
        return out;
    }

    private static ClassNode applied(Path dir, String mixin, String target) throws Exception {
        Path root = dir.resolve("root"), out = dir.resolve("out.class"), log = dir.resolve("log.txt"), argFile = dir.resolve("args");
        Path services = root.resolve("META-INF/services/org.spongepowered.asm.service.IGlobalPropertyService");
        Files.createDirectories(services.getParent());
        Files.writeString(services, FixtureMixinService.Properties.class.getName());
        Files.writeString(root.resolve("versions.json"), "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"compatibilityLevel\":\"JAVA_21\","
                + "\"mixins\":[\"" + mixin + "\"]}");
        // the class path is longer than a Windows command line takes
        String cp = (root + File.pathSeparator + System.getProperty("java.class.path")).replace('\\', '/');
        Files.writeString(argFile, "-Xmx256m\n-Dmixin.service=" + FixtureMixinService.class.getName() + "\n-cp\n\"" + cp + "\"\n");
        Process p = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "@" + argFile, GameMixinRun.class.getName(),
                out.toString(), "versions.json", target).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!p.waitFor(120, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new AssertionError("timed out: " + Files.readString(log));
        }
        assertEquals(0, p.exitValue(), Files.readString(log, StandardCharsets.UTF_8));
        ClassNode node = new ClassNode();
        new ClassReader(Files.readAllBytes(out)).accept(node, 0);
        return node;
    }
}
