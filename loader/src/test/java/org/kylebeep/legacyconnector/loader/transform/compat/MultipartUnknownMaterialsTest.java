package org.kylebeep.legacyconnector.loader.transform.compat;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicVerifier;

/** A part without a known material: the loader asks for the saved name after {@code load} and hands it back after {@code save}. */
class MultipartUnknownMaterialsTest {
    private static final String P = MultipartUnknownMaterials.PART;

    /** The shape of the mod's class: {@code load} sets the material's number, {@code save} writes, each ends in one or two returns. */
    private static ClassNode part(String shim, String name) {
        var node = new ClassNode();
        node.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        String tag = "(Llegacyconnector/" + shim + "/net/minecraft/nbt/NBTTagCompound;)V";
        for (String method : new String[] {"load", "save"}) {
            var m = node.visitMethod(Opcodes.ACC_PUBLIC, method, tag, null, null);
            m.visitCode();
            m.visitInsn(Opcodes.RETURN);
            m.visitMaxs(0, 2);
        }
        var other = node.visitMethod(Opcodes.ACC_PUBLIC, "load", "(Ljava/lang/String;)V", null, null);
        other.visitInsn(Opcodes.RETURN);
        other.visitMaxs(0, 2);
        var material = node.visitMethod(Opcodes.ACC_PUBLIC, "material", "()I", null, null);
        material.visitInsn(Opcodes.ICONST_0);
        material.visitInsn(Opcodes.IRETURN);
        material.visitMaxs(1, 1);
        return node;
    }

    private static List<String> helpers(ClassNode node, String method, String desc) {
        var out = new ArrayList<String>();
        for (MethodNode m : node.methods) {
            if (!m.name.equals(method) || !m.desc.equals(desc)) continue;
            for (var insn : m.instructions) if (insn instanceof MethodInsnNode c && c.owner.equals(MultipartUnknownMaterials.HELPER)) out.add(c.name + c.desc);
        }
        return out;
    }

    @Test
    void bothVersionsKeepTheName() throws Exception {
        for (var v : new Object[][] {{LegacyVersion.V1_7_10, "v1_7_10"}, {LegacyVersion.V1_12_2, "v1_12_2"}}) {
            var node = part((String) v[1], P);
            assertEquals(1, MultipartUnknownMaterials.apply(node, (LegacyVersion) v[0]));
            String tag = "Llegacyconnector/" + v[1] + "/net/minecraft/nbt/NBTTagCompound;";
            assertEquals(List.of("read(" + tag + "ILjava/lang/Object;)Ljava/lang/String;"), helpers(node, "load", "(" + tag + ")V"));
            assertEquals(List.of("write(" + tag + "ILjava/lang/String;)V"), helpers(node, "save", "(" + tag + ")V"));
            assertEquals(List.of(), helpers(node, "load", "(Ljava/lang/String;)V"));
            for (MethodNode m : node.methods) new Analyzer<>(new BasicVerifier()).analyze(P, m);
            node.accept(new ClassWriter(0));
        }
    }

    @Test
    void otherClassesAndVersionsStayAsTheyAre() {
        assertEquals(0, MultipartUnknownMaterials.apply(part("v1_12_2", "some/other/Microblock"), LegacyVersion.V1_12_2));
        assertEquals(0, MultipartUnknownMaterials.apply(part("v1_12_2", P), LegacyVersion.V1_20_1));
        var without = part("v1_12_2", P);
        without.methods.removeIf(m -> m.name.equals("save"));
        assertEquals(0, MultipartUnknownMaterials.apply(without, LegacyVersion.V1_12_2));
        assertTrue(without.fields.isEmpty());
    }
}
