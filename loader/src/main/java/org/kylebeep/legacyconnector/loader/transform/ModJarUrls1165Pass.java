package org.kylebeep.legacyconnector.loader.transform;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Up to 1.16.5 the address of a file in a mod's jar was {@code modjar://<mod id>/<path>} (Forge's {@code LoadingModList.findURLForResource} and
 * {@code ModJarURLHandler}). A mod that asks for that name to find its files gives up on today's {@code jar:} and {@code union:} addresses: Lycanites Mobs
 * for 1.14.4 and 1.15.2 stops in its constructor. In a class that names {@code modjar} the questions about an address are answered as they were, and an
 * address a mod writes itself leads to the file. Every other class keeps today's addresses, which more code can read than the old ones.
 */
final class ModJarUrls1165Pass {
    static final String HELPER = "org/kylebeep/legacyconnector/compat/jdk/ModJarUrls";

    private ModJarUrls1165Pass() {}

    static int apply(ClassNode node) {
        if (!namesModJar(node)) return 0;
        int n = 0;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode in : m.instructions.toArray()) {
                if (!(in instanceof MethodInsnNode call)) continue;
                String helper = switch (call.owner + "." + call.name + call.desc) {
                    case "java/net/URL.getProtocol()Ljava/lang/String;" -> "protocol";
                    case "java/net/URL.getHost()Ljava/lang/String;" -> "host";
                    case "java/net/URI.getScheme()Ljava/lang/String;" -> "scheme";
                    default -> null;
                };
                if (helper != null) {
                    m.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, helper, "(L" + call.owner + ";)Ljava/lang/String;", false));
                    n++;
                } else if (call.owner.equals("java/net/URL") && call.name.equals("<init>") && call.desc.equals("(Ljava/lang/String;)V")) {
                    m.instructions.insertBefore(call, new LdcInsnNode(Type.getObjectType(node.name)));
                    m.instructions.insertBefore(call, new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "address",
                            "(Ljava/lang/String;Ljava/lang/Class;)Ljava/lang/String;", false));
                    n++;
                }
            }
        }
        return n;
    }

    private static boolean namesModJar(ClassNode node) {
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                if (in instanceof LdcInsnNode ldc && ldc.cst instanceof String s && (s.equals("modjar") || s.startsWith("modjar:"))) return true;
            }
        }
        return false;
    }
}
