package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** {@link GameClassNames}: both sides of a comparison of class names are the old game's. */
class GameClassNamesTest implements Opcodes {
    private static final String GAME = "legacyconnector.v1_12_2.";
    private static final String NAME = "()Ljava/lang/String;";

    /** What is left of a method: its constants and the classes it calls, after the pass. */
    private static List<String> run(LegacyVersion version, Consumer<MethodNode> body) {
        return run("example/Mod", version, body);
    }

    private static List<String> run(String inClass, LegacyVersion version, Consumer<MethodNode> body) {
        var node = new ClassNode();
        node.version = V1_8;
        node.name = inClass;
        node.superName = "java/lang/Object";
        var m = new MethodNode(ACC_PUBLIC, "m", "(Ljava/lang/Class;)V", null, null);
        body.accept(m);
        m.visitInsn(RETURN);
        m.visitMaxs(6, 6);
        node.methods.add(m);
        GameClassNames.apply(node, version, null);
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode insn : m.instructions) {
            if (insn instanceof LdcInsnNode ldc && ldc.cst instanceof String s) out.add(s);
            if (insn instanceof MethodInsnNode call) out.add(call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name);
            if (insn instanceof InvokeDynamicInsnNode indy) out.add(((Handle) indy.bsmArgs[1]).getOwner());
        }
        return out;
    }

    private static List<String> run(Consumer<MethodNode> body) {
        return run(LegacyVersion.V1_12_2, body);
    }

    private static void askName(MethodNode m) {
        m.visitVarInsn(ALOAD, 1);
        m.visitMethodInsn(INVOKEVIRTUAL, "java/lang/Class", "getName", NAME, false);
    }

    private static Consumer<MethodNode> compare(String method, String constant) {
        return m -> {
            askName(m);
            m.visitLdcInsn(constant);
            m.visitMethodInsn(INVOKEVIRTUAL, "java/lang/String", method, method.equals("equals") ? "(Ljava/lang/Object;)Z" : "(Ljava/lang/String;)Z", false);
            m.visitInsn(POP);
        };
    }

    @Test
    void comparisonsUseTheOldNames() {
        assertEquals(List.of("LegacyClassNames.getName", "net.minecraft.", "String.startsWith"), run(compare("startsWith", GAME + "net.minecraft.")));
        assertEquals(List.of("LegacyClassNames.getName", "net.minecraft.entity.Entity", "String.equals"), run(compare("equals", GAME + "net.minecraft.entity.Entity")));
        assertEquals(List.of("LegacyClassNames.getName", "class net.minecraft.entity.Entity", "String.equals"), run(compare("equals", "class " + GAME + "net.minecraft.entity.Entity")));
        assertEquals(List.of("LegacyClassNames.getName", "net.minecraft.entity.Entity", "String.equals"),
                run(LegacyVersion.V1_7_10, compare("equals", "legacyconnector.v1_7_10.net.minecraft.entity.Entity")));
    }

    @Test
    void aNameTheOldGameDidNotHaveStaysAbsent() {
        String later = GAME + "net.minecraft.world.entity.Entity";
        assertEquals(List.of("LegacyClassNames.getName", later, "String.equals"), run(compare("equals", later)));
    }

    @Test
    void aConstantForALookupStaysRelocated() {
        String entity = GAME + "net.minecraft.entity.Entity";
        assertEquals(List.of(entity, "Class.forName", "LegacyClassNames.getName"), run(m -> {
            m.visitLdcInsn(entity);
            m.visitMethodInsn(INVOKESTATIC, "java/lang/Class", "forName", "(Ljava/lang/String;)Ljava/lang/Class;", false);
            m.visitMethodInsn(INVOKEVIRTUAL, "java/lang/Class", "getName", NAME, false);
            m.visitInsn(POP);
        }));
    }

    @Test
    void namesForByteCodeStayReal() {
        assertEquals(List.of("Class.getName", "String.replace"), run(m -> {
            askName(m);
            m.visitIntInsn(BIPUSH, '.');
            m.visitIntInsn(BIPUSH, '/');
            m.visitMethodInsn(INVOKEVIRTUAL, "java/lang/String", "replace", "(CC)Ljava/lang/String;", false);
            m.visitInsn(POP);
        }));
        assertEquals(List.of("Class.getName", "ClassReader.accept"), run(m -> {
            askName(m);
            m.visitInsn(POP);
            m.visitInsn(ACONST_NULL);
            m.visitInsn(ACONST_NULL);
            m.visitInsn(ICONST_0);
            m.visitMethodInsn(INVOKEVIRTUAL, "org/objectweb/asm/ClassReader", "accept", "(Lorg/objectweb/asm/ClassVisitor;I)V", false);
        }));
    }

    /** CGLIB and other class generators carry ASM under a package of their own; the name of a game class they write into a class is the real one. */
    @Test
    void namesForAMovedByteCodeLibraryStayReal() {
        for (String type : List.of("net/sf/cglib/asm/Type", "example/repackage/net/sf/cglib/asm/Type", "org/mvel2/asm/ClassWriter")) {
            assertEquals(List.of("Class.getName", type.substring(type.lastIndexOf('/') + 1) + ".take"), run(LegacyVersion.V1_7_10, m -> {
                askName(m);
                m.visitMethodInsn(INVOKESTATIC, type, "take", "(Ljava/lang/String;)V", false);
            }), type);
        }
        // a mod's own class in a package called asm is no library
        for (String own : List.of("example/asm/Types", "example/asm/Hooks")) {
            assertEquals(List.of("LegacyClassNames.getName", own.substring(own.lastIndexOf('/') + 1) + ".take"), run(LegacyVersion.V1_7_10, m -> {
                askName(m);
                m.visitMethodInsn(INVOKESTATIC, own, "take", "(Ljava/lang/String;)V", false);
            }), own);
        }
    }

    /** A library that compares the name with one from a class file: the class that asks has neither byte code nor slashes in it. */
    @Test
    void namesForALibraryThatReadsClassFilesStayReal() {
        for (LegacyVersion version : List.of(LegacyVersion.V1_12_2, LegacyVersion.V1_7_10)) {
            for (String asking : List.of("kotlin/reflect/jvm/internal/structure/ReflectClassUtilKt", "example/shadow/kotlin/reflect/jvm/internal/impl/A",
                    "io/github/classgraph/ScanResult", "scala/reflect/runtime/JavaMirrors", "net/bytebuddy/description/type/A", "javassist/A",
                    "org/codehaus/groovy/ast/ClassNode", "org/mozilla/javascript/JavaAdapter")) {
                assertEquals(List.of("Class.getName"), run(asking, version, m -> {
                    askName(m);
                    m.visitInsn(POP);
                }), asking);
            }
            // names alike, but a mod's own classes or the part of Kotlin that answers the mod
            for (String asking : List.of("example/kotlin/reflect/Names", "example/mykotlin/reflect/jvm/internal/A", "kotlin/jvm/internal/ClassReference")) {
                assertEquals(List.of("LegacyClassNames.getName"), run(asking, version, m -> {
                    askName(m);
                    m.visitInsn(POP);
                }), asking);
            }
        }
    }

    /** What kotlin-reflect tells the mod of a class is the old name; what it passes around inside is not touched. */
    @Test
    void kotlinTellsTheModTheOldNames() {
        assertEquals(List.of("LegacyClassNames.withoutRoots"), callsOf("kotlin/reflect/jvm/internal/KClassImpl", "getQualifiedName"));
        assertEquals(List.of("LegacyClassNames.withoutRoots"), callsOf("example/shadow/kotlin/reflect/jvm/internal/KTypeImpl", "toString"));
        assertEquals(List.of(), callsOf("kotlin/reflect/jvm/internal/KFunctionImpl", "getSignature"));
        assertEquals(List.of(), callsOf("kotlin/reflect/jvm/internal/impl/name/ClassId", "toString"));
    }

    private static List<String> callsOf(String owner, String method) {
        var node = new ClassNode();
        node.version = V1_8;
        node.name = owner;
        node.superName = "java/lang/Object";
        var m = new MethodNode(ACC_PUBLIC, method, NAME, null, null);
        m.visitLdcInsn("x");
        m.visitInsn(ARETURN);
        m.visitMaxs(1, 1);
        node.methods.add(m);
        GameClassNames.apply(node, LegacyVersion.V1_12_2, null);
        List<String> out = new ArrayList<>();
        for (AbstractInsnNode insn : m.instructions) {
            if (insn instanceof MethodInsnNode call) out.add(call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name);
        }
        return out;
    }

    @Test
    void aConstantForAClassScanStaysRelocated() {
        String entity = GAME + "net.minecraft.entity.Entity";
        assertEquals(List.of(entity, "ScanResult.getSubclasses"), run(m -> {
            m.visitInsn(ACONST_NULL);
            m.visitLdcInsn(entity);
            m.visitMethodInsn(INVOKEVIRTUAL, "io/github/classgraph/ScanResult", "getSubclasses", "(Ljava/lang/String;)Lio/github/classgraph/ClassInfoList;", false);
            m.visitInsn(POP);
        }));
    }

    @Test
    void aModsOwnClassIsAskedDirectly() {
        assertEquals(List.of("Class.getName", "Object.getClass", "Class.getSimpleName"), run(m -> {
            m.visitLdcInsn(Type.getObjectType("example/Other"));
            m.visitMethodInsn(INVOKEVIRTUAL, "java/lang/Class", "getName", NAME, false);
            m.visitInsn(POP);
            m.visitVarInsn(ALOAD, 0);
            m.visitMethodInsn(INVOKEVIRTUAL, "java/lang/Object", "getClass", "()Ljava/lang/Class;", false);
            m.visitMethodInsn(INVOKEVIRTUAL, "java/lang/Class", "getSimpleName", NAME, false);
            m.visitInsn(POP);
        }));
    }

    @Test
    void aMethodHandleAsksTheSame() {
        assertEquals(List.of("org/kylebeep/legacyconnector/compat/jdk/LegacyClassNames"), run(m -> {
            m.visitInvokeDynamicInsn("apply", "()Ljava/util/function/Function;", new Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
                    "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;"
                            + "Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false), Type.getType("(Ljava/lang/Object;)Ljava/lang/Object;"),
                    new Handle(H_INVOKEVIRTUAL, "java/lang/Class", "getName", NAME, false), Type.getType("(Ljava/lang/Class;)Ljava/lang/String;"));
            m.visitInsn(POP);
        }));
    }

    @Test
    void otherVersionsAreNotTouched() {
        assertEquals(List.of("Class.getName", "x", "String.equals"), run(LegacyVersion.V1_20_1, compare("equals", "x")));
        assertEquals(List.of("Class.getName", "x", "String.equals"), run(LegacyVersion.V1_6_4, compare("equals", "x")));
    }

    /** The prefix a mod walks up to was sent to a package no class of the shim is in. */
    @Test
    void theRootPackageGoesWhereItsClassesAre() {
        sample("net.minecraft.", GAME + "net.minecraft.");
        sample("net.minecraft.item.", GAME + "net.minecraft.item.");
    }

    private static void sample(String before, String after) {
        assertEquals(after, new LegacyRemapper(LegacyVersion.V1_12_2, new org.kylebeep.legacyconnector.loader.mapping.McpMappings(java.util.Map.of(), java.util.Map.of()), null, null).mapString(before));
    }
}
