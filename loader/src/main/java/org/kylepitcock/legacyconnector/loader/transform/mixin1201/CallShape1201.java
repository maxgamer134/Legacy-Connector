package org.kylepitcock.legacyconnector.loader.transform.mixin1201;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A {@code @WrapOperation} or {@code @Redirect} of a call that 1.21.1 makes on another receiver with other operands ({@code W} rows of
 * {@code mixin-targets.tsv}): 1.19.2 drew GUI text with {@code font.drawShadow(poseStack, text, x, y, color)}, 1.21.1 with
 * {@code graphics.drawString(font, text, x, y, color)}. The handler gets a wrapper of the new call's shape that rebuilds the old operands and, for
 * {@code @WrapOperation}, an {@code Operation} taking the old operands that calls the new one; the injector annotation moves to the wrapper.
 *
 * <pre>
 * W  oldOwner  name  oldDesc  newOwner  newName  newDesc  operands  operation
 * </pre>
 * Both calls are instance calls: the operands are the receiver, then the arguments. {@code operands}: one token per old operand, an index into the new
 * operands or {@code Helper.method@N} (a static helper of the migrate package taking new operand N). {@code operation}: {@code Helper.method@N...}, a
 * static helper taking the wrapper's {@code Operation} and the new operands N (comma free, joined by '+') and answering an {@code Operation} of the old
 * operands.
 */
public final class CallShape1201 {
    private static final String HELPER_PACKAGE = "org/kylepitcock/legacyconnector/v1_20_1/migrate/";
    static final String WRAP_OPERATION = "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;";
    static final String REDIRECT = "Lorg/spongepowered/asm/mixin/injection/Redirect;";
    static final String OPERATION = "com/llamalad7/mixinextras/injector/wrapoperation/Operation";

    private CallShape1201() {}

    /** One {@code W} row. */
    public record Row(String newOwner, String newName, String newDesc, List<String> operands, String operation) {
        /** The {@code @At} target string of the new call. */
        public String target() {
            return "L" + newOwner + ";" + newName + newDesc;
        }
    }

    /**
     * Moves {@code annotation} of {@code handler} to a wrapper of the row's new call; true when done. The handler must take exactly the old operands
     * (and, for {@code @WrapOperation}, the {@code Operation} after them).
     */
    public static boolean wrap(ClassNode node, MethodNode handler, AnnotationNode annotation, String oldOwner, String oldDesc, Row row) {
        boolean wrapOp = WRAP_OPERATION.equals(annotation.desc);
        if (!wrapOp && !REDIRECT.equals(annotation.desc)) return false;
        List<Type> oldOps = new ArrayList<>();
        oldOps.add(Type.getObjectType(oldOwner));
        oldOps.addAll(List.of(Type.getArgumentTypes(oldDesc)));
        List<Type> newOps = new ArrayList<>();
        newOps.add(Type.getObjectType(row.newOwner()));
        newOps.addAll(List.of(Type.getArgumentTypes(row.newDesc())));
        Type[] ha = Type.getArgumentTypes(handler.desc);
        int expected = oldOps.size() + (wrapOp ? 1 : 0);
        if (ha.length != expected || row.operands().size() != oldOps.size()) return false;
        for (int i = 0; i < oldOps.size(); i++) if (!ha[i].equals(oldOps.get(i))) return false;
        if (wrapOp && !ha[oldOps.size()].getInternalName().equals(OPERATION)) return false;
        if (wrapOp && row.operation() == null) return false;
        if (!Type.getReturnType(handler.desc).equals(Type.getReturnType(oldDesc)) || !Type.getReturnType(oldDesc).equals(Type.getReturnType(row.newDesc()))) return false;

        boolean isStatic = (handler.access & Opcodes.ACC_STATIC) != 0;
        List<Type> wrapperArgs = new ArrayList<>(newOps);
        if (wrapOp) wrapperArgs.add(Type.getObjectType(OPERATION));
        String desc = Type.getMethodDescriptor(Type.getReturnType(handler.desc), wrapperArgs.toArray(new Type[0]));
        String name = handler.name + "$mcc1201call";
        for (MethodNode m : node.methods) if (m.name.equals(name)) return false;
        int[] slots = new int[wrapperArgs.size()];
        int slot = isStatic ? 0 : 1;
        for (int i = 0; i < wrapperArgs.size(); i++) {
            slots[i] = slot;
            slot += wrapperArgs.get(i).getSize();
        }
        MethodNode w = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC | (isStatic ? Opcodes.ACC_STATIC : 0), name, desc, null, null);
        if (!isStatic) w.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        for (int p = 0; p < oldOps.size(); p++) {
            String tok = row.operands().get(p).trim();
            int at = tok.indexOf('@');
            if (at < 0) {
                int i = Integer.parseInt(tok);
                Type t = newOps.get(i);
                if (!t.equals(oldOps.get(p))) return false;
                w.instructions.add(new VarInsnNode(t.getOpcode(Opcodes.ILOAD), slots[i]));
                continue;
            }
            int i = Integer.parseInt(tok.substring(at + 1));
            w.instructions.add(new VarInsnNode(newOps.get(i).getOpcode(Opcodes.ILOAD), slots[i]));
            w.instructions.add(helper(tok.substring(0, at), "(" + newOps.get(i).getDescriptor() + ")" + oldOps.get(p).getDescriptor()));
        }
        if (wrapOp) {
            String tok = row.operation().trim();
            int at = tok.indexOf('@');
            StringBuilder hd = new StringBuilder("(L" + OPERATION + ";");
            w.instructions.add(new VarInsnNode(Opcodes.ALOAD, slots[newOps.size()]));
            if (at >= 0 && at + 1 < tok.length()) for (String n : tok.substring(at + 1).split("\\+")) {
                int i = Integer.parseInt(n.trim());
                w.instructions.add(new VarInsnNode(newOps.get(i).getOpcode(Opcodes.ILOAD), slots[i]));
                hd.append(newOps.get(i).getDescriptor());
            }
            hd.append(")L").append(OPERATION).append(';');
            w.instructions.add(helper(at < 0 ? tok : tok.substring(0, at), hd.toString()));
        }
        boolean itf = (node.access & Opcodes.ACC_INTERFACE) != 0;
        w.instructions.add(new MethodInsnNode(isStatic ? Opcodes.INVOKESTATIC : Opcodes.INVOKESPECIAL, node.name, handler.name, handler.desc, itf));
        w.instructions.add(new InsnNode(Type.getReturnType(desc).getOpcode(Opcodes.IRETURN)));
        w.maxLocals = slot;
        w.maxStack = slot + 4;
        // the annotation moves to the wrapper, aimed at the new call
        for (List<AnnotationNode> l : java.util.Arrays.asList(handler.invisibleAnnotations, handler.visibleAnnotations)) if (l != null) l.remove(annotation);
        setTarget(annotation, row.target());
        if (w.visibleAnnotations == null) w.visibleAnnotations = new ArrayList<>();
        w.visibleAnnotations.add(annotation);
        node.methods.add(w);
        return true;
    }

    private static MethodInsnNode helper(String token, String desc) {
        int dot = token.lastIndexOf('.');
        String cls = token.substring(0, dot);
        if (!cls.contains("/")) cls = HELPER_PACKAGE + cls;
        return new MethodInsnNode(Opcodes.INVOKESTATIC, cls, token.substring(dot + 1), desc, false);
    }

    /** Sets {@code target} of the annotation's {@code @At}(s). */
    @SuppressWarnings("unchecked")
    private static void setTarget(AnnotationNode injector, String target) {
        if (injector.values == null) return;
        for (int i = 0; i + 1 < injector.values.size(); i += 2) {
            if (!"at".equals(injector.values.get(i))) continue;
            Object v = injector.values.get(i + 1);
            List<AnnotationNode> ats = v instanceof AnnotationNode a ? List.of(a) : v instanceof List<?> l ? (List<AnnotationNode>) l : List.of();
            for (AnnotationNode at : ats) {
                if (at.values == null) continue;
                for (int j = 0; j + 1 < at.values.size(); j += 2) if ("target".equals(at.values.get(j))) at.values.set(j + 1, target);
            }
        }
    }
}
