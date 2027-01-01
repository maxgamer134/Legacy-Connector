package org.kylebeep.legacyconnector.loader.transform;

import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Forge 1.8.9's {@code OBJLoader} was an ordinary class with a public constructor, which a mod could extend; 1.12.2's is an enum, and the JVM refuses a class
 * that extends it. Such a class extends {@code ObjLoader189} instead, a loader of its own with the same methods.
 */
public final class ObjLoaderSubclass189 {
    private ObjLoaderSubclass189() {}

    static final String BASE = "org/kylebeep/legacyconnector/v1_8_9/client/ObjLoader189";

    /** @return 1 when the class extended the loader */
    public static int apply(ClassNode node, Hierarchy h, LegacyVersion source) {
        if (source != LegacyVersion.V1_8_9) return 0;
        String loader = h.relocate("net/minecraftforge/client/model/obj/OBJLoader");
        if (!loader.equals(node.superName)) return 0;
        node.superName = BASE;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                if (in instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESPECIAL && call.owner.equals(loader)) call.owner = BASE;
            }
        }
        return 1;
    }
}
