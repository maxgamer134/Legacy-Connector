package org.kylebeep.legacyconnector.loader.transform;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A mod class that implements {@code VertexConsumer} itself (Mekanism's quad unpacker, mods that capture vertices) has the 1.20.1 methods
 * ({@code vertex(DDD)}, {@code color(IIII)}, {@code uv}, {@code overlayCoords}, {@code uv2}, {@code normal}, {@code endVertex}); 1.21.1's interface has other abstract
 * ones ({@code addVertex(FFF)}, {@code setColor(IIII)}, {@code setUv}, {@code setUv1}, {@code setUv2}, {@code setNormal}) that vanilla calls, one vertex at a
 * time with the normal last. Bridges calling the legacy methods are added; the normal bridge ends the vertex like {@code endVertex()} did.
 *
 * <p>A class that overrides the one-call form {@code vertex(x,y,z,r,g,b,a,u,v,overlay,light,nx,ny,nz)} (what 1.20.1's {@code ModelPart} called, and the only method such
 * a capturing consumer implements; the five-call methods are empty) also gets {@code addVertex(x,y,z,color,u,v,overlay,light,nx,ny,nz)}, the one-call form of
 * 1.21.1's {@code ModelPart}, bridged to it: otherwise the default splits it into the empty five calls and nothing is captured (ShinColle-kai's
 * {@code CompiledPartTree.QuadCaptureConsumer}: every ship, desk and shipyard model drew nothing).
 *
 * <p>A class that overrides one of 1.20.1's two {@code putBulkData} methods also gets 1.21.1's, which has an alpha beside red, green and blue, bridged to
 * it (the alpha is dropped: there was none). The game calls that one only, so a consumer that sorts quads in its override (Flywheel 0.6's
 * {@code ShadeSeparatingVertexConsumer}: by the quad's shade into one of two buffers) was never asked and wrote into the buffer it had not chosen yet.
 */
final class VertexConsumerBridge1201 {
    private VertexConsumerBridge1201() {}

    private static final String VC = "com/mojang/blaze3d/vertex/VertexConsumer";
    private static final String VC_DESC = "L" + VC + ";";

    /** @return the number of bridge methods added */
    static int apply(ClassNode node) {
        if ((node.access & Opcodes.ACC_INTERFACE) != 0) return 0;
        // any class: the override may be in a subclass of the mod's consumer, and the shape is no one else's
        int n = bulkBridge(node, BULK_QUAD + "FFFII)V", BULK_QUAD + "FFFFII)V", "FFFII", "FFF.II")
                + bulkBridge(node, BULK_QUAD + "[FFFF[IIZ)V", BULK_QUAD + "[FFFFF[IIZ)V", "AFFFAII", "AFFF.AII");
        if (node.interfaces == null || !node.interfaces.contains(VC) || !has(node, "vertex", "(DDD)" + VC_DESC)) return n;
        n += wholeVertexBridge(node);
        n += bridge(node, "addVertex", "(FFF)" + VC_DESC, "vertex", "(DDD)" + VC_DESC, "FFF", true, false);
        n += bridge(node, "setColor", "(IIII)" + VC_DESC, "color", "(IIII)" + VC_DESC, "IIII", false, false);
        n += bridge(node, "setUv", "(FF)" + VC_DESC, "uv", "(FF)" + VC_DESC, "FF", false, false);
        n += bridge(node, "setUv1", "(II)" + VC_DESC, "overlayCoords", "(II)" + VC_DESC, "II", false, false);
        n += bridge(node, "setUv2", "(II)" + VC_DESC, "uv2", "(II)" + VC_DESC, "II", false, false);
        n += endVertexAfterNormal(node);
        n += bridge(node, "setNormal", "(FFF)" + VC_DESC, "normal", "(FFF)" + VC_DESC, "FFF", false, has(node, "endVertex", "()V"));
        return n;
    }

    private static final String BULK_QUAD = "(Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lnet/minecraft/client/renderer/block/model/BakedQuad;";

    /**
     * {@code putBulkData} of 1.21.1 calling the class's own of 1.20.1. {@code modernArgs} names what follows the pose and the quad in the new method
     * (F float, I int or boolean, A array), "." where the old one has nothing.
     */
    private static int bulkBridge(ClassNode node, String legacy, String modern, String legacyArgs, String modernArgs) {
        MethodNode own = null;
        for (MethodNode m : node.methods) if (m.name.equals("putBulkData") && m.desc.equals(legacy) && (m.access & Opcodes.ACC_STATIC) == 0) own = m;
        if (own == null || has(node, "putBulkData", modern)) return 0;
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "putBulkData", modern, null, null);
        var il = m.instructions;
        for (int slot = 0; slot <= 2; slot++) il.add(new VarInsnNode(Opcodes.ALOAD, slot));
        int slot = 3;
        for (char c : modernArgs.toCharArray()) {
            if (c != '.') il.add(new VarInsnNode(c == 'F' ? Opcodes.FLOAD : c == 'A' ? Opcodes.ALOAD : Opcodes.ILOAD, slot));
            slot++;
        }
        il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, "putBulkData", legacy, false));
        il.add(new InsnNode(Opcodes.RETURN));
        m.maxStack = legacyArgs.length() + 3;
        m.maxLocals = slot;
        node.methods.add(m);
        return 1;
    }

    /**
     * The table bridge (mc-bridges: {@code setNormal -> normal}) runs before this pass and leaves the vertex open. A 1.20.1 consumer that stores a vertex in
     * {@code endVertex()} (a quad unpacker or collector) then never got one from a 1.21.1 caller (putBulkData, quad baking), which ends no vertex: the
     * vertex is ended after the normal, as the legacy callers did. A legacy class has no {@code setNormal(FFF)} of its own (1.20.1 had none), so one
     * present here is a bridge.
     */
    private static int endVertexAfterNormal(ClassNode node) {
        if (!has(node, "endVertex", "()V")) return 0;
        for (MethodNode m : node.methods) {
            if (!m.name.equals("setNormal") || !m.desc.equals("(FFF)" + VC_DESC)) continue;
            boolean callsNormal = false;
            for (var insn : m.instructions) {
                if (insn instanceof MethodInsnNode call && call.owner.equals(node.name)) {
                    if (call.name.equals("endVertex") && call.desc.equals("()V")) return 0;
                    if (call.name.equals("normal") && call.desc.equals("(FFF)" + VC_DESC)) callsNormal = true;
                }
            }
            if (!callsNormal) return 0;
            for (var insn : m.instructions.toArray()) {
                if (insn.getOpcode() != Opcodes.ARETURN) continue;
                var end = new org.objectweb.asm.tree.InsnList();
                end.add(new VarInsnNode(Opcodes.ALOAD, 0));
                end.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, "endVertex", "()V", false));
                m.instructions.insertBefore(insn, end);
            }
            m.maxStack = Math.max(m.maxStack, 2);
            return 1;
        }
        return 0;
    }

    private static int wholeVertexBridge(ClassNode node) {
        String legacy = "(FFFFFFFFFIIFFF)V";
        String modern = "(FFFIFFIIFFF)V";
        if (!has(node, "vertex", legacy) || has(node, "addVertex", modern)) return 0;
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "addVertex", modern, null, null);
        var il = m.instructions;
        il.add(new VarInsnNode(Opcodes.ALOAD, 0));
        for (int slot = 1; slot <= 3; slot++) il.add(new VarInsnNode(Opcodes.FLOAD, slot));
        int[] shifts = {16, 8, 0};
        for (int sh : shifts) { // r, g, b of the packed ARGB colour in slot 4, as 0..1 floats
            il.add(new VarInsnNode(Opcodes.ILOAD, 4));
            if (sh != 0) {
                il.add(new IntInsnNode(Opcodes.BIPUSH, sh));
                il.add(new InsnNode(Opcodes.ISHR));
            }
            il.add(new IntInsnNode(Opcodes.SIPUSH, 255));
            il.add(new InsnNode(Opcodes.IAND));
            il.add(new InsnNode(Opcodes.I2F));
            il.add(new LdcInsnNode(255f));
            il.add(new InsnNode(Opcodes.FDIV));
        }
        il.add(new VarInsnNode(Opcodes.ILOAD, 4)); // a
        il.add(new IntInsnNode(Opcodes.BIPUSH, 24));
        il.add(new InsnNode(Opcodes.IUSHR));
        il.add(new InsnNode(Opcodes.I2F));
        il.add(new LdcInsnNode(255f));
        il.add(new InsnNode(Opcodes.FDIV));
        il.add(new VarInsnNode(Opcodes.FLOAD, 5));
        il.add(new VarInsnNode(Opcodes.FLOAD, 6));
        il.add(new VarInsnNode(Opcodes.ILOAD, 7));
        il.add(new VarInsnNode(Opcodes.ILOAD, 8));
        il.add(new VarInsnNode(Opcodes.FLOAD, 9));
        il.add(new VarInsnNode(Opcodes.FLOAD, 10));
        il.add(new VarInsnNode(Opcodes.FLOAD, 11));
        il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, "vertex", legacy, false));
        il.add(new InsnNode(Opcodes.RETURN));
        m.maxStack = 20;
        m.maxLocals = 12;
        node.methods.add(m);
        return 1;
    }

    private static boolean has(ClassNode node, String name, String desc) {
        for (MethodNode m : node.methods) if (m.name.equals(name) && m.desc.equals(desc)) return true;
        return false;
    }

    private static int bridge(ClassNode node, String name, String desc, String target, String targetDesc, String args, boolean widen, boolean endVertex) {
        if (has(node, name, desc)) return 0;
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, name, desc, null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        if (has(node, target, targetDesc)) {
            int slot = 1;
            for (char c : args.toCharArray()) {
                m.instructions.add(new VarInsnNode(c == 'F' ? Opcodes.FLOAD : Opcodes.ILOAD, slot++));
                if (widen && c == 'F') m.instructions.add(new InsnNode(Opcodes.F2D));
            }
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, target, targetDesc, false));
            if (endVertex) {
                m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
                m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, "endVertex", "()V", false));
            }
        }
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.maxStack = 8;
        m.maxLocals = 1 + Type.getArgumentsAndReturnSizes(desc) / 4 + 4;
        node.methods.add(m);
        return 1;
    }
}
