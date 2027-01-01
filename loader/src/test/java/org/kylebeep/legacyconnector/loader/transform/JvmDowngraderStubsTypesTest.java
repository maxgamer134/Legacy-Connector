package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

/** {@link JvmDowngraderStubs}: the stub classes of JVM Downgrader that a class names as a type. */
class JvmDowngraderStubsTypesTest implements Opcodes {
    private static final String STUBS = "xyz/wagyourtail/jvmdg/";

    @Test
    void aDowngradedRecordExtendsTheJdksRecord() {
        ClassNode node = new ClassNode();
        node.visit(V1_8, ACC_PUBLIC | ACC_FINAL, "mod/Point", null, STUBS + "j16/stub/java_base/J_L_Record", null);
        assertTrue(JvmDowngraderStubs.apply(node) > 0);
        assertEquals("java/lang/Record", node.superName);
    }

    /** jvmdg writes {@code @Deprecated(since = ...)} as the plain annotation and one of its own beside it. */
    @Test
    void aFieldKeepsOneDeprecatedAnnotation() throws Exception {
        ClassNode node = new ClassNode();
        node.visit(V1_8, ACC_PUBLIC, "mod/Old", null, "java/lang/Object", null);
        FieldVisitor field = node.visitField(ACC_PUBLIC | ACC_STATIC, "old", "I", null, null);
        field.visitAnnotation("Ljava/lang/Deprecated;", true).visitEnd();
        field.visitAnnotation("L" + STUBS + "j9/stub/java_base/J_L_Deprecated;", true).visitEnd();
        field.visitEnd();
        JvmDowngraderStubs.apply(node);
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        byte[] bytes = writer.toByteArray();
        Class<?> type = new ClassLoader(getClass().getClassLoader()) {
            Class<?> define() {
                return defineClass("mod.Old", bytes, 0, bytes.length);
            }
        }.define();
        assertNotNull(type.getField("old").getAnnotation(Deprecated.class));
        assertEquals(1, type.getField("old").getAnnotations().length);
    }

    /** A type without a supertype Java 8 had is {@code Object} in the stub's signature. */
    @Test
    void aCallOnAnObjectReachesTheJdksInterface() {
        ClassNode node = new ClassNode();
        node.visit(V1_8, ACC_PUBLIC, "mod/Dice", null, "java/lang/Object", null);
        var m = node.visitMethod(ACC_PUBLIC | ACC_STATIC, "roll", "(Ljava/lang/Object;I)I", null, null);
        m.visitVarInsn(ALOAD, 0);
        m.visitVarInsn(ILOAD, 1);
        m.visitMethodInsn(INVOKESTATIC, STUBS + "j17/stub/java_base/J_U_R_RandomGenerator", "nextInt", "(Ljava/lang/Object;I)I", true);
        m.visitInsn(IRETURN);
        m.visitMaxs(2, 2);
        assertEquals(1, JvmDowngraderStubs.apply(node));
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        byte[] bytes = writer.toByteArray();
        Class<?> type = new ClassLoader(getClass().getClassLoader()) {
            Class<?> define() {
                return defineClass("mod.Dice", bytes, 0, bytes.length);
            }
        }.define();
        try {
            assertEquals(0, type.getMethod("roll", Object.class, int.class).invoke(null, new java.util.Random(1), 1));
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static Object run(String stub, String name, String desc, Object receiver) throws Exception {
        ClassNode node = new ClassNode();
        node.visit(V1_8, ACC_PUBLIC, "mod/Calls", null, "java/lang/Object", null);
        var m = node.visitMethod(ACC_PUBLIC | ACC_STATIC, "call", desc, null, null);
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKESTATIC, STUBS + stub, name, desc, false);
        m.visitInsn(ARETURN);
        m.visitMaxs(1, 1);
        assertEquals(1, JvmDowngraderStubs.apply(node));
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        byte[] bytes = writer.toByteArray();
        Class<?> type = new ClassLoader(getClass(node)) {
            Class<?> define() {
                return defineClass("mod.Calls", bytes, 0, bytes.length);
            }
        }.define();
        return type.getMethods()[0].invoke(null, receiver);
    }

    private static ClassLoader getClass(ClassNode node) {
        return JvmDowngraderStubsTypesTest.class.getClassLoader();
    }

    /** GregTech: {@code SequencedCollection} is newer than Java 8, so the stub's receiver is a {@code Collection}. */
    @Test
    void aStubOfATypeJava8LacksCallsTheJdksMethod() throws Exception {
        var list = new java.util.ArrayList<>(java.util.List.of("a", "b", "c"));
        assertEquals("a", run("j21/stub/java_base/J_U_SequencedCollection", "removeFirst", "(Ljava/util/Collection;)Ljava/lang/Object;", list));
        assertEquals(java.util.List.of("b", "c"), list);
        assertEquals(java.util.List.of("c", "b"), run("j21/stub/java_base/J_U_SequencedCollection", "reversed", "(Ljava/util/Collection;)Ljava/util/Collection;", list));
        var map = new java.util.LinkedHashMap<>(java.util.Map.of("k", 1));
        assertEquals(java.util.Map.entry("k", 1), run("j21/stub/java_base/J_U_SequencedMap", "firstEntry", "(Ljava/util/Map;)Ljava/util/Map$Entry;", map));
    }
}
