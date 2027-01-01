package org.kylebeep.legacyconnector.loader.transform;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Forward stage Y0 (1.13.2 to 1.14.4): a mod's own carver right on the abstract {@code WorldCarver}, whose methods took the world. It extends the layer's class
 * with 1.13.2's members, and its super calls follow. A class that only implemented the interface {@code IWorldCarver} is moved by {@link StageInterfaces}, the
 * game's own carvers by the class table. Names are the host's.
 */
final class Carver1132Pass {
    static final String CARVER = "net/minecraft/world/level/levelgen/carver/WorldCarver";
    static final String STAND_IN = "org/kylebeep/legacyconnector/v1_13_2/world/WorldCarver1132";

    private Carver1132Pass() {}

    static int apply(ClassNode node) {
        if (!CARVER.equals(node.superName)) return 0;
        node.superName = STAND_IN;
        node.signature = null; // it names the carver with its configuration, which only reflection reads
        int n = 1;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                if (in instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL && call.owner.equals(CARVER)) {
                    call.owner = STAND_IN;
                    n++;
                }
            }
        }
        return n;
    }
}
