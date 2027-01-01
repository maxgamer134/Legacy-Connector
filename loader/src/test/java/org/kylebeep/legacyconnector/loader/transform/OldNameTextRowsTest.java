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

/**
 * The game's classes whose {@code toString()} was a name that mods use as one, and is another text in 1.21.1. Found by comparing {@code toString} of every
 * class of 1.14.4 to 1.20.1 with 1.21.1's: a point of interest type (its name; a record's text from 1.19 on), a hand (its name in the player's language;
 * the constant's from 1.19 on) and a biome (its id in 1.16 and 1.17; Object's text from 1.18 on). Items and stacks: {@link ToStringRows1201Test}.
 */
class OldNameTextRowsTest {
    private static final String TYPE = "net/minecraft/world/entity/ai/village/poi/PoiType";
    private static final String ARM = "net/minecraft/world/entity/HumanoidArm";
    private static final String BIOME = "net/minecraft/world/level/biome/Biome";

    @ParameterizedTest
    @ValueSource(strings = {"1.14.4", "1.15.2", "1.16.5", "1.17.1", "1.18.2"})
    void theTextOfATypeIsItsName(String source) {
        assertEquals("org/kylebeep/legacyconnector/v1_18_2/migrate/Villagers1182.name(L" + TYPE + ";)Ljava/lang/String;", migrated(TYPE, source));
    }

    @Test
    void from1192OnItIsTheRecordsText() {
        assertEquals(TYPE + ".toString()Ljava/lang/String;", migrated(TYPE, "1.19.2"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.14.4", "1.16.5", "1.18.2"})
    void theTextOfAHandIsItsNameForThePlayer(String source) {
        assertEquals("org/kylebeep/legacyconnector/v1_18_2/migrate/Misc1182.armName(L" + ARM + ";)Ljava/lang/String;", migrated(ARM, source));
        assertEquals(ARM + ".toString()Ljava/lang/String;", migrated(ARM, "1.19.2"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.16.5", "1.17.1"})
    void theTextOfABiomeIsItsId(String source) {
        assertEquals("org/kylebeep/legacyconnector/v1_17_1/migrate/Misc1171.biomeName(L" + BIOME + ";)Ljava/lang/String;", migrated(BIOME, source));
        assertEquals(BIOME + ".toString()Ljava/lang/String;", migrated(BIOME, "1.18.2"));
    }

    private static String migrated(String type, String source) {
        ClassNode node = new ClassNode();
        node.visit(V1_8, ACC_PUBLIC, "mod/Points", null, "java/lang/Object", null);
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "id", "(L" + type + ";)Ljava/lang/String;", null, null);
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKEVIRTUAL, type, "toString", "()Ljava/lang/String;", false);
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
