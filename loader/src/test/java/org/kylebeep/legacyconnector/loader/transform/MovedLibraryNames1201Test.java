package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A library's 1.21.1 build moved its classes to other packages. The type references of a 1.20.1 mod's mixin follow them, and so do the names inside the
 * strings of its annotations; a string left behind matched nothing, and the hook was silently missing.
 */
class MovedLibraryNames1201Test implements Opcodes {
    private static final String OLD = "com/acme/lib/", IMPL = OLD + "impl/";

    @AfterEach
    void reset() {
        NativeClasses1201.setJars(List.of());
    }

    /** The library now: a screen that makes a field of an area, all in new packages; a class that stayed; one simple name that is there twice. */
    private static Path library(Path dir) throws Exception {
        Path jar = dir.resolve("lib.jar");
        try (var out = new JarOutputStream(Files.newOutputStream(jar))) {
            for (String name : List.of(IMPL + "gui/Screen", IMPL + "gui/Field", OLD + "api/Area", OLD + "util/Stayed", OLD + "a/Twice", OLD + "b/Twice")) {
                ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                w.visit(V21, ACC_PUBLIC, name, null, "java/lang/Object", null);
                if (name.endsWith("Screen")) {
                    MethodVisitor m = w.visitMethod(ACC_PUBLIC, "build", "(L" + OLD + "api/Area;)V", null, null);
                    m.visitCode();
                    m.visitTypeInsn(NEW, IMPL + "gui/Field");
                    m.visitVarInsn(ALOAD, 1);
                    m.visitMethodInsn(INVOKESPECIAL, IMPL + "gui/Field", "<init>", "(L" + OLD + "api/Area;)V", false);
                    m.visitInsn(RETURN);
                    m.visitMaxs(0, 0);
                    m.visitEnd();
                } else if (name.endsWith("Field")) {
                    MethodVisitor m = w.visitMethod(ACC_PUBLIC, "<init>", "(L" + OLD + "api/Area;)V", null, null);
                    m.visitCode();
                    m.visitVarInsn(ALOAD, 0);
                    m.visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
                    m.visitInsn(RETURN);
                    m.visitMaxs(0, 0);
                    m.visitEnd();
                }
                w.visitEnd();
                out.putNextEntry(new JarEntry(name + ".class"));
                out.write(w.toByteArray());
                out.closeEntry();
            }
        }
        return jar;
    }

    private static AnnotationNode annotation(String name, Object... values) {
        AnnotationNode a = new AnnotationNode("Lorg/spongepowered/asm/mixin/" + name + ";");
        a.values = new ArrayList<>(List.of(values));
        return a;
    }

    /** The mod's mixin of the screen after the translation; {@code target}: the key and value that name its class, {@code point}: what the hook asks for. */
    private static ClassNode translated(Path dir, String key, Object target, String point) throws Exception {
        NativeClasses1201.setJars(List.of(library(dir)));
        String area = "L" + OLD + "util/Area;";
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC | ACC_ABSTRACT;
        n.name = "x/mixin/ScreenMixin";
        n.superName = "java/lang/Object";
        n.invisibleAnnotations = new ArrayList<>(List.of(annotation("Mixin", key, new ArrayList<Object>(List.of(target)), "remap", false)));
        MethodNode m = new MethodNode(ACC_PRIVATE, "shift", "(" + area + ")" + area, null, null);
        m.visibleAnnotations = new ArrayList<>(List.of(annotation("injection/ModifyArg", "method", new ArrayList<Object>(List.of("build(" + area + ")V")),
                "at", annotation("injection/At", "value", "INVOKE", "target", point), "index", 0)));
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new InsnNode(ARETURN));
        m.maxStack = 1;
        m.maxLocals = 2;
        n.methods.add(m);
        ClassWriter w = new ClassWriter(0);
        n.accept(w);
        Path input = dir.resolve("in.jar");
        try (var out = new JarOutputStream(Files.newOutputStream(input))) {
            out.putNextEntry(new JarEntry(n.name + ".class"));
            out.write(w.toByteArray());
            out.putNextEntry(new JarEntry("x.mixins.json"));
            out.write("{\"package\": \"x.mixin\", \"mixins\": [\"ScreenMixin\"]}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        LegacyJar legacy = new LegacyJar(input);
        legacy.version = LegacyVersion.V1_20_1;
        Forge1201Transformer t = new Forge1201Transformer(ShimIndex.empty());
        t.useSourceOf(legacy);
        Path output = dir.resolve("out.jar");
        var result = t.transform(legacy, output, Map.of());
        try (var jar = new JarFile(output.toFile())) {
            JarEntry e = jar.getJarEntry(n.name + ".class");
            assertNotNull(e, result.notes.toString());
            ClassNode out = new ClassNode();
            try (var in = jar.getInputStream(e)) {
                new ClassReader(in.readAllBytes()).accept(out, 0);
            }
            return out;
        }
    }

    private static Object value(AnnotationNode a, String key) {
        for (int i = 0; i + 1 < a.values.size(); i += 2) if (a.values.get(i).equals(key)) return a.values.get(i + 1);
        return null;
    }

    private static AnnotationNode hook(ClassNode n) {
        MethodNode m = n.methods.stream().filter(x -> x.name.equals("shift")).findFirst().orElse(null);
        assertNotNull(m, "the hook");
        assertEquals("(L" + OLD + "api/Area;)L" + OLD + "api/Area;", m.desc, "the type references follow");
        return m.visibleAnnotations.get(0);
    }

    @Test
    void theNamesInTheHooksStringsFollowTheClasses(@TempDir Path dir) throws Exception {
        AnnotationNode hook = hook(translated(dir, "value", Type.getObjectType(OLD + "gui/Screen"), "L" + OLD + "gui/Field;<init>(L" + OLD + "util/Area;)V"));
        assertEquals("L" + IMPL + "gui/Field;<init>(L" + OLD + "api/Area;)V", value((AnnotationNode) value(hook, "at"), "target"));
        assertEquals(List.of("build(L" + OLD + "api/Area;)V"), value(hook, "method"));
    }

    @Test
    void aTargetGivenAsAStringFollowsToo(@TempDir Path dir) throws Exception {
        ClassNode n = translated(dir, "targets", "com.acme.lib.gui.Screen", "L" + OLD + "gui/Field;<init>(L" + OLD + "util/Area;)V");
        assertEquals(List.of("com.acme.lib.impl.gui.Screen"), value(n.invisibleAnnotations.get(0), "targets"));
    }

    @Test
    void aNameThatStayedOrIsThereTwiceIsLeftAlone(@TempDir Path dir) throws Exception {
        for (String name : List.of("util/Stayed", "gui/Twice", "gui/Nowhere")) {
            AnnotationNode hook = hook(translated(dir, "value", Type.getObjectType(OLD + "gui/Screen"), "L" + OLD + name + ";use()V"));
            assertEquals("L" + OLD + name + ";use()V", value((AnnotationNode) value(hook, "at"), "target"));
        }
    }
}
