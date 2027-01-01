package org.kylebeep.legacyconnector.loader.transform;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A mod up to 1.16.5 that asks the system class loader for a file of its own jar ({@code ClassLoader.getSystemClassLoader().getResourceAsStream(...)}: all machine
 * recipes, dungeons and the research of Futurepack for 1.13.2, its dungeons for 1.14.4). That loader knows no mod jar here. When it has no such file, the
 * class's own loader is asked ({@code SystemResources}). Only classes that name the system class loader are touched, and other loaders answer as ever.
 */
final class SystemResources1165Pass {
    static final String HELPER = "org/kylebeep/legacyconnector/compat/jdk/SystemResources";
    private static final String LOADER = "java/lang/ClassLoader";

    private SystemResources1165Pass() {}

    static int apply(ClassNode node) {
        boolean asks = false;
        for (MethodNode m : node.methods) asks |= asksForTheLoader(m);
        int n = 0;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode in : m.instructions.toArray()) {
                if (!(in instanceof MethodInsnNode call) || !call.owner.equals(LOADER)) continue;
                boolean stream = call.desc.equals("(Ljava/lang/String;)Ljava/io/InputStream;");
                if (!stream && !call.desc.equals("(Ljava/lang/String;)Ljava/net/URL;")) continue;
                boolean fixed = call.getOpcode() == Opcodes.INVOKESTATIC && call.name.equals(stream ? "getSystemResourceAsStream" : "getSystemResource");
                boolean given = asks && call.getOpcode() == Opcodes.INVOKEVIRTUAL && call.name.equals(stream ? "getResourceAsStream" : "getResource");
                if (!fixed && !given) continue;
                InsnList with = new InsnList();
                with.add(new LdcInsnNode(Type.getObjectType(node.name)));
                m.instructions.insertBefore(call, with);
                m.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, stream ? "stream" : "url",
                        "(" + (given ? "L" + LOADER + ";" : "") + "Ljava/lang/String;Ljava/lang/Class;)" + Type.getReturnType(call.desc).getDescriptor(), false));
                m.maxStack++;
                n++;
            }
        }
        return n;
    }

    private static boolean asksForTheLoader(MethodNode m) {
        for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
            if (in instanceof MethodInsnNode call && call.owner.equals(LOADER) && call.name.equals("getSystemClassLoader")) return true;
        }
        return false;
    }
}
