package org.kylebeep.legacyconnector.loader.transform;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * 1.20.2 to 1.20.4: a {@code CustomPacketPayload} had {@code id()} and {@code write(buffer)}; 1.20.5 replaced both by {@code type()} and a stream codec. A class of
 * such a jar that implements or extends the interface takes the layer's {@code LegacyPayload120} in its place, which gives the new method from the old ones.
 */
final class Payload120Pass {
    private static final String PAYLOAD = "net/minecraft/network/protocol/common/custom/CustomPacketPayload";
    private static final String LEGACY = "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyPayload120";
    private static final String ID = "()Lnet/minecraft/resources/ResourceLocation;";

    private Payload120Pass() {}

    static int apply(ClassNode node) {
        int changed = 0;
        int at = node.interfaces.indexOf(PAYLOAD);
        if (at >= 0) {
            node.interfaces.set(at, LEGACY);
            changed++;
        }
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn instanceof MethodInsnNode call && call.owner.equals(PAYLOAD) && call.name.equals("id") && call.desc.equals(ID)) {
                    method.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, LEGACY, "idOf", "(L" + PAYLOAD + ";)Lnet/minecraft/resources/ResourceLocation;", true));
                    changed++;
                }
            }
        }
        return changed;
    }
}
