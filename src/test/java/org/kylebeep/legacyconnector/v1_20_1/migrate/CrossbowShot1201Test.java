package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

class CrossbowShot1201Test {
    @Test
    void whatAModSaidCountsElseTheGame() {
        assertTrue(CrossbowShot1201.answer(0, true));
        assertFalse(CrossbowShot1201.answer(3, false), "critical and through blocks say nothing about it");
        assertTrue(CrossbowShot1201.answer(CrossbowShot1201.TOLD | CrossbowShot1201.SHOT, false));
        assertFalse(CrossbowShot1201.answer(CrossbowShot1201.TOLD, true));
    }

    /** The two bits are free: 1.21.1's arrow sets 1 (critical) and 2 (through blocks) only. */
    @Test
    void theGameUsesTheOtherBits() throws Exception {
        ClassNode arrow = new ClassNode();
        try (var in = AbstractArrow.class.getResourceAsStream("AbstractArrow.class")) {
            new ClassReader(in).accept(arrow, 0);
        }
        var used = new java.util.TreeSet<Integer>();
        for (var m : arrow.methods) for (var i : m.instructions) {
            if (i instanceof MethodInsnNode call && call.name.equals("setFlag") && call.getPrevious().getPrevious() instanceof InsnNode bit) used.add(bit.getOpcode() - org.objectweb.asm.Opcodes.ICONST_0);
        }
        assertEquals(java.util.Set.of(1, 2), used);
    }
}
