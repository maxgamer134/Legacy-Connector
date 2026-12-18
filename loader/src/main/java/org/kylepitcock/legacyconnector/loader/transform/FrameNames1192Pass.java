package org.kylepitcock.legacyconnector.loader.transform;

import java.util.Map;
import java.util.TreeSet;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Forward stage C (1.19.2): method names of stack frames. 1.19.2's runtime frames of Minecraft classes carried SRG names ({@code m_93009_}), and mods
 * compared them with names in their own constants ({@code "Gui:m_93009_"}, a list of callers to skip). 1.21.1 frames carry Mojang names. A call of
 * {@code StackTraceElement.getMethodName()} or {@code StackWalker.StackFrame.getMethodName()} becomes {@code Frames1192.methodName(frame, refs)}, where
 * {@code refs} lists the SRG method ids the jar's own constants name ({@code id}, or {@code Class:id} when a class name stands in front): the runtime
 * maps the frame's name back through the shipped 1.19.2 name table and picks among ids that share a name with them. No new mapping data is shipped.
 */
final class FrameNames1192Pass {
    private FrameNames1192Pass() {}

    static final String HELPER = "org/kylepitcock/legacyconnector/v1_19_2/migrate/Frames1192";
    private static final Pattern ID = Pattern.compile("(?:([A-Za-z0-9_$]+)[:#.])?(m_\\d+_)");
    private static final Map<Mc1201Hierarchy, String> REFS = new WeakHashMap<>();

    static int apply(ClassNode node, Mc1201Hierarchy h) {
        int n = 0;
        String refs = null;
        for (MethodNode m : node.methods) {
            if (m.instructions == null) continue;
            for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                if (!(in instanceof MethodInsnNode call) || !call.name.equals("getMethodName") || !call.desc.equals("()Ljava/lang/String;")) continue;
                String frame = switch (call.owner) {
                    case "java/lang/StackTraceElement", "java/lang/StackWalker$StackFrame" -> call.owner;
                    default -> null;
                };
                if (frame == null) continue;
                if (refs == null) refs = refs(h);
                InsnList with = new InsnList();
                with.add(new LdcInsnNode(refs));
                MethodInsnNode helper = new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "methodName", "(L" + frame + ";Ljava/lang/String;)Ljava/lang/String;", false);
                with.add(helper);
                m.instructions.insertBefore(call, with);
                m.instructions.remove(call);
                in = helper;
                m.maxStack++;
                n++;
            }
        }
        return n;
    }

    /** The SRG method ids the jar's constants name, space separated ({@code m_1_ Gui:m_2_}); cached per translation. */
    static synchronized String refs(Mc1201Hierarchy h) {
        String r = REFS.get(h);
        if (r != null) return r;
        TreeSet<String> out = new TreeSet<>();
        for (ClassNode c : h.modClasses()) {
            for (FieldNode f : c.fields) if (f.value instanceof String s) collect(s, out);
            for (MethodNode m : c.methods) {
                if (m.instructions == null) continue;
                for (AbstractInsnNode in : m.instructions) {
                    if (in instanceof LdcInsnNode ldc && ldc.cst instanceof String s) collect(s, out);
                    else if (in instanceof InvokeDynamicInsnNode indy) {
                        for (Object a : indy.bsmArgs) if (a instanceof String s) collect(s, out);
                    }
                }
            }
        }
        r = String.join(" ", out);
        REFS.put(h, r);
        return r;
    }

    private static void collect(String s, TreeSet<String> out) {
        if (s.indexOf("m_") < 0) return;
        Matcher m = ID.matcher(s);
        while (m.find()) out.add(m.group(1) == null ? m.group(2) : m.group(1) + ":" + m.group(2));
    }
}
