package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicVerifier;

/** Which methods of a mod get the old property {@code meta} among the properties they go through: readers of a saved block state, and nothing else. */
class SavedStateReaders1122Test {
    private static final String MC = "legacyconnector/v1_12_2/net/minecraft/", STATE = MC + "block/state/IBlockState", TAG = MC + "nbt/NBTTagCompound", PROPERTY = MC + "block/properties/IProperty";
    private static final String READ = "(L" + TAG + ";L" + STATE + ";L" + PROPERTY + ";)V", OWN = "(L" + STATE + ";L" + PROPERTY + ";)V";

    private static ClassNode mod() {
        var node = new ClassNode();
        node.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, "amod/Helper", null, "java/lang/Object", null);
        return node;
    }

    private static void list(MethodVisitor m, int state) {
        m.visitVarInsn(Opcodes.ALOAD, state);
        m.visitMethodInsn(Opcodes.INVOKEINTERFACE, STATE, "getPropertyKeys", "()Ljava/util/Collection;", true);
        m.visitInsn(Opcodes.POP);
    }

    private static void tag(MethodVisitor m) {
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitLdcInsn("axis");
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, TAG, "getString", "(Ljava/lang/String;)Ljava/lang/String;", false);
        m.visitInsn(Opcodes.POP);
    }

    private static void parse(MethodVisitor m, int property) {
        m.visitVarInsn(Opcodes.ALOAD, property);
        m.visitLdcInsn("x");
        m.visitMethodInsn(Opcodes.INVOKEINTERFACE, PROPERTY, "parseValue", "(Ljava/lang/String;)Lcom/google/common/base/Optional;", true);
        m.visitInsn(Opcodes.POP);
    }

    private static void set(MethodVisitor m, int state, int property) {
        m.visitVarInsn(Opcodes.ALOAD, state);
        m.visitVarInsn(Opcodes.ALOAD, property);
        m.visitInsn(Opcodes.ACONST_NULL);
        m.visitMethodInsn(Opcodes.INVOKEINTERFACE, STATE, "withProperty", "(L" + PROPERTY + ";Ljava/lang/Comparable;)L" + STATE + ";", true);
        m.visitInsn(Opcodes.POP);
    }

    private static MethodVisitor method(ClassNode node, String name, String desc) {
        return node.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, name, desc, null, null);
    }

    private static void end(MethodVisitor m) {
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(3, 3);
    }

    private static List<String> helpers(ClassNode node) {
        var out = new ArrayList<String>();
        for (MethodNode m : node.methods) for (var insn : m.instructions) if (insn instanceof MethodInsnNode c && c.owner.equals(SavedStateReaders1122.HELPER)) out.add(m.name + " " + c.name);
        return out;
    }

    private static void verify(ClassNode node) throws Exception {
        for (MethodNode m : node.methods) new Analyzer<>(new BasicVerifier()).analyze(node.name, m);
        node.accept(new ClassWriter(0));
    }

    /** As Astral Sorcery and Modular Machinery. */
    @Test
    void aReaderInOneMethod() throws Exception {
        var node = mod();
        var m = method(node, "read", READ);
        list(m, 1);
        tag(m);
        parse(m, 2);
        set(m, 1, 2);
        end(m);
        assertEquals(1, SavedStateReaders1122.apply(node, LegacyVersion.V1_12_2));
        assertEquals(List.of("read keys"), helpers(node));
        verify(node);
    }

    /** As Immersive Engineering and RTSBuilding: a method of the class sets the value. */
    @Test
    void aReaderThatSetsTheValueElsewhereInItsClass() throws Exception {
        var node = mod();
        var m = method(node, "read", READ);
        list(m, 1);
        tag(m);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitVarInsn(Opcodes.ALOAD, 2);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "amod/Helper", "setProp", OWN, false);
        end(m);
        m = method(node, "setProp", OWN);
        parse(m, 1);
        set(m, 0, 1);
        end(m);
        assertEquals(1, SavedStateReaders1122.apply(node, LegacyVersion.V1_12_2));
        assertEquals(List.of("read keys"), helpers(node));
        verify(node);
    }

    @Test
    void whatOnlyWritesListsOrPicksStaysAsItIs() {
        var node = mod();
        var write = method(node, "write", READ); // goes through the properties and writes them: reads no value
        list(write, 1);
        tag(write);
        end(write);
        var screen = method(node, "screen", OWN); // a list of a block's choices, no tag
        list(screen, 0);
        parse(screen, 1);
        set(screen, 0, 1);
        end(screen);
        assertEquals(0, SavedStateReaders1122.apply(node, LegacyVersion.V1_12_2));
        assertEquals(List.of(), helpers(node));
    }

    @Test
    void otherVersionsStayAsTheyAre() {
        var node = mod();
        var m = method(node, "read", READ);
        list(m, 1);
        tag(m);
        parse(m, 2);
        set(m, 1, 2);
        end(m);
        assertEquals(0, SavedStateReaders1122.apply(node, LegacyVersion.V1_20_1));
        assertEquals(List.of(), helpers(node));
    }
}
