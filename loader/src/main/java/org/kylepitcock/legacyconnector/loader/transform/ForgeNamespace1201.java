package org.kylepitcock.legacyconnector.loader.transform;

import java.util.Set;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.SourceInterpreter;
import org.objectweb.asm.tree.analysis.SourceValue;

/**
 * A comparison of a resource location's namespace with the literal {@code "forge"} ({@code "forge".equals(key.location().getNamespace())}, either
 * order, or {@code Objects.equals}) asks whether the id belongs to the mod loader. Forge 1.20.1 kept its own registries and ids under {@code forge}
 * (a {@code RegisterEvent} of {@code forge:fluid_type}, say); NeoForge 1.21.1 keeps them under {@code neoforge}, so the comparison never held and
 * whatever the mod ran on it (such as initialising its own registries on the first loader registry event) never ran. The comparison becomes the
 * runtime helper's {@code namespaceEquals}, which takes {@code forge} and {@code neoforge} as the same namespace. Other comparisons are left alone.
 */
final class ForgeNamespace1201 {
    static final String HELPER = "org/kylepitcock/legacyconnector/v1_20_1/migrate/ForgeNamespace1201";
    static final String HELPER_DESC = "(Ljava/lang/Object;Ljava/lang/Object;)Z";
    private static final String LOCATION = "net/minecraft/resources/ResourceLocation";
    private static final Set<String> NAMESPACE = Set.of("getNamespace", "m_135827_");

    private ForgeNamespace1201() {}

    /** Rewrites one class; returns the number of comparisons rewritten. */
    static int apply(ClassNode node) {
        int n = 0;
        for (MethodNode m : node.methods) {
            if (m.instructions == null || m.instructions.size() == 0 || !mentions(m)) continue;
            n += apply(node.name, m);
        }
        return n;
    }

    private static boolean mentions(MethodNode m) {
        boolean literal = false, namespace = false;
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof LdcInsnNode l && "forge".equals(l.cst)) literal = true;
            else if (isNamespace(in)) namespace = true;
        }
        return literal && namespace;
    }

    private static boolean isNamespace(AbstractInsnNode in) {
        return in instanceof MethodInsnNode c && c.getOpcode() == Opcodes.INVOKEVIRTUAL && c.owner.equals(LOCATION) && NAMESPACE.contains(c.name)
                && c.desc.equals("()Ljava/lang/String;");
    }

    private static boolean isComparison(AbstractInsnNode in) {
        if (!(in instanceof MethodInsnNode c)) return false;
        if (c.getOpcode() == Opcodes.INVOKEVIRTUAL && c.owner.equals("java/lang/String") && c.name.equals("equals") && c.desc.equals("(Ljava/lang/Object;)Z")) return true;
        return c.getOpcode() == Opcodes.INVOKESTATIC && c.owner.equals("java/util/Objects") && c.name.equals("equals") && c.desc.equals("(Ljava/lang/Object;Ljava/lang/Object;)Z");
    }

    private static int apply(String owner, MethodNode m) {
        Frame<SourceValue>[] frames;
        try {
            frames = new Analyzer<>(new SourceInterpreter()).analyze(owner, m);
        } catch (AnalyzerException e) {
            return 0;
        }
        int n = 0;
        AbstractInsnNode[] insns = m.instructions.toArray();
        for (int i = 0; i < insns.length; i++) {
            if (!isComparison(insns[i]) || frames[i] == null) continue;
            Frame<SourceValue> f = frames[i];
            int top = f.getStackSize();
            if (top < 2) continue;
            SourceValue a = f.getStack(top - 2), b = f.getStack(top - 1);
            if (!(isForgeLiteral(a) && allNamespace(b)) && !(allNamespace(a) && isForgeLiteral(b))) continue;
            MethodInsnNode c = (MethodInsnNode) insns[i];
            c.setOpcode(Opcodes.INVOKESTATIC);
            c.owner = HELPER;
            c.name = "namespaceEquals";
            c.desc = HELPER_DESC;
            c.itf = false;
            n++;
        }
        return n;
    }

    private static boolean isForgeLiteral(SourceValue v) {
        if (v.insns.isEmpty()) return false;
        for (AbstractInsnNode in : v.insns) if (!(in instanceof LdcInsnNode l) || !"forge".equals(l.cst)) return false;
        return true;
    }

    private static boolean allNamespace(SourceValue v) {
        if (v.insns.isEmpty()) return false;
        for (AbstractInsnNode in : v.insns) if (!isNamespace(in)) return false;
        return true;
    }
}
