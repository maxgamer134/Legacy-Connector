package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.objectweb.asm.Opcodes.ACC_PUBLIC;
import static org.objectweb.asm.Opcodes.ACC_STATIC;
import static org.objectweb.asm.Opcodes.ALOAD;
import static org.objectweb.asm.Opcodes.ARETURN;
import static org.objectweb.asm.Opcodes.INVOKEVIRTUAL;
import static org.objectweb.asm.Opcodes.V1_8;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** {@code new ResourceLocation(type.toString())}: the name of a point of interest type until 1.18.2, a record's text from 1.19 on. */
class PoiTypeName1182RowTest {
    private static final String TYPE = "net/minecraft/world/entity/ai/village/poi/PoiType";

    @ParameterizedTest
    @ValueSource(strings = {"1.14.4", "1.15.2", "1.16.5", "1.17.1", "1.18.2"})
    void theTextOfATypeIsItsName(String source) {
        assertEquals("org/kylebeep/legacyconnector/v1_18_2/migrate/Villagers1182.name(L" + TYPE + ";)Ljava/lang/String;", migrated(source));
    }

    @Test
    void from1192OnItIsTheRecordsText() {
        assertEquals(TYPE + ".toString()Ljava/lang/String;", migrated("1.19.2"));
    }

    private static String migrated(String source) {
        ClassNode node = new ClassNode();
        node.visit(V1_8, ACC_PUBLIC, "mod/Points", null, "java/lang/Object", null);
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "id", "(L" + TYPE + ";)Ljava/lang/String;", null, null);
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKEVIRTUAL, TYPE, "toString", "()Ljava/lang/String;", false);
        m.visitInsn(ARETURN);
        m.visitMaxs(1, 1);
        node.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource(source));
        for (AbstractInsnNode insn : m.instructions) {
            if (insn instanceof MethodInsnNode call) return call.owner + "." + call.name + call.desc;
        }
        return "no call";
    }
}
