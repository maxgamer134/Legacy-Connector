package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * {@code RegisterEventStandInMixin} is optional ({@code require = 0}). Here Mixin applies it to NeoForge's own class: the one place that asks the supplier
 * for the entry has to go through the handler.
 */
class RegisterEventStandInMixinTest {
    private static final String REGISTER = "(Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/resources/ResourceLocation;Ljava/util/function/Supplier;)V";

    @Test
    void theSuppliedEntryIsAskedThroughTheHandler(@TempDir Path dir) throws Exception {
        List<String> calls = new ArrayList<>();
        for (MethodNode m : applied(dir).methods) {
            if (!m.name.equals("register") || !m.desc.equals(REGISTER)) continue;
            for (var insn : m.instructions) if (insn instanceof MethodInsnNode c) calls.add(c.name);
        }
        assertTrue(calls.stream().anyMatch(c -> c.contains("legacyconnector$standIn")), calls.toString());
        assertEquals(0, calls.stream().filter(c -> c.equals("get")).count(), calls.toString());
    }

    private static ClassNode applied(Path dir) throws Exception {
        Path root = dir.resolve("root"), out = dir.resolve("out.class"), log = dir.resolve("log.txt"), argFile = dir.resolve("args");
        Path services = root.resolve("META-INF/services/org.spongepowered.asm.service.IGlobalPropertyService");
        Files.createDirectories(services.getParent());
        Files.writeString(services, FixtureMixinService.Properties.class.getName());
        Files.writeString(root.resolve("entries.json"), "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"compatibilityLevel\":\"JAVA_21\","
                + "\"mixins\":[\"RegisterEventStandInMixin\"]}");
        // the class path is longer than a Windows command line takes
        String cp = (root + File.pathSeparator + System.getProperty("java.class.path")).replace('\\', '/');
        Files.writeString(argFile, "-Xmx256m\n-XX:ActiveProcessorCount=2\n-Dmixin.service=" + FixtureMixinService.class.getName() + "\n-cp\n\"" + cp + "\"\n");
        Process p = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "@" + argFile, GameMixinRun.class.getName(),
                out.toString(), "entries.json", "net.neoforged.neoforge.registries.RegisterEvent")
                .redirectErrorStream(true).redirectOutput(log.toFile()).start();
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
