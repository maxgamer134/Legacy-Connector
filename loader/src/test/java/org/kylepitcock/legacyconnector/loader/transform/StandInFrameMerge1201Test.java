package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

/**
 * A mod method that merges two mod classes whose chains run through the layer's own stand-ins (a tree grower and a mega tree grower, as a ternary at a
 * branch target) gets their common stand-in as the frame type; Object made the JVM reject the next call that expects the grower (VerifyError).
 */
class StandInFrameMerge1201Test implements Opcodes {
    private static final String MIG = "org/kylepitcock/legacyconnector/v1_20_1/migrate/";

    private static ClassNode cls(String name, String sup) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = sup;
        return n;
    }

    @Test
    void aGrowerAndAMegaGrowerMergeToTheGrower() {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(cls("mod/Plain", MIG + "LegacyTreeGrower"));
        h.add(cls("mod/Mega", MIG + "LegacyMegaTreeGrower"));
        assertEquals(MIG + "LegacyTreeGrower", h.commonSuperClass("mod/Plain", "mod/Mega", () -> "java/lang/Object"));
        assertEquals(MIG + "LegacyTreeGrower", h.commonSuperClass("mod/Mega", "mod/Plain", () -> "java/lang/Object"));
    }

    @Test
    void twoEnchantmentStandInsMergeToTheEnchantment() {
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(cls("mod/Sharp", MIG + "LegacyDamageEnchantment"));
        h.add(cls("mod/Guard", MIG + "LegacyProtectionEnchantment"));
        assertEquals(MIG + "LegacyEnchantment", h.commonSuperClass("mod/Sharp", "mod/Guard", () -> "java/lang/Object"));
    }
}
