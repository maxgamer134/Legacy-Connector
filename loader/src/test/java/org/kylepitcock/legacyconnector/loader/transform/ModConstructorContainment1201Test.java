package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** The handler the loader puts around a translated {@code @Mod} constructor's body, the entry class FML constructs instead of the main class, and the jar-in-jar metadata of a side-by-side copy. */
class ModConstructorContainment1201Test {
    private static ClassNode modClass(String id) {
        ClassNode n = new ClassNode();
        n.name = "test/MyMod";
        n.superName = "java/lang/Object";
        n.methods = new ArrayList<>();
        AnnotationNode mod = new AnnotationNode("Lnet/neoforged/fml/common/Mod;");
        mod.values = new ArrayList<>(List.of("value", id));
        n.visibleAnnotations = new ArrayList<>(List.of(mod));
        return n;
    }

    /** {@code super(new Object())}-like: an object built in the arguments is not the call that initialises {@code this}. */
    private static MethodNode constructor() {
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new TypeInsnNode(Opcodes.NEW, "java/lang/Object"));
        m.instructions.add(new InsnNode(Opcodes.DUP));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        m.instructions.add(new InsnNode(Opcodes.POP));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "test/Missing", "boom", "()V", false));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        return m;
    }

    @Test
    void theSuperCallIsNotTheOneInItsArguments() {
        ClassNode n = modClass("mymod");
        MethodNode m = constructor();
        n.methods.add(m);
        MethodInsnNode init = (MethodInsnNode) ModConstructors1201.initCall(n, m);
        assertSame(m.instructions.get(5), init);
    }

    @Test
    void theBodyAfterTheSuperCallGetsTheHandler() {
        ClassNode n = modClass("mymod");
        MethodNode m = constructor();
        n.methods.add(m);
        List<ClassNode> changed = ModConstructors1201.containFailures(List.of(n));
        assertEquals(List.of(n), changed);
        assertEquals(1, m.tryCatchBlocks.size());
        TryCatchBlockNode tc = m.tryCatchBlocks.get(0);
        assertEquals("java/lang/Throwable", tc.type);
        // the range starts right after the super call, so the uninitialised this is never inside it
        assertSame(m.instructions.get(5), tc.start.getPrevious());
        boolean callsGuard = false;
        for (var in : m.instructions) {
            if (in instanceof MethodInsnNode call && call.name.equals("containModConstruction")) callsGuard = true;
        }
        assertTrue(callsGuard);
    }

    @Test
    void classesWithoutModAreLeftAlone() {
        ClassNode n = modClass("mymod");
        n.visibleAnnotations = null;
        n.methods.add(constructor());
        assertTrue(ModConstructors1201.containFailures(List.of(n)).isEmpty());
    }

    @Test
    void theModAnnotationMovesToAnEntryClassThatBuildsTheMainClassInAHandler() throws Exception {
        ClassNode n = modClass("mymod");
        n.version = Opcodes.V17;
        n.access = Opcodes.ACC_PUBLIC;
        MethodNode ctor = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "(Lnet/neoforged/bus/api/IEventBus;Lnet/neoforged/fml/ModContainer;)V", null, null);
        ctor.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        ctor.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        ctor.instructions.add(new InsnNode(Opcodes.RETURN));
        n.methods.add(ctor);
        List<ClassNode> entries = ModConstructors1201.entryClasses(List.of(n));
        assertEquals(1, entries.size());
        ClassNode e = entries.get(0);
        assertEquals("test/MyMod_LcModEntry", e.name);
        assertTrue(n.visibleAnnotations.isEmpty(), "FML must find one @Mod class only");
        assertEquals("mymod", e.visibleAnnotations.get(0).values.get(1));
        assertEquals(1, e.methods.size());
        MethodNode m = e.methods.get(0);
        assertEquals(ctor.desc, m.desc, "the constructor FML picks keeps its parameters");
        assertEquals("java/lang/Throwable", m.tryCatchBlocks.get(0).type);
        // the generated code verifies (the frames the transformer computes later are not needed for this check)
        new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicVerifier()).analyze(e.name, m);
        boolean builds = false;
        for (var in : m.instructions) if (in instanceof TypeInsnNode t && t.getOpcode() == Opcodes.NEW && t.desc.equals("test/MyMod")) builds = true;
        assertTrue(builds);
    }

    /** A Kotlin {@code object} mod: the entry reads INSTANCE inside the handler (the object is created once, by its static initializer). */
    @Test
    void aKotlinObjectModGetsAnEntryThatReadsItsInstanceInAHandler() throws Exception {
        ClassNode n = modClass("kmod");
        n.version = Opcodes.V17;
        n.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL;
        n.visibleAnnotations.add(new AnnotationNode("Lkotlin/Metadata;"));
        n.fields.add(new org.objectweb.asm.tree.FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL, "INSTANCE", "Ltest/MyMod;", null, null));
        n.methods.add(new MethodNode(Opcodes.ACC_PRIVATE, "<init>", "()V", null, null));
        List<ClassNode> entries = ModConstructors1201.entryClasses(List.of(n));
        assertEquals(1, entries.size());
        MethodNode m = entries.get(0).methods.get(0);
        assertEquals("()V", m.desc, "the language provider constructs the entry without arguments");
        assertEquals("java/lang/Throwable", m.tryCatchBlocks.get(0).type);
        new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicVerifier()).analyze(entries.get(0).name, m);
        boolean reads = false, builds = false;
        for (var in : m.instructions) {
            if (in instanceof org.objectweb.asm.tree.FieldInsnNode f && f.getOpcode() == Opcodes.GETSTATIC && f.owner.equals("test/MyMod") && f.name.equals("INSTANCE")) reads = true;
            if (in instanceof TypeInsnNode t && t.getOpcode() == Opcodes.NEW) builds = true;
        }
        assertTrue(reads, "INSTANCE is read inside the handler");
        assertFalse(builds, "no second instance of the object is made");
        assertTrue(n.visibleAnnotations.stream().noneMatch(x -> x.desc.equals("Lnet/neoforged/fml/common/Mod;")));
    }

    /** A Kotlin {@code class} mod (one public constructor) gets the ordinary entry, which constructs it. */
    @Test
    void aKotlinClassModGetsTheOrdinaryEntry() {
        ClassNode n = modClass("kmod");
        n.version = Opcodes.V17;
        n.visibleAnnotations.add(new AnnotationNode("Lkotlin/Metadata;"));
        MethodNode ctor = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        ctor.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        ctor.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        ctor.instructions.add(new InsnNode(Opcodes.RETURN));
        n.methods.add(ctor);
        List<ClassNode> entries = ModConstructors1201.entryClasses(List.of(n));
        assertEquals(1, entries.size());
        boolean builds = false;
        for (var in : entries.get(0).methods.get(0).instructions) if (in instanceof TypeInsnNode t && t.getOpcode() == Opcodes.NEW && t.desc.equals("test/MyMod")) builds = true;
        assertTrue(builds);
    }

    @Test
    void aMainClassWithoutExactlyOnePublicConstructorKeepsItsAnnotation() {
        ClassNode n = modClass("mymod");
        n.methods.add(new MethodNode(Opcodes.ACC_PRIVATE, "<init>", "()V", null, null));
        assertTrue(ModConstructors1201.entryClasses(List.of(n)).isEmpty());
        assertEquals(1, n.visibleAnnotations.size());
    }

    @Test
    void sideBySideCopiesGetTheirOwnArtifact() {
        String json = "{\"jars\":[{\"identifier\":{\"group\":\"g\",\"artifact\":\"lib-1.20.1\"},\"path\":\"META-INF/jarjar/lib.jar\"},"
                + "{\"identifier\":{\"group\":\"g\",\"artifact\":\"other\"},\"path\":\"META-INF/jarjar/other.jar\"}]}";
        String out = Forge1201Transformer.renameNestedArtifacts(json, java.util.Set.of("META-INF/jarjar/lib.jar"));
        assertTrue(out.contains("\"artifact\":\"lib-1.20.1-l1201\""), out);
        assertTrue(out.contains("\"artifact\":\"other\""), out);
    }
}
