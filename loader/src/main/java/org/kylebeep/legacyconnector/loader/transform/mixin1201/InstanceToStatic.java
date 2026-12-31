package org.kylebeep.legacyconnector.loader.transform.mixin1201;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * An instance method without parameters that became a static method of the same class taking the instance as a parameter: every block entity's
 * {@code tick()} is {@code tick(Level, BlockPos, BlockState, <its class>)} since 1.17. An instance handler cannot be injected into a static method, so a
 * static bridge takes the injector: it receives the target's parameters (any injector here may capture all of them) and calls the mod's handler on the
 * instance among them. The handler's own {@code this} is the block entity it always was.
 */
final class InstanceToStatic {
    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    /** Injectors whose handler takes the target's parameters after its own (not {@code @ModifyArg}; not {@code @ModifyVariable}, whose variables moved). */
    private static final Set<String> CAPTURING = Set.of("Lorg/spongepowered/asm/mixin/injection/Redirect;", "Lorg/spongepowered/asm/mixin/injection/ModifyConstant;",
            "Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;", "Lcom/llamalad7/mixinextras/injector/ModifyReturnValue;",
            "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;");

    private InstanceToStatic() {}

    /** The bridges made for {@code handler}'s selectors of such methods; those selectors leave the handler, which keeps the others. */
    static List<MethodNode> bridge(ClassNode node, MethodNode handler, List<AnnotationNode> injectors, List<String> hosts, HostIndex idx,
            Map<AnnotationNode, List<String>> hints, InjectionRepair.Counts counts) {
        List<MethodNode> bridges = new ArrayList<>();
        if ((handler.access & Opcodes.ACC_STATIC) != 0 || hosts.size() != 1 || annotated(handler.visibleParameterAnnotations) || annotated(handler.invisibleParameterAnnotations)) return bridges;
        String owner = hosts.get(0);
        for (AnnotationNode a : injectors) {
            boolean inject = INJECT.equals(a.desc);
            if (!inject && !CAPTURING.contains(a.desc)) continue;
            Type[] own = Type.getArgumentTypes(handler.desc);
            if (inject && (own.length != 1 || HandlerResigner.callbackIndex(own) != 0)) continue;   // captured locals are another method's
            List<Object> methods = InjectionRepair.stringList(a, "method");
            if (methods == null) continue;
            List<String> hs = hints.getOrDefault(a, List.of());
            List<Object> left = new ArrayList<>();
            List<String> leftHints = new ArrayList<>();
            for (int i = 0; i < methods.size(); i++) {
                String hint = i < hs.size() ? hs.get(i) : null;
                String selector = methods.get(i) instanceof String s ? target(s, hint, owner, idx) : null;
                if (selector == null) {
                    left.add(methods.get(i));
                    leftHints.add(hint);
                    continue;
                }
                MethodNode b = bridgeTo(node, handler, a, selector, owner, inject, bridges.size());
                bridges.add(b);
                counts.repaired++;
                counts.notes.add("Mixin " + node.name + "." + handler.name + ": injection into " + methods.get(i) + " moved to the static " + selector
                        + " (1.21.1 passes the instance; a static bridge calls the handler on it)");
            }
            if (left.size() == methods.size()) continue;
            if (left.isEmpty()) {
                if (handler.visibleAnnotations != null) handler.visibleAnnotations.remove(a);
                if (handler.invisibleAnnotations != null) handler.invisibleAnnotations.remove(a);
            } else {
                InjectionRepair.setList(a, "method", left);
                if (hints.containsKey(a)) hints.put(a, leftHints);
            }
        }
        node.methods.addAll(bridges);
        return bridges;
    }

    /** {@code name + new descriptor} of the static method that took over the instance method {@code selector} names, or null. */
    private static String target(String selector, String hint, String owner, HostIndex idx) {
        Matcher m = InjectionRepair.SELECTOR.matcher(selector);
        if (!m.matches() || m.group(1) != null && !m.group(1).equals("L" + owner + ";")) return null;
        String name = m.group(2);
        String old = m.group(3) != null ? m.group(3) : hint;
        if (old == null || !old.startsWith("()") || name.startsWith("<")) return null;
        HostIndex.Lookup lk = idx.methods(owner, name);
        if (lk == null || lk.chain().contains(old)) return null;
        String found = null;
        for (String d : lk.declared()) {
            if (!Boolean.TRUE.equals(idx.isStatic(owner, name, d)) || !Type.getReturnType(d).equals(Type.getReturnType(old)) || self(d, owner) < 0) continue;
            if (found != null) return null;
            found = d;
        }
        return found == null ? null : name + found;
    }

    /** The index of the one parameter of type {@code owner}, or -1. */
    private static int self(String desc, String owner) {
        Type[] args = Type.getArgumentTypes(desc);
        int at = -1;
        for (int i = 0; i < args.length; i++) {
            if (args[i].getSort() != Type.OBJECT || !args[i].getInternalName().equals(owner)) continue;
            if (at >= 0) return -1;
            at = i;
        }
        return at;
    }

    private static MethodNode bridgeTo(ClassNode node, MethodNode handler, AnnotationNode a, String selector, String owner, boolean inject, int n) {
        String desc = selector.substring(selector.indexOf('('));
        Type[] own = Type.getArgumentTypes(handler.desc);
        Type[] target = Type.getArgumentTypes(desc);
        List<Type> args = new ArrayList<>();
        if (!inject) args.addAll(List.of(own));
        args.addAll(List.of(target));
        if (inject) args.addAll(List.of(own));
        Type ret = Type.getReturnType(handler.desc);
        MethodNode b = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, handler.name + "$lcStatic" + n, Type.getMethodDescriptor(ret, args.toArray(new Type[0])), null, null);
        int[] slot = new int[args.size() + 1];
        for (int i = 0; i < args.size(); i++) slot[i + 1] = slot[i] + args.get(i).getSize();
        int firstOwn = inject ? target.length : 0;
        int firstTarget = inject ? 0 : own.length;
        b.instructions.add(new VarInsnNode(Opcodes.ALOAD, slot[firstTarget + self(desc, owner)]));
        b.instructions.add(new TypeInsnNode(Opcodes.CHECKCAST, node.name));
        for (int i = 0; i < own.length; i++) b.instructions.add(new VarInsnNode(own[i].getOpcode(Opcodes.ILOAD), slot[firstOwn + i]));
        b.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, node.name, handler.name, handler.desc, false));
        b.instructions.add(new InsnNode(ret.getOpcode(Opcodes.IRETURN)));
        b.maxLocals = slot[args.size()];
        b.maxStack = 2 + slot[args.size()];
        AnnotationNode copy = copy(a);
        InjectionRepair.setList(copy, "method", new ArrayList<>(List.of(selector)));
        if (handler.visibleAnnotations != null && handler.visibleAnnotations.contains(a)) b.visibleAnnotations = new ArrayList<>(List.of(copy));
        else b.invisibleAnnotations = new ArrayList<>(List.of(copy));
        return b;
    }

    static AnnotationNode copy(AnnotationNode a) {
        AnnotationNode c = new AnnotationNode(a.desc);
        a.accept(c);
        return c;
    }

    private static boolean annotated(List<AnnotationNode>[] parameters) {
        if (parameters != null) for (List<AnnotationNode> p : parameters) if (p != null && !p.isEmpty()) return true;
        return false;
    }
}
