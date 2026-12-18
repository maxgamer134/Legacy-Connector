package org.kylepitcock.legacyconnector.loader.transform;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Forward stage B: Forge 1.18.2's {@code IModelData} was an interface that mods implemented with their own classes (a cable bus's connection data, a
 * library's single-property data); Forge 41 replaced it with one final class, {@code ModelData}, which the stage maps it to. A class still naming it as
 * an interface would fail to load ({@code IncompatibleClassChangeError}). This pass, on the translated class (host names):
 * <ul>
 *   <li>gives such a class {@code LegacyModelData1182} instead (with {@code get}/{@code has} next to the old {@code getData}/{@code hasProperty});</li>
 *   <li>turns every {@code getData}/{@code hasProperty}/{@code setData} call on model data into {@code ModelDataBox1182}, which answers for both kinds;</li>
 *   <li>boxes the value where a {@code ModelData} is handed over without the layer knowing its class: a return, the last argument of a call, a field
 *       write ({@code ModelDataBox1182.box}, a no-op on a real {@code ModelData});</li>
 *   <li>unboxes before a cast to or {@code instanceof} test of a mod's own model data class.</li>
 * </ul>
 * The runtime classes are in {@code org.kylepitcock.legacyconnector.v1_18_2.migrate}.
 */
final class ModelData1182Pass {
    static final String MODEL_DATA = "net/neoforged/neoforge/client/model/data/ModelData";
    static final String LEGACY = "org/kylepitcock/legacyconnector/v1_18_2/migrate/LegacyModelData1182";
    static final String BOX = "org/kylepitcock/legacyconnector/v1_18_2/migrate/ModelDataBox1182";
    private static final String OLD_INTERFACE = "net/minecraftforge/client/model/data/IModelData";
    private static final String PROPERTY = "net/neoforged/neoforge/client/model/data/ModelProperty";
    private static final String MD = "L" + MODEL_DATA + ";";

    private ModelData1182Pass() {}

    static int apply(ClassNode node, Mc1201Hierarchy h) {
        int n = 0;
        if (node.interfaces.remove(MODEL_DATA) | node.interfaces.remove(OLD_INTERFACE)) {
            if (!node.interfaces.contains(LEGACY)) node.interfaces.add(LEGACY);
            bridge(node, "get", "getData", "(L" + PROPERTY + ";)Ljava/lang/Object;");
            bridge(node, "has", "hasProperty", "(L" + PROPERTY + ";)Z");
            n++;
        }
        for (MethodNode m : node.methods) {
            if (m.instructions == null || m.instructions.size() == 0) continue;
            boolean returnsData = Type.getReturnType(m.desc).getDescriptor().equals(MD);
            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof MethodInsnNode call) {
                    if (call.owner.equals(BOX)) continue;
                    // an interface call of the old interface's methods (the call kept INVOKEINTERFACE when the owner became the final class): a 1.16.5 jar's
                    // IModelData.hasProperty is ModelData.has, which only an INVOKEVIRTUAL (or the helper below) can reach
                    if (call.owner.equals(MODEL_DATA) && call.getOpcode() == Opcodes.INVOKEINTERFACE) {
                        call.setOpcode(Opcodes.INVOKEVIRTUAL);
                        call.itf = false;
                        n++;
                    }
                    String helper = call.owner.equals(MODEL_DATA) && call.getOpcode() == Opcodes.INVOKEVIRTUAL ? helperOf(call) : null;
                    if (helper != null) {
                        call.setOpcode(Opcodes.INVOKESTATIC);
                        call.desc = "(Ljava/lang/Object;" + call.desc.substring(1);
                        call.owner = BOX;
                        call.name = helper;
                        call.itf = false;
                        n++;
                        continue;
                    }
                    Type[] args = Type.getArgumentTypes(call.desc);
                    if (args.length > 0 && args[args.length - 1].getDescriptor().equals(MD)) {
                        m.instructions.insertBefore(call, box());
                        n++;
                    }
                } else if (insn.getOpcode() == Opcodes.ARETURN && returnsData) {
                    m.instructions.insertBefore(insn, box());
                    n++;
                } else if (insn instanceof FieldInsnNode f && (f.getOpcode() == Opcodes.PUTFIELD || f.getOpcode() == Opcodes.PUTSTATIC) && f.desc.equals(MD)) {
                    m.instructions.insertBefore(insn, box());
                    n++;
                } else if (insn instanceof TypeInsnNode t && (t.getOpcode() == Opcodes.CHECKCAST || t.getOpcode() == Opcodes.INSTANCEOF) && ownData(t.desc, h)) {
                    m.instructions.insertBefore(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, BOX, "unbox", "(Ljava/lang/Object;)Ljava/lang/Object;", false));
                    n++;
                }
            }
        }
        return n;
    }

    /** The helper of a call of the old interface's methods on model data (names after the member renames, or the old ones), or null. */
    private static String helperOf(MethodInsnNode call) {
        String p = "(L" + PROPERTY + ";";
        return switch (call.name) {
            case "get", "getData" -> call.desc.equals(p + ")Ljava/lang/Object;") ? "get" : null;
            case "has", "hasProperty" -> call.desc.equals(p + ")Z") ? "has" : null;
            case "setData" -> call.desc.equals(p + "Ljava/lang/Object;)Ljava/lang/Object;") ? "setData" : null;
            default -> null;
        };
    }

    /** A mod's own model data class (of this jar or a jar of its set). */
    static boolean ownData(String type, Mc1201Hierarchy h) {
        if (type.startsWith("[") || type.equals(MODEL_DATA) || type.equals(LEGACY) || !h.isMod(type) && !h.knows(type)) return false;
        return h.isSubclassOf(type, LEGACY) || h.isSubclassOf(type, OLD_INTERFACE) || h.isSubclassOf(type, MODEL_DATA);
    }

    private static MethodInsnNode box() {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, BOX, "box", "(Ljava/lang/Object;)" + MD, false);
    }

    /** {@code name} calling the class's {@code old} method, when the class declares only the old one. */
    private static void bridge(ClassNode node, String name, String old, String desc) {
        boolean hasNew = node.methods.stream().anyMatch(x -> x.name.equals(name) && x.desc.equals(desc));
        boolean hasOld = node.methods.stream().anyMatch(x -> x.name.equals(old) && x.desc.equals(desc));
        if (hasNew || !hasOld) return;
        MethodNode out = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC, name, desc, null, null);
        out.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        out.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        out.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, old, desc, false));
        out.instructions.add(new InsnNode(Type.getReturnType(desc).getOpcode(Opcodes.IRETURN)));
        out.maxStack = 2;
        out.maxLocals = 2;
        node.methods.add(out);
    }
}
