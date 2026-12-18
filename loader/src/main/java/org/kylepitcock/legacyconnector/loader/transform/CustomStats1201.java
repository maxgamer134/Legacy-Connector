package org.kylepitcock.legacyconnector.loader.transform;

import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.TreeSet;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * The custom stat ids a mod makes with a constant name ({@code Stats.makeCustomStat("modid:stat", formatter)}, Forge's {@code registerCustom}, or a
 * mixin invoker onto them): written to {@link #RESOURCE} of the translated jar, so the runtime registers them while NeoForge's stat registry is still
 * open. Legacy mods make their stats in common setup, after 1.21.1 froze that registry, and the registry is synced to clients by numeric id: an entry
 * added after the freeze would be missing from the frozen snapshot.
 */
public final class CustomStats1201 {
    public static final String RESOURCE = "META-INF/legacyconnector/custom-stats.txt";

    private CustomStats1201() {}

    /** The ids, one per line ({@code namespace:path}; a name without a namespace is in {@code minecraft}, as the stat call makes it), or null. */
    public static byte[] scan(Iterable<ClassNode> nodes) {
        Set<String> ids = new TreeSet<>();
        for (ClassNode c : nodes) {
            for (MethodNode m : c.methods) {
                if (m.instructions == null) continue;
                for (AbstractInsnNode in = m.instructions.getFirst(); in != null; in = in.getNext()) {
                    if (!(in instanceof MethodInsnNode call) || !isStatCall(call)) continue;
                    String name = constantName(call);
                    if (name == null) continue;
                    String id = name.indexOf(':') >= 0 ? name : "minecraft:" + name;
                    if (valid(id)) ids.add(id);
                }
            }
        }
        if (ids.isEmpty()) return null;
        return (String.join("\n", ids) + "\n").getBytes(StandardCharsets.UTF_8);
    }

    /** A call that makes a custom stat from a name and a formatter: vanilla's, Forge's, the layer's helper, or an invoker named after them. */
    static boolean isStatCall(MethodInsnNode call) {
        String n = call.name.toLowerCase(java.util.Locale.ROOT);
        if (!n.contains("makecustomstat") && !n.endsWith("registercustom")) return false;
        Type[] args = Type.getArgumentTypes(call.desc);
        return args.length == 2 && args[0].getDescriptor().equals("Ljava/lang/String;");
    }

    /** The constant name argument: the string pushed right before the formatter argument (a field read or a local). */
    static String constantName(MethodInsnNode call) {
        AbstractInsnNode formatter = real(call.getPrevious());
        if (formatter == null) return null;
        AbstractInsnNode name = real(formatter.getPrevious());
        return name instanceof LdcInsnNode ldc && ldc.cst instanceof String s ? s : null;
    }

    private static AbstractInsnNode real(AbstractInsnNode in) {
        while (in != null && in.getOpcode() < 0) in = in.getPrevious();
        return in;
    }

    private static boolean valid(String id) {
        int colon = id.indexOf(':');
        if (colon <= 0 || colon == id.length() - 1 || id.indexOf(':', colon + 1) >= 0) return false;
        for (int i = 0; i < id.length(); i++) {
            char ch = id.charAt(i);
            if (i == colon) continue;
            if (!(ch >= 'a' && ch <= 'z' || ch >= '0' && ch <= '9' || ch == '_' || ch == '-' || ch == '.' || i > colon && ch == '/')) return false;
        }
        return true;
    }
}
