package org.kylepitcock.legacyconnector.loader.transform.compat;

import org.kylepitcock.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * MOD-SPECIFIC (Thaumcraft 4 and 6 research managers, {@code thaumcraft/common/lib/research/ResearchManager}; keyed by class name and
 * method, easy to remove). With both versions running, research done in one counts in the other (compat/thaumcraft/Tc4Tc6Research). The
 * method that records a finished research is wrapped: the original runs under the name {@code lc$<name>}, then the hook learns the result.
 *
 * <ul>
 *   <li>TC4: {@code completeResearchUnsaved(String player, String key)Z}, which every TC4 path (research notes, the book, item and scan
 *       triggers, add-ons) ends in.</li>
 *   <li>TC6: {@code progressResearch(EntityPlayer, String key, boolean)Z}, the one step of TC6 research (the hook acts once the entry is
 *       complete).</li>
 * </ul>
 * The hook copies the research into the other version without that version's completion code, so its warp is never granted twice.
 */
public final class ResearchSyncHooks {
    public static final String NOTE = "Thaumcraft 4 and 6 research count in both versions";
    private static final String HOOK = "org/kylepitcock/legacyconnector/compat/thaumcraft/Tc4Tc6Research";
    private static final String OWNER = "thaumcraft/common/lib/research/ResearchManager";

    private ResearchSyncHooks() {}

    public static int apply(ClassNode node, LegacyVersion version) {
        if (!node.name.endsWith(OWNER)) return 0;
        boolean old = version.family() == LegacyVersion.V1_7_10;
        if (!old && version != LegacyVersion.V1_12_2) return 0;
        int done = 0;
        for (MethodNode m : java.util.List.copyOf(node.methods)) {
            if ((m.access & Opcodes.ACC_STATIC) == 0 || m.name.startsWith("lc$")) continue;
            if (old && m.name.equals("completeResearchUnsaved") && m.desc.equals("(Ljava/lang/String;Ljava/lang/String;)Z")) {
                wrap(node, m, "tc4Completed", "(ZLjava/lang/String;Ljava/lang/String;)Z");
                done++;
            } else if (!old && m.name.equals("progressResearch") && m.desc.endsWith(";Ljava/lang/String;Z)Z")
                    && Type.getArgumentTypes(m.desc).length == 3) {
                wrap(node, m, "tc6Progressed", "(ZLjava/lang/Object;Ljava/lang/String;Z)Z");
                done++;
            }
        }
        return done;
    }

    /** Renames {@code m} to {@code lc$<name>} and adds {@code <name>} that calls it and passes the result and arguments to the hook. */
    private static void wrap(ClassNode node, MethodNode m, String hook, String hookDesc) {
        String name = m.name;
        m.name = "lc$" + name;
        MethodNode w = new MethodNode(m.access, name, m.desc, m.signature, m.exceptions == null ? null : m.exceptions.toArray(new String[0]));
        Type[] args = Type.getArgumentTypes(m.desc);
        InsnList body = new InsnList();
        loadArgs(body, args);
        body.add(new MethodInsnNode(Opcodes.INVOKESTATIC, node.name, m.name, m.desc, (node.access & Opcodes.ACC_INTERFACE) != 0));
        loadArgs(body, args);
        body.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, hook, hookDesc, false));
        body.add(new InsnNode(Opcodes.IRETURN));
        w.instructions = body;
        int size = 0;
        for (Type t : args) size += t.getSize();
        w.maxLocals = size;
        w.maxStack = size + 1;
        node.methods.add(w);
    }

    private static void loadArgs(InsnList body, Type[] args) {
        int slot = 0;
        for (Type t : args) {
            body.add(new VarInsnNode(t.getOpcode(Opcodes.ILOAD), slot));
            slot += t.getSize();
        }
    }
}
