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
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * A sound stopped before its file is read, through the game's {@code SoundEngine}, {@code ChannelAccess} and {@code Channel} with the layer's mixins, applied by the
 * real Mixin, in a JVM of its own ({@code sounds.EarlyStopRun}, run by {@link HurtRun}) on OpenAL's sources without a device ({@code sounds.SilentSources}).
 */
class ChannelStoppedEarlyMixinTest {
    @TempDir
    Path dir;

    @Test
    void anOldModsSoundStoppedBeforeItsFileIsReadStaysSilent() throws Exception {
        List<String> out = run();
        has(out, "DONE");
        has(out, "fading left alone: heard=true playing");
        has(out, "fading stopped later: heard=true stopped");
        // stopped, not waiting: the engine only gives back a source that counts as stopped
        has(out, "fading stopped first: heard=false stopped");
        has(out, "1.12.2 stopped first: heard=false stopped");
        has(out, "1.7.10 stopped first: heard=false stopped");
        // the game's own sounds and today's mods' keep today's engine
        has(out, "today's stopped first: heard=true playing");
    }

    private static void has(List<String> out, String line) {
        assertTrue(out.contains(line), () -> line + " expected in " + String.join(" | ", out));
    }

    private List<String> run() throws Exception {
        Path root = Files.createDirectories(dir.resolve("root"));
        config(root, "SoundEngineWrappedSoundMixin", "ChannelStoppedEarlyMixin");
        silentOpenAl(root);
        Path log = dir.resolve("out.txt"), argFile = dir.resolve("run.args");
        // the class path is longer than a Windows command line takes
        String cp = (root + File.pathSeparator + System.getProperty("java.class.path")).replace('\\', '/');
        Files.writeString(argFile, "-Xmx512m\n-Dfixture.run=sounds.EarlyStopRun\n-Dmixin.service=" + FixtureMixinService.class.getName() + "\n-cp\n\"" + cp + "\"\n");
        Process p = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "@" + argFile, HurtRun.class.getName(), "early.json")
                .directory(dir.toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!p.waitFor(120, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new AssertionError("timed out: " + Files.readString(log));
        }
        assertEquals(0, p.exitValue(), Files.readString(log, StandardCharsets.UTF_8));
        return Files.readAllLines(log);
    }

    /** An {@code AL10} in front of LWJGL's: each method the engine needs here calls the one of the same name in SilentSources. */
    private static void silentOpenAl(Path root) throws Exception {
        String sources = "org/kylebeep/legacyconnector/mixinplugin/late/sounds/SilentSources";
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "org/lwjgl/openal/AL10", null, "java/lang/Object", null);
        for (String[] m : new String[][] {{"alSourcePlay", "(I)V"}, {"alSourceStop", "(I)V"}, {"alGetSourcei", "(II)I"}, {"alSourcef", "(IIF)V"}, {"alSourcei", "(III)V"},
                {"alGetError", "()I"}}) {
            var v = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, m[0], m[1], null, null);
            v.visitCode();
            int at = 0;
            for (Type t : Type.getArgumentTypes(m[1])) {
                v.visitVarInsn(t.getOpcode(Opcodes.ILOAD), at);
                at += t.getSize();
            }
            v.visitMethodInsn(Opcodes.INVOKESTATIC, sources, m[0], m[1], false);
            v.visitInsn(Type.getReturnType(m[1]).getOpcode(Opcodes.IRETURN));
            v.visitMaxs(0, 0);
            v.visitEnd();
        }
        w.visitEnd();
        Path file = root.resolve("org/lwjgl/openal/AL10.class");
        Files.createDirectories(file.getParent());
        Files.write(file, w.toByteArray());
    }

    /** The config of the test holds what the layer's own lists. */
    private static void config(Path root, String... mixins) throws Exception {
        String layer;
        try (var in = FixtureMixinService.class.getResourceAsStream("/legacyconnector.mixins.json")) {
            layer = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        for (String mixin : mixins) assertTrue(layer.contains("\"" + mixin + "\""), mixin + " is not listed");
        Path services = root.resolve("META-INF/services/org.spongepowered.asm.service.IGlobalPropertyService");
        Files.createDirectories(services.getParent());
        Files.writeString(services, FixtureMixinService.Properties.class.getName());
        Files.writeString(root.resolve("early.json"), "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"compatibilityLevel\":\"JAVA_21\","
                + "\"mixins\":[\"" + String.join("\",\"", mixins) + "\"],\"injectors\":{\"defaultRequire\":1}}");
    }
}
