package org.kylepitcock.legacyconnector.loader.transform.compat;

import java.util.Map;
import org.kylepitcock.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * MOD-SPECIFIC (Thaumcraft 4's player knowledge, {@code thaumcraft/common/lib/research/PlayerKnowledge}; keyed by class name, easy to
 * remove). Warp works the same way in Thaumcraft 4 and 6 (permanent, sticky/normal and temporary warp, a counter that gates warp events),
 * so the two are one pool, held by the newer version: the bodies of TC4's warp getters and setters call
 * {@code compat/thaumcraft/Tc4WarpInTc6}, which uses TC6's warp of the player when TC6 runs and TC4's own maps otherwise.
 */
public final class WarpPoolMerge {
    public static final String NOTE = "Thaumcraft 4's warp is the same warp as Thaumcraft 6's when both run";
    private static final String HOOK = "org/kylepitcock/legacyconnector/compat/thaumcraft/Tc4WarpInTc6";
    private static final String OWNER = "thaumcraft/common/lib/research/PlayerKnowledge";
    private static final Map<String, String> METHODS = Map.ofEntries(
            Map.entry("getWarpCounter", "(Ljava/lang/String;)I"), Map.entry("setWarpCounter", "(Ljava/lang/String;I)V"),
            Map.entry("getWarpTotal", "(Ljava/lang/String;)I"), Map.entry("getWarpPerm", "(Ljava/lang/String;)I"),
            Map.entry("getWarpTemp", "(Ljava/lang/String;)I"), Map.entry("getWarpSticky", "(Ljava/lang/String;)I"),
            Map.entry("addWarpTemp", "(Ljava/lang/String;I)V"), Map.entry("addWarpPerm", "(Ljava/lang/String;I)V"),
            Map.entry("addWarpSticky", "(Ljava/lang/String;I)V"), Map.entry("setWarpSticky", "(Ljava/lang/String;I)V"),
            Map.entry("setWarpPerm", "(Ljava/lang/String;I)V"), Map.entry("setWarpTemp", "(Ljava/lang/String;I)V"));

    private WarpPoolMerge() {}

    public static int apply(ClassNode node, LegacyVersion version) {
        if (version.family() != LegacyVersion.V1_7_10 || !node.name.endsWith(OWNER)) return 0;
        if (node.fields.stream().noneMatch(f -> f.name.equals("warpSticky"))) return 0;
        int changed = 0;
        for (MethodNode m : node.methods) {
            String desc = METHODS.get(m.name);
            if (desc == null || !m.desc.equals(desc) || (m.access & Opcodes.ACC_STATIC) != 0) continue;
            Type[] args = Type.getArgumentTypes(desc);
            Type ret = Type.getReturnType(desc);
            m.instructions.clear();
            m.tryCatchBlocks.clear();
            if (m.localVariables != null) m.localVariables.clear();
            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
            if (args.length == 2) m.instructions.add(new VarInsnNode(Opcodes.ILOAD, 2));
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, m.name,
                    "(Ljava/lang/Object;Ljava/lang/String;" + (args.length == 2 ? "I" : "") + ")" + ret.getDescriptor(), false));
            m.instructions.add(new InsnNode(ret.getSort() == Type.VOID ? Opcodes.RETURN : Opcodes.IRETURN));
            m.maxStack = 3;
            changed++;
        }
        return changed;
    }
}
