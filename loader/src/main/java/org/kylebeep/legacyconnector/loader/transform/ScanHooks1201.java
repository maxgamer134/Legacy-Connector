package org.kylebeep.legacyconnector.loader.transform;

import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * 1.20.1 read every data folder of JSON files through {@code SimpleJsonResourceReloadListener.scanDirectory(resources, folder, gson, files)}, the loot tables
 * too, and mods inject there to add or rewrite files. 1.21.1 names the folders in the singular, so a hook that waits for {@code "loot_tables"} never did
 * anything. Such a handler gets the folder's former name, and what it changes is taken back as 1.21.1 data ({@code ScannedData1201}); hooks of other
 * mods see the method as it is.
 */
final class ScanHooks1201 implements Opcodes {
    static final String TARGET = "net/minecraft/server/packs/resources/SimpleJsonResourceReloadListener";
    static final String HELPER = "org/kylebeep/legacyconnector/v1_20_1/migrate/ScannedData1201";
    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String STRING = "Ljava/lang/String;";
    private static final String MAP = "Ljava/util/Map;";
    private static final String ARGS = "(Lnet/minecraft/server/packs/resources/ResourceManager;" + STRING + "Lcom/google/gson/Gson;" + MAP;

    private ScanHooks1201() {}

    /** Wraps the handlers of a mixin into {@code target}; answers how many. */
    static int apply(ClassNode node, String target) {
        if (!TARGET.equals(target)) return 0;
        int wrapped = 0;
        for (MethodNode m : node.methods) {
            // an @Inject takes the method's own parameters first, or none of them
            if (!m.desc.startsWith(ARGS) || !(injects(m.visibleAnnotations) || injects(m.invisibleAnnotations))) continue;
            if (wrap(m, node.name)) wrapped++;
        }
        return wrapped;
    }

    private static boolean injects(List<AnnotationNode> annotations) {
        if (annotations == null) return false;
        for (AnnotationNode a : annotations) {
            if (!INJECT.equals(a.desc) || a.values == null) continue;
            for (int i = 0; i + 1 < a.values.size(); i += 2) {
                if (!"method".equals(a.values.get(i)) || !(a.values.get(i + 1) instanceof List<?> selectors)) continue;
                for (Object s : selectors) if (s instanceof String text && (text.contains("scanDirectory") || text.contains("m_278771_"))) return true;
            }
        }
        return false;
    }

    private static boolean wrap(MethodNode m, String owner) {
        if (m.instructions == null || m.instructions.size() == 0) return false;
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode c && c.owner.equals(HELPER)) return false; // already wrapped
        int first = (m.access & ACC_STATIC) != 0 ? 0 : 1;
        Type[] args = Type.getArgumentTypes(ARGS + ")V");
        int folder = first + args[0].getSize(), files = folder + args[1].getSize() + args[2].getSize();
        InsnList enter = new InsnList();
        enter.add(new VarInsnNode(ALOAD, folder));
        enter.add(new MethodInsnNode(INVOKESTATIC, HELPER, "folder", "(" + STRING + ")" + STRING, false));
        enter.add(new VarInsnNode(ASTORE, folder));
        enter.add(new VarInsnNode(ALOAD, files));
        enter.add(new VarInsnNode(ALOAD, folder));
        enter.add(new LdcInsnNode(owner));
        enter.add(new MethodInsnNode(INVOKESTATIC, HELPER, "enter", "(" + MAP + STRING + STRING + ")" + MAP, false));
        enter.add(new VarInsnNode(ASTORE, files));
        m.instructions.insert(enter);
        for (AbstractInsnNode in : m.instructions.toArray()) {
            if (in.getOpcode() != RETURN) continue;
            InsnList exit = new InsnList();
            exit.add(new VarInsnNode(ALOAD, files));
            exit.add(new MethodInsnNode(INVOKESTATIC, HELPER, "exit", "(" + MAP + ")V", false));
            m.instructions.insertBefore(in, exit);
        }
        m.maxStack = Math.max(m.maxStack, 3);
        return true;
    }
}
