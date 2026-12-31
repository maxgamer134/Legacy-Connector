package org.kylebeep.legacyconnector.loader.transform;

import java.util.ListIterator;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * {@code RenderLevelStageEvent.getPoseStack()} in a jar that hands matrices to GL itself ({@code glUniformMatrix4fv}): the pose must hold the camera's rotation
 * at every stage, as up to 1.20.1, and no shader of the game adds RenderSystem's. The call goes to {@code StageModelView1201.pose}. A jar without such an
 * upload keeps the call it has. Runs after the Forge call rewrites; the names are the host's.
 */
final class RawPose1201Pass {
    static final String EVENT = "net/neoforged/neoforge/client/event/RenderLevelStageEvent", POSE = "Lcom/mojang/blaze3d/vertex/PoseStack;";
    static final String REWRITTEN = "legacyconnector/v1_20_1/ForgeApiTailClient1201", HELPER = "org/kylebeep/legacyconnector/v1_20_1/migrate/StageModelView1201";

    private RawPose1201Pass() {}

    /** Whether the class gives a 4x4 matrix to a program itself, through LWJGL or the thin methods of the game that do nothing else. */
    static boolean uploads(ClassNode node) {
        for (MethodNode m : node.methods) {
            if (m.instructions == null) continue;
            for (AbstractInsnNode in : m.instructions) {
                if (in instanceof MethodInsnNode c && c.getOpcode() == Opcodes.INVOKESTATIC && c.name.contains("niformMatrix4") && (c.owner.startsWith("org/lwjgl/opengl/")
                        || c.owner.equals("com/mojang/blaze3d/platform/GlStateManager") || c.owner.equals("com/mojang/blaze3d/systems/RenderSystem"))) return true;
            }
        }
        return false;
    }

    static boolean asksForPose(MethodInsnNode c) {
        return c.getOpcode() == Opcodes.INVOKESTATIC && c.owner.equals(REWRITTEN) && c.name.equals("levelStagePose") && c.desc.equals("(L" + EVENT + ";)" + POSE);
    }

    static int apply(ClassNode node, Mc1201Hierarchy h) {
        int n = 0;
        for (MethodNode m : node.methods) {
            if (m.instructions == null) continue;
            for (ListIterator<AbstractInsnNode> it = m.instructions.iterator(); it.hasNext(); ) {
                // asked only once a class wants the pose: most jars have no such call
                if (!(it.next() instanceof MethodInsnNode c) || !asksForPose(c)) continue;
                if (!h.uploadsMatrices()) return n;
                c.owner = HELPER;
                c.name = "pose";
                n++;
            }
        }
        return n;
    }
}
