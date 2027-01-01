package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import org.kylebeep.legacyconnector.loader.transform.mixin1201.CaptureSurrogates;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** What the real Mixin does with a handler that captures locals its target does not have, with and without {@link CaptureSurrogates}. */
class CaptureSurrogatesTest implements Opcodes {
    private static final String CIR = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;";
    private static final String TARGET = "fixture/Target";

    @Test
    void theOtherHandlersOfTheMixinApply(@TempDir Path dir) throws Exception {
        ClassNode mixin = mixin();
        assertEquals(1, CaptureSurrogates.add(mixin));
        assertEquals(0, CaptureSurrogates.add(mixin), "a second pass finds it");
        assertEquals("captures(" + CIR + ")V", mixin.methods.get(2).name + mixin.methods.get(2).desc);
        String log = run(dir, mixin);
        assertTrue(Files.exists(dir.resolve("out.class")), log);
        ClassNode out = new ClassNode();
        new ClassReader(Files.readAllBytes(dir.resolve("out.class"))).accept(out, 0);
        List<String> calls = new ArrayList<>();
        out.methods.stream().filter(m -> m.name.equals("answer")).forEach(m -> {
            for (var in : m.instructions) if (in instanceof MethodInsnNode c && c.owner.equals(TARGET)) calls.add(c.name + c.desc);
        });
        assertTrue(calls.stream().anyMatch(c -> c.contains("plain")), calls.toString());
        assertFalse(calls.stream().anyMatch(c -> c.endsWith("DZ)V")), calls.toString());
    }

    /** The reason for the pass: if a later Mixin skips such a handler by itself, it can go. */
    @Test
    void withoutOneTheWholeMixinFails(@TempDir Path dir) throws Exception {
        String log = run(dir, mixin());
        assertFalse(Files.exists(dir.resolve("out.class")), log);
        assertTrue(log.contains("Invalid descriptor"), log);
    }

    private static ClassNode mixin() {
        ClassNode n = type("fixture/mixin/TheMixin");
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;");
        a.values = new ArrayList<>(List.of("value", new ArrayList<>(List.of(Type.getObjectType(TARGET)))));
        n.invisibleAnnotations = new ArrayList<>(List.of(a));
        handler(n, "captures", "(" + CIR + "DZ)V", true);
        handler(n, "plain", "(" + CIR + ")V", false);
        return n;
    }

    private static void handler(ClassNode n, String name, String desc, boolean locals) {
        var m = n.visitMethod(ACC_PRIVATE, name, desc, null, null);
        var a = m.visitAnnotation("Lorg/spongepowered/asm/mixin/injection/Inject;", true);
        var methods = a.visitArray("method");
        methods.visit(null, "answer");
        methods.visitEnd();
        var ats = a.visitArray("at");
        var at = ats.visitAnnotation(null, "Lorg/spongepowered/asm/mixin/injection/At;");
        at.visit("value", "RETURN");
        at.visitEnd();
        ats.visitEnd();
        if (locals) a.visitEnum("locals", "Lorg/spongepowered/asm/mixin/injection/callback/LocalCapture;", "CAPTURE_FAILSOFT");
        a.visit("require", 0);
        a.visitEnd();
        m.visitInsn(RETURN);
        m.visitMaxs(0, 5);
    }

    private static ClassNode type(String name) {
        return type(name, "java/lang/Object");
    }

    static ClassNode type(String name, String superName) {
        ClassNode n = new ClassNode();
        n.visit(V17, ACC_PUBLIC | ACC_SUPER, name, null, superName, null);
        var init = n.visitMethod(ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitVarInsn(ALOAD, 0);
        init.visitMethodInsn(INVOKESPECIAL, superName, "<init>", "()V", false);
        init.visitInsn(RETURN);
        init.visitMaxs(1, 1);
        return n;
    }

    private static void write(Path root, ClassNode n) throws Exception {
        ClassWriter w = new ClassWriter(0);
        n.accept(w);
        Path f = root.resolve(n.name + ".class");
        Files.createDirectories(f.getParent());
        Files.write(f, w.toByteArray());
    }

    /** Applies the mixin in a JVM of its own (Mixin's state is global). @return what it printed */
    private static String run(Path dir, ClassNode mixin) throws Exception {
        ClassNode target = type(TARGET);
        var answer = target.visitMethod(ACC_PUBLIC, "answer", "()Z", null, null);
        answer.visitInsn(ICONST_1);
        answer.visitInsn(IRETURN);
        answer.visitMaxs(1, 1);
        return run(dir, target, List.of(), List.of(mixin));
    }

    /** Applies mixins of package {@code fixture.mixin} to {@code target} in a JVM of its own; the result is {@code out.class}. @return what it printed */
    static String run(Path dir, ClassNode target, List<ClassNode> others, List<ClassNode> mixins) throws Exception {
        return run(dir, target, others, mixins, "fixture.json", false);
    }

    /** The same with a config of this name, as a translated mod's has one, and with or without the layer's plugin. */
    static String run(Path dir, ClassNode target, List<ClassNode> others, List<ClassNode> mixins, String config, boolean plugin) throws Exception {
        Path root = dir.resolve("root"), log = dir.resolve("log.txt"), argFile = dir.resolve("args");
        write(root, target);
        for (ClassNode n : others) write(root, n);
        for (ClassNode n : mixins) write(root, n);
        String names = String.join(",", mixins.stream().map(n -> '"' + n.name.substring(n.name.lastIndexOf('/') + 1) + '"').toList());
        Path services = root.resolve("META-INF/services/org.spongepowered.asm.service.IGlobalPropertyService");
        Files.createDirectories(services.getParent());
        Files.writeString(services, FixtureMixinService.Properties.class.getName());
        if (plugin) { // the jar of a translated mod
            Path provenance = root.resolve("META-INF/legacyconnector/provenance.json");
            Files.createDirectories(provenance.getParent());
            Files.writeString(provenance, "{}");
        }
        if (plugin) Files.writeString(root.resolve("plugin.json"), "{\"package\":\"fixture.none\",\"plugin\":\"org.kylebeep.legacyconnector.mixinplugin.LegacyMixinPlugin\","
                + "\"compatibilityLevel\":\"JAVA_21\",\"mixins\":[]}");
        Files.writeString(root.resolve(config), "{\"required\":true,\"package\":\"fixture.mixin\",\"compatibilityLevel\":\"JAVA_17\",\"mixins\":[" + names + "]}");
        String cp = (root + File.pathSeparator + System.getProperty("java.class.path")).replace('\\', '/');
        Files.writeString(argFile, "-Xmx256m\n-Dmixin.service=" + FixtureMixinService.class.getName() + "\n-cp\n\"" + cp + "\"\n");
        Process p = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "@" + argFile, GameMixinRun.class.getName(),
                dir.resolve("out.class").toString(), plugin ? "plugin.json," + config : config, target.name.replace('/', '.')).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!p.waitFor(120, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new AssertionError("timed out: " + Files.readString(log));
        }
        return Files.readString(log, StandardCharsets.UTF_8);
    }
}
