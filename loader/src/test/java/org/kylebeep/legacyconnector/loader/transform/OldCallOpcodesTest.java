package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

class OldCallOpcodesTest implements Opcodes {
    @TempDir
    Path temp;

    private static final String CALL = "org/objectweb/asm/tree/MethodInsnNode";

    public interface Greeting {
        String greet();
    }

    /** What ForgeMultipart 1.6.4's ASMMixinCompiler does with a call: {@code call.setOpcode(opcode)}. The opcode is pushed last, with nothing to spare on the stack. */
    private static byte[] setter() {
        ClassWriter w = new ClassWriter(0);
        w.visit(V1_6, ACC_PUBLIC, "fixture/Setter", null, "java/lang/Object", new String[] {"java/util/function/BiConsumer"});
        MethodVisitor m = w.visitMethod(ACC_PUBLIC, "<init>", "()V", null, null);
        m.visitCode();
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        m.visitInsn(RETURN);
        m.visitMaxs(1, 1);
        m.visitEnd();
        m = w.visitMethod(ACC_PUBLIC, "accept", "(Ljava/lang/Object;Ljava/lang/Object;)V", null, null);
        m.visitCode();
        m.visitVarInsn(ALOAD, 1);
        m.visitTypeInsn(CHECKCAST, CALL);
        m.visitVarInsn(ALOAD, 2);
        m.visitTypeInsn(CHECKCAST, "java/lang/Integer");
        m.visitMethodInsn(INVOKEVIRTUAL, "java/lang/Integer", "intValue", "()I", false);
        m.visitMethodInsn(INVOKEVIRTUAL, CALL, "setOpcode", "(I)V", false);
        m.visitInsn(RETURN);
        m.visitMaxs(2, 3);
        m.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }

    private static final class Fixtures extends ClassLoader {
        Fixtures() {
            super(OldCallOpcodesTest.class.getClassLoader());
        }

        Class<?> define(byte[] bytes) {
            return defineClass(null, bytes, 0, bytes.length);
        }
    }

    @SuppressWarnings("unchecked")
    private static BiConsumer<Object, Object> translated() throws Exception {
        return (BiConsumer<Object, Object>) new Fixtures().define(OldCallOpcodes.apply(setter())).getConstructor().newInstance();
    }

    @Test
    void theOpcodeAloneSaysWhatIsCalled() throws Exception {
        var set = translated();
        for (int from : new int[] {INVOKEVIRTUAL, INVOKEINTERFACE, INVOKESTATIC, INVOKESPECIAL}) {
            for (int to : new int[] {INVOKEVIRTUAL, INVOKEINTERFACE, INVOKESTATIC, INVOKESPECIAL}) {
                var call = new MethodInsnNode(from, "a/Trait", "call", "()V", from == INVOKEINTERFACE);
                set.accept(call, to);
                assertEquals(to, call.getOpcode());
                assertEquals(to == INVOKEINTERFACE, call.itf, from + " to " + to);
            }
        }
    }

    /** A class written the way the mod writes its own loads and runs. */
    @Test
    void theJvmTakesTheClass() throws Exception {
        ClassWriter w = new ClassWriter(0);
        w.visit(V1_6, ACC_PUBLIC, "fixture/Caller", null, "java/lang/Object", null);
        MethodVisitor m = w.visitMethod(ACC_PUBLIC | ACC_STATIC, "call", "(L" + name() + ";)Ljava/lang/String;", null, null);
        m.visitCode();
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKEVIRTUAL, name(), "greet", "()Ljava/lang/String;", false); // a class's, before the trait is an interface
        m.visitInsn(ARETURN);
        m.visitMaxs(1, 1);
        m.visitEnd();
        w.visitEnd();
        ClassNode node = new ClassNode();
        new ClassReader(w.toByteArray()).accept(node, 0);
        var set = translated();
        for (var insn : node.methods.get(0).instructions) if (insn instanceof MethodInsnNode call) set.accept(call, INVOKEINTERFACE);
        ClassWriter out = new ClassWriter(0);
        node.accept((ClassVisitor) out);
        var made = new Fixtures().define(out.toByteArray());
        assertEquals("hello", made.getMethod("call", Greeting.class).invoke(null, (Greeting) () -> "hello"));
    }

    private static String name() {
        return Greeting.class.getName().replace('.', '/');
    }

    @Test
    void otherClassesStayAsTheyAre() {
        ClassWriter w = new ClassWriter(0);
        w.visit(V1_6, ACC_PUBLIC, "fixture/Other", null, "java/lang/Object", null);
        w.visitField(0, "setOpcode", "L" + CALL + ";", null, null).visitEnd();
        w.visitEnd();
        byte[] other = w.toByteArray();
        assertSame(other, OldCallOpcodes.apply(other));
    }

    /** The classes of 1.6.4 and 1.7.2 jars get it in the translation, a 1.7.10 jar's do not: that one was written for ASM 5, which has the flag. */
    @Test
    void onlyForJarsOfThatTime() throws Exception {
        for (var version : new LegacyVersion[] {LegacyVersion.V1_6_4, LegacyVersion.V1_7_2, LegacyVersion.V1_7_10}) {
            Path translated = temp.resolve(version.id() + "-out.jar");
            var jar = jar(version);
            new LegacyJarTransformer(new ShimIndex(Map.of()), getClass().getClassLoader()).transform(jar, translated, Map.of());
            try (var file = new JarFile(translated.toFile())) {
                ClassNode node = new ClassNode();
                new ClassReader(file.getInputStream(file.getEntry("fixture/Setter.class"))).accept(node, 0);
                long flags = node.methods.stream().flatMap(m -> java.util.Arrays.stream(m.instructions.toArray()))
                        .filter(n -> n instanceof FieldInsnNode f && f.owner.equals(CALL) && f.name.equals("itf")).count();
                assertEquals(version == LegacyVersion.V1_7_10 ? 0 : 1, flags, version.id());
            }
        }
    }

    /** Core plugins load their classes themselves, without the translation: those of a 1.7.2 jar get it there, the 1.7.10 jar's beside it do not. */
    @Test
    void corePluginsOf172JarsToo() throws Exception {
        byte[] old = setter();
        assertNotSame(old, OldCallOpcodes.ofCorePlugins(LegacyVersion.V1_6_4, List.of()).apply(old));
        assertNotSame(old, OldCallOpcodes.ofCorePlugins(LegacyVersion.V1_7_10, List.of(jar(LegacyVersion.V1_7_2))).apply(old));
        assertSame(old, OldCallOpcodes.ofCorePlugins(LegacyVersion.V1_7_10, List.of(jar(LegacyVersion.V1_7_10))).apply(old));
    }

    /** A jar with the one class; a 1.7.2 jar runs as a 1.7.10 one. */
    private LegacyJar jar(LegacyVersion version) throws Exception {
        Path in = temp.resolve(version.id() + ".jar");
        try (var out = new JarOutputStream(Files.newOutputStream(in))) {
            out.putNextEntry(new JarEntry("fixture/Setter.class"));
            out.write(setter());
            out.closeEntry();
        }
        var jar = new LegacyJar(in);
        jar.version = version == LegacyVersion.V1_7_2 ? LegacyVersion.V1_7_10 : version;
        if (version == LegacyVersion.V1_7_2) jar.sourceVersion = version;
        return jar;
    }
}
