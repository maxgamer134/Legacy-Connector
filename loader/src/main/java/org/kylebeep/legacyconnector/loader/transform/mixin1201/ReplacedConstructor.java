package org.kylebeep.legacyconnector.loader.transform.mixin1201;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * An {@code @Inject} at the end of a constructor that 1.21.1 replaced by one taking other values (1.16's {@code HumanoidModel(Function, float, float, int,
 * int)} is {@code HumanoidModel(ModelPart, Function)}): the hook usually sets up fields of the mixin, and without it every other method of the mixin finds
 * them null. It moves to the end of the constructor the others lead to. A handler that reads none of its old arguments takes the callback alone; one that
 * reads only primitives takes the new constructor's arguments, and gets each old value from the argument of the same type where there is exactly one of
 * each (a player model's {@code slim}), else zero (its inflation). A handler that reads an old object stays as it was.
 */
final class ReplacedConstructor {
    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String CALLBACK = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;";

    private ReplacedConstructor() {}

    static boolean apply(MethodNode handler, List<AnnotationNode> injectors, List<String> hosts, HostIndex idx, String id, InjectionRepair.Counts counts) {
        if (injectors.size() != 1 || (handler.access & Opcodes.ACC_STATIC) != 0) return false;
        AnnotationNode a = injectors.get(0);
        if (!INJECT.equals(a.desc) || InjectionRepair.hasLocalsCapture(a) || !atReturns(a)) return false;
        List<Object> methods = InjectionRepair.stringList(a, "method");
        if (methods == null || methods.size() != 1 || !(methods.get(0) instanceof String text)) return false;
        Matcher m = InjectionRepair.SELECTOR.matcher(text);
        if (!m.matches() || !"<init>".equals(m.group(2))) return false;
        List<String> owners = m.group(1) != null ? List.of(m.group(1).substring(1, m.group(1).length() - 1)) : hosts;
        if (owners.size() != 1 || !idx.hasClass(owners.get(0))) return false;
        String owner = owners.get(0);
        Type[] ha = Type.getArgumentTypes(handler.desc);
        int cb = ha.length - 1;
        if (cb < 0 || !ha[cb].getDescriptor().equals(CALLBACK) || annotated(handler.visibleParameterAnnotations)
                || annotated(handler.invisibleParameterAnnotations)) return false;
        Type[] captured = Arrays.copyOf(ha, cb);
        HostIndex.Lookup lk = idx.methods(owner, "<init>");
        if (lk == null || lk.declared().isEmpty()) return false;
        String old = m.group(3);
        if (old != null && lk.declared().contains(old)) return false;
        if (old == null) {
            if (cb == 0) return false;
            old = Type.getMethodDescriptor(Type.VOID_TYPE, captured);
        }
        // a constructor that still takes what the handler or its selector names (parameters added) is the other repairs' work, as is a table row
        for (String d : lk.declared()) {
            Type[] now = Type.getArgumentTypes(d);
            if (cb > 0 && inOrder(captured, now) || Type.getArgumentTypes(old).length > 0 && inOrder(Type.getArgumentTypes(old), now)) return false;
        }
        if (TargetRemap.movedConstructor(owner, old) != null || TargetRemap.method(owner, "<init>", old, idx.allSupers(owner)) != null) return false;
        String target = widest(lk.declared());
        if (target == null) return false;

        int end = 1;
        for (Type t : captured) end += t.getSize();
        boolean reads = false;
        for (AbstractInsnNode in = handler.instructions.getFirst(); in != null; in = in.getNext()) {
            int v = in instanceof VarInsnNode vi ? vi.var : in instanceof IincInsnNode ii ? ii.var : -1;
            if (v < 1 || v >= end) continue;
            reads = true;
            if (in instanceof VarInsnNode vi && vi.getOpcode() == Opcodes.ALOAD) return false; // an object the new constructor does not have
        }
        Type[] now = reads ? Type.getArgumentTypes(target) : new Type[0];
        int[] slots = new int[now.length];
        int in = 1;
        for (int i = 0; i < now.length; i++) {
            slots[i] = in;
            in += now[i].getSize();
        }
        int callbackIn = in;
        // copied aside first: the old and the new parameters share slots
        int temp = Math.max(handler.maxLocals, Math.max(callbackIn, end) + 1);
        InsnList entry = new InsnList();
        entry.add(new VarInsnNode(Opcodes.ALOAD, callbackIn));
        entry.add(new VarInsnNode(Opcodes.ASTORE, temp));
        int next = temp + 1;
        int[] from = new int[captured.length];
        for (int i = 0; i < captured.length; i++) {
            from[i] = -1;
            int same = reads && count(captured, captured[i]) == 1 && count(now, captured[i]) == 1 ? Arrays.asList(now).indexOf(captured[i]) : -1;
            if (same < 0) continue;
            entry.add(new VarInsnNode(captured[i].getOpcode(Opcodes.ILOAD), slots[same]));
            entry.add(new VarInsnNode(captured[i].getOpcode(Opcodes.ISTORE), next));
            from[i] = next;
            next += captured[i].getSize();
        }
        int slot = 1;
        for (int i = 0; i < captured.length; i++) {
            Type t = captured[i];
            if (reads) {
                entry.add(from[i] >= 0 ? new VarInsnNode(t.getOpcode(Opcodes.ILOAD), from[i]) : new InsnNode(zero(t)));
                entry.add(new VarInsnNode(t.getOpcode(Opcodes.ISTORE), slot));
            }
            slot += t.getSize();
        }
        entry.add(new VarInsnNode(Opcodes.ALOAD, temp));
        entry.add(new VarInsnNode(Opcodes.ASTORE, end));
        handler.instructions.insert(entry);
        Type[] args = Arrays.copyOf(now, now.length + 1);
        args[now.length] = ha[cb];
        handler.desc = Type.getMethodDescriptor(Type.VOID_TYPE, args);
        handler.signature = null;
        handler.parameters = null;
        handler.localVariables = null;
        handler.visibleParameterAnnotations = null;
        handler.invisibleParameterAnnotations = null;
        handler.maxLocals = next;
        handler.maxStack = Math.max(handler.maxStack, 2);
        methods.set(0, (m.group(1) != null ? m.group(1) : "") + "<init>" + target);
        counts.repaired++;
        counts.handlersChanged++;
        counts.notes.add("Mixin " + id + ": the constructor " + owner.replace('/', '.') + ".<init>" + old + " is gone; the injection runs at the end of <init>"
                + target + (reads ? ", its old values taken from the argument of the same type, else zero" : ""));
        return true;
    }

    private static boolean atReturns(AnnotationNode a) {
        Object v = InjectorCopy.value(a, "at");
        List<?> ats = v instanceof AnnotationNode single ? List.of(single) : v instanceof List<?> l ? l : List.of();
        for (Object o : ats) {
            if (!(o instanceof AnnotationNode at)) return false;
            Object kind = InjectorCopy.value(at, "value");
            if (!"RETURN".equals(kind) && !"TAIL".equals(kind)) return false;
        }
        return !ats.isEmpty();
    }

    /** The one constructor whose parameters begin with those of every other (a telescoping set, the others delegate to it), or null. */
    private static String widest(List<String> constructors) {
        for (String c : constructors) {
            Type[] all = Type.getArgumentTypes(c);
            boolean widest = true;
            for (String other : constructors) {
                Type[] some = Type.getArgumentTypes(other);
                widest &= some.length <= all.length && Arrays.equals(some, Arrays.copyOf(all, some.length));
            }
            if (widest) return c;
        }
        return null;
    }

    private static boolean inOrder(Type[] some, Type[] all) {
        int i = 0;
        for (Type t : all) if (i < some.length && some[i].equals(t)) i++;
        return i == some.length;
    }

    private static int count(Type[] types, Type t) {
        int n = 0;
        for (Type x : types) if (x.equals(t)) n++;
        return n;
    }

    private static int zero(Type t) {
        return switch (t.getSort()) {
            case Type.FLOAT -> Opcodes.FCONST_0;
            case Type.LONG -> Opcodes.LCONST_0;
            case Type.DOUBLE -> Opcodes.DCONST_0;
            case Type.OBJECT, Type.ARRAY -> Opcodes.ACONST_NULL;
            default -> Opcodes.ICONST_0;
        };
    }

    private static boolean annotated(List<AnnotationNode>[] parameters) {
        return parameters != null && Arrays.stream(parameters).anyMatch(p -> p != null && !p.isEmpty());
    }
}
