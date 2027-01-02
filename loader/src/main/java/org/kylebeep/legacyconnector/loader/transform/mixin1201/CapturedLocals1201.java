package org.kylebeep.legacyconnector.loader.transform.mixin1201;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeMap;
import java.util.Map;
import java.util.HashMap;
import java.util.regex.Matcher;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.LocalVariableNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Injection points that depend on what a method body looks like inside, where 1.21.1's body differs: the locals an {@code @Inject} handler captures
 * ({@code Y} rows of mixin-targets.tsv) and the count of a {@code JUMP} point ({@code J} rows). Mixin compares the captured types with the locals in scope and
 * skips a handler that does not fit ("LVT has incompatible changes", a warning only), so the hook was lost without an error. Last step of the repair: the
 * selectors and target parameters are 1.21.1's by then.
 *
 * <p>Without a row, the captured types are looked up, in order, among the locals 1.21.1's code holds at the point: a method that only gained locals
 * (NeoForge's events and their flags) still holds the old ones in the old order. The handler then takes the added ones too and ignores them. Only when
 * there is exactly one way to place the captured types; else the handler stays as it was (Mixin skips it).
 */
final class CapturedLocals1201 {
    private CapturedLocals1201() {}

    /** The rows alone, without the game's code to look at. */
    static boolean apply(ClassNode node, List<String> hosts, InjectionRepair.Counts counts) {
        return apply(node, hosts, null, counts);
    }

    static boolean apply(ClassNode node, List<String> hosts, HostIndex idx, InjectionRepair.Counts counts) {
        boolean changed = false;
        for (MethodNode handler : new ArrayList<>(node.methods)) {
            List<String> hooks = InjectionRepair.hookLines(handler);
            List<MethodNode> before = new ArrayList<>(node.methods);
            try {
                for (AnnotationNode a : InjectionRepair.injectorAnnotations(handler)) {
                    changed |= jumps(a, hosts, node.name + "." + handler.name, counts);
                    if (a.desc.endsWith("/injection/Inject;") && InjectionRepair.hasLocalsCapture(a)) changed |= locals(node, handler, a, hosts, counts) || insertedLocals(node, handler, a, hosts, idx, counts);
                }
            } catch (RuntimeException e) {
                changed = true;
                InjectionRepair.dropBroken(node, handler, hooks, before, e, counts);
            }
        }
        return changed;
    }

    private static List<Matcher> selectors(AnnotationNode a) {
        List<Matcher> out = new ArrayList<>();
        List<Object> methods = InjectionRepair.stringList(a, "method");
        if (methods != null) for (Object o : methods) {
            Matcher m = InjectionRepair.SELECTOR.matcher(String.valueOf(o));
            if (m.matches()) out.add(m);
        }
        return out;
    }

    /** {@code @At(value = "JUMP", opcode, ordinal)}: 1.21.1's body makes another jump of that kind before the one meant. */
    private static boolean jumps(AnnotationNode a, List<String> hosts, String id, InjectionRepair.Counts counts) {
        AnnotationNode at = InjectionRepair.singleAt(a);
        if (at == null || at.values == null || !at.values.contains("JUMP")) return false;
        Integer opcode = InjectionRepair.intValue(at, "opcode"), ordinal = InjectionRepair.intValue(at, "ordinal");
        List<Matcher> selectors = selectors(a);
        if (opcode == null || ordinal == null || selectors.size() != 1) return false;
        for (String host : hosts) {
            Integer now = TargetRemap.jumpOrdinal(host, selectors.get(0).group(2), selectors.get(0).group(3), opcode, ordinal);
            if (now == null) continue;
            at.values.set(at.values.indexOf("ordinal") + 1, now);
            counts.repaired++;
            counts.notes.add("Mixin " + id + ": jump " + ordinal + " of " + selectors.get(0).group(2) + " is jump " + now + " in 1.21.1");
            return true;
        }
        return false;
    }

    /** The injector moves to a wrapper that captures 1.21.1's locals and hands the mod's handler its own. */
    private static boolean locals(ClassNode node, MethodNode handler, AnnotationNode a, List<String> hosts, InjectionRepair.Counts counts) {
        List<Matcher> selectors = selectors(a);
        if (selectors.size() != 1) return false;
        Type[] ha = Type.getArgumentTypes(handler.desc);
        int cb = HandlerResigner.callbackIndex(ha);
        if (cb < 0 || cb == ha.length - 1) return false;
        List<Type> captured = Arrays.asList(ha).subList(cb + 1, ha.length);
        for (String host : hosts) {
            for (TargetRemap.LocalsMove row : TargetRemap.localsMoves(host, selectors.get(0).group(2))) {
                if (!Arrays.asList(ha).subList(0, cb).equals(Arrays.asList(Type.getArgumentTypes(row.desc())))) continue;
                if (captured.size() > row.olds().size() || !row.olds().subList(0, captured.size()).equals(captured)) continue;
                MethodNode w = wrapper(node, handler, a, ha, cb, captured, row);
                if (w == null) continue;
                node.methods.add(w);
                counts.repaired++;
                counts.handlersChanged++;
                counts.notes.add("Mixin " + node.name + "." + handler.name + ": the locals captured in " + row.name() + " are taken from where 1.21.1 holds them");
                return true;
            }
        }
        return false;
    }

    private static MethodNode wrapper(ClassNode node, MethodNode handler, AnnotationNode a, Type[] ha, int cb, List<Type> captured, TargetRemap.LocalsMove row) {
        int width = 0;
        for (int i = 0; i < captured.size(); i++) for (int n : row.reads(i)) width = Math.max(width, n + 1);
        List<Type> args = new ArrayList<>(Arrays.asList(ha).subList(0, cb + 1));
        args.addAll(row.news().subList(0, width));
        if (args.equals(Arrays.asList(ha)) && row.sources().subList(0, captured.size()).stream().noneMatch(s -> s.contains("@"))) return null; // as it was
        boolean isStatic = (handler.access & Opcodes.ACC_STATIC) != 0;
        MethodNode w = new MethodNode(Opcodes.ACC_PRIVATE | (isStatic ? Opcodes.ACC_STATIC : 0), handler.name + "$mcc1201l",
                Type.getMethodDescriptor(Type.VOID_TYPE, args.toArray(new Type[0])), null, null);
        for (MethodNode m : node.methods) if (m.name.equals(w.name) && m.desc.equals(w.desc)) return null;
        int[] slots = new int[args.size()];
        int slot = isStatic ? 0 : 1;
        for (int i = 0; i < slots.length; i++) {
            slots[i] = slot;
            slot += args.get(i).getSize();
        }
        if (!isStatic) w.visitVarInsn(Opcodes.ALOAD, 0);
        for (int i = 0; i <= cb; i++) w.visitVarInsn(ha[i].getOpcode(Opcodes.ILOAD), slots[i]);
        for (int i = 0; i < captured.size(); i++) {
            List<Type> read = new ArrayList<>();
            for (int n : row.reads(i)) {
                int at = n < 0 ? -1 - n : cb + 1 + n;
                read.add(args.get(at));
                w.instructions.add(new VarInsnNode(args.get(at).getOpcode(Opcodes.ILOAD), slots[at]));
            }
            String helper = row.helper(i);
            if (helper != null) {
                int dot = helper.lastIndexOf('.');
                w.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, helper.substring(0, dot), helper.substring(dot + 1),
                        Type.getMethodDescriptor(captured.get(i), read.toArray(new Type[0])), false));
            } else if (!read.equals(List.of(captured.get(i)))) {
                return null;
            }
        }
        w.instructions.add(new MethodInsnNode(isStatic ? Opcodes.INVOKESTATIC : Opcodes.INVOKESPECIAL, node.name, handler.name, handler.desc,
                (node.access & Opcodes.ACC_INTERFACE) != 0));
        w.instructions.add(new InsnNode(Opcodes.RETURN));
        w.maxLocals = slot;
        w.maxStack = slot + 2 * ha.length + 1;
        if (handler.visibleAnnotations != null && handler.visibleAnnotations.remove(a)) w.visibleAnnotations = new ArrayList<>(List.of(a));
        else if (handler.invisibleAnnotations != null && handler.invisibleAnnotations.remove(a)) w.invisibleAnnotations = new ArrayList<>(List.of(a));
        else return null;
        TargetRemap.retire(handler);
        return w;
    }

    // ---- locals the method gained ------------------------------------------------------------------------------------------

    private static boolean insertedLocals(ClassNode node, MethodNode handler, AnnotationNode a, List<String> hosts, HostIndex idx, InjectionRepair.Counts counts) {
        if (idx == null || InjectionRepair.injectorAnnotations(handler).size() != 1 || handler.visibleParameterAnnotations != null || handler.invisibleParameterAnnotations != null) return false;
        List<Matcher> selectors = selectors(a);
        AnnotationNode at = InjectionRepair.singleAt(a);
        if (selectors.size() != 1 || at == null || a.values.contains("slice")) return false;
        Matcher m = selectors.get(0);
        List<String> owners = m.group(1) != null ? List.of(m.group(1).substring(1, m.group(1).length() - 1)) : hosts;
        if (owners.size() != 1) return false;
        Type[] ha = Type.getArgumentTypes(handler.desc);
        int cb = HandlerResigner.callbackIndex(ha);
        if (cb < 0 || cb == ha.length - 1) return false;
        String desc = m.group(3);
        if (desc == null) {
            HostIndex.Lookup lk = idx.methods(owners.get(0), m.group(2));
            if (lk == null || lk.declared().size() != 1) return false;
            desc = lk.declared().get(0);
        }
        if (!Arrays.asList(ha).subList(0, cb).equals(Arrays.asList(Type.getArgumentTypes(desc)))) return false;
        MethodNode code = idx.code(owners.get(0), m.group(2), desc);
        if (code == null) return false;
        List<Type> captured = Arrays.asList(ha).subList(cb + 1, ha.length);
        List<ParamAlignment.Insert> inserts = null;
        List<Type> placed = null;
        for (int point : points(code, at)) {
            List<Type> locals = localsAt(code, point);
            if (locals == null) return false;
            if (locals.size() >= captured.size() && locals.subList(0, captured.size()).equals(captured)) return false; // fits as it is
            int[] where = place(captured, locals, idx);
            if (where == null) return false;
            List<ParamAlignment.Insert> here = new ArrayList<>();
            List<Type> types = new ArrayList<>();
            for (int k = 0, i = 0; k <= where[where.length - 1]; k++) {
                if (i < where.length && where[i] == k) {
                    types.add(locals.get(k));
                    i++;
                } else here.add(new ParamAlignment.Insert(cb + 1 + i, locals.get(k).getDescriptor()));
            }
            // every occurrence of the point has to ask for the same handler
            if (inserts != null && (!inserts.equals(here) || !placed.equals(types))) return false;
            inserts = here;
            placed = types;
        }
        if (inserts == null) return false;
        // a local held as a subtype of the captured type (ServerPlayer for Player): the parameter takes the type the method holds
        Type[] typed = ha.clone();
        for (int i = 0; i < placed.size(); i++) typed[cb + 1 + i] = placed.get(i);
        String newDesc = Type.getMethodDescriptor(Type.getReturnType(handler.desc), typed);
        if (inserts.isEmpty() && newDesc.equals(handler.desc)) return false;
        if (!newDesc.equals(handler.desc)) {
            handler.signature = SugarSignature.carry(handler.signature, handler.desc, newDesc);
            handler.desc = newDesc;
        }
        if (!inserts.isEmpty() && !HandlerResigner.resign(handler, inserts)) return false;
        counts.repaired++;
        counts.handlersChanged++;
        counts.notes.add("Mixin " + node.name + "." + handler.name + ": the locals captured in " + m.group(2) + " are placed among the ones 1.21.1 holds there");
        return true;
    }

    /** The instructions an {@code @At} names, or none when its form is not understood. */
    private static List<Integer> points(MethodNode code, AnnotationNode at) {
        String value = null, target = null;
        for (int i = 0; at.values != null && i + 1 < at.values.size(); i += 2) {
            Object v = at.values.get(i + 1);
            switch (String.valueOf(at.values.get(i))) {
                case "value" -> value = String.valueOf(v);
                case "target" -> target = String.valueOf(v);
                case "ordinal" -> { }
                case "shift" -> {
                    if (v instanceof String[] e && "BY".equals(e[1])) return List.of();
                }
                case "remap" -> { }
                default -> {
                    return List.of();
                }
            }
        }
        List<Integer> out = new ArrayList<>();
        int i = 0;
        for (AbstractInsnNode insn : code.instructions) {
            if ("RETURN".equals(value) || "TAIL".equals(value)) {
                if (insn.getOpcode() >= Opcodes.IRETURN && insn.getOpcode() <= Opcodes.RETURN) out.add(i);
            } else if (target != null && ("INVOKE".equals(value) || "INVOKE_ASSIGN".equals(value)) && insn instanceof MethodInsnNode c) {
                if (target.equals("L" + c.owner + ";" + c.name + c.desc)) out.add(i);
            } else if (target != null && "FIELD".equals(value) && insn instanceof FieldInsnNode f) {
                Integer opcode = InjectionRepair.intValue(at, "opcode");
                if (target.equals("L" + f.owner + ";" + f.name + ":" + f.desc) && (opcode == null || opcode == -1 || opcode == f.getOpcode())) out.add(i);
            }
            i++;
        }
        if ("TAIL".equals(value)) return out.isEmpty() ? out : List.of(out.get(out.size() - 1));
        Integer ordinal = InjectionRepair.intValue(at, "ordinal");
        if (ordinal == null || ordinal < 0) return out;
        return ordinal < out.size() ? List.of(out.get(ordinal)) : List.of();
    }

    /** The types of the locals after the parameters at an instruction, by slot, as Mixin hands them to a capturing handler; null when one is not known. */
    static List<Type> localsAt(MethodNode code, int point) {
        int first = (code.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1;
        for (Type t : Type.getArgumentTypes(code.desc)) first += t.getSize();
        if (code.localVariables == null || code.localVariables.isEmpty()) return null;
        AbstractInsnNode[] insns = code.instructions.toArray();
        TreeMap<Integer, Type> slots = new TreeMap<>();
        for (LocalVariableNode v : code.localVariables) {
            if (v.index >= first && code.instructions.indexOf(v.start) <= point && point < code.instructions.indexOf(v.end)) slots.put(v.index, Type.getType(v.desc));
        }
        // the compiler's own locals (a for-each loop's iterator) have no name: those stored before a loop that runs around the point
        Map<Integer, Integer> unnamed = new HashMap<>();
        for (int j = 0; j < point; j++) {
            if (insns[j] instanceof VarInsnNode s && s.getOpcode() >= Opcodes.ISTORE && s.getOpcode() <= Opcodes.ASTORE && s.var >= first) {
                if (named(code, s.var, j)) unnamed.remove(s.var);
                else unnamed.put(s.var, j);
            }
        }
        for (Map.Entry<Integer, Integer> e : unnamed.entrySet()) {
            if (slots.containsKey(e.getKey()) || !loopAround(code, e.getValue(), point)) continue;
            Type type = stored((VarInsnNode) insns[e.getValue()]);
            if (type == null) return null;
            slots.put(e.getKey(), type);
        }
        return new ArrayList<>(slots.values());
    }

    /** Whether the store at {@code store} starts a variable the local variable table names. */
    private static boolean named(MethodNode code, int slot, int store) {
        for (LocalVariableNode v : code.localVariables) {
            if (v.index != slot) continue;
            int start = code.instructions.indexOf(v.start), end = code.instructions.indexOf(v.end);
            if (start <= store && store < end) return true;
            // the range begins right after the first store: only labels and line numbers may lie between
            if (start > store) {
                AbstractInsnNode n = code.instructions.get(store).getNext();
                while (n != null && n.getOpcode() < 0) {
                    if (n == v.start) return true;
                    n = n.getNext();
                }
            }
        }
        return false;
    }

    private static boolean loopAround(MethodNode code, int store, int point) {
        int i = 0;
        for (AbstractInsnNode insn : code.instructions) {
            if (i > point && insn instanceof JumpInsnNode jump) {
                int to = code.instructions.indexOf(jump.label);
                if (to > store && to <= point) return true;
            }
            i++;
        }
        return false;
    }

    private static Type stored(VarInsnNode store) {
        switch (store.getOpcode()) {
            case Opcodes.ISTORE:
                return Type.INT_TYPE;
            case Opcodes.LSTORE:
                return Type.LONG_TYPE;
            case Opcodes.FSTORE:
                return Type.FLOAT_TYPE;
            case Opcodes.DSTORE:
                return Type.DOUBLE_TYPE;
            default:
                AbstractInsnNode p = store.getPrevious();
                while (p != null && p.getOpcode() < 0) p = p.getPrevious();
                if (p instanceof MethodInsnNode c && Type.getReturnType(c.desc).getSort() >= Type.ARRAY) return Type.getReturnType(c.desc);
                if (p instanceof FieldInsnNode f && Type.getType(f.desc).getSort() >= Type.ARRAY) return Type.getType(f.desc);
                if (p instanceof TypeInsnNode t && t.getOpcode() == Opcodes.CHECKCAST) return Type.getObjectType(t.desc);
                return null;
        }
    }

    /** Where each captured type stands among the locals, keeping their order; null unless there is exactly one such placing. */
    static int[] place(List<Type> captured, List<Type> locals, HostIndex idx) {
        int n = captured.size();
        int[] first = new int[n], last = new int[n];
        for (int i = 0, k = 0; i < n; i++, k++) {
            while (k < locals.size() && !holds(captured.get(i), locals.get(k), idx)) k++;
            if (k == locals.size()) return null;
            first[i] = k;
        }
        for (int i = n - 1, k = locals.size() - 1; i >= 0; i--, k--) {
            while (k >= 0 && !holds(captured.get(i), locals.get(k), idx)) k--;
            if (k < 0) return null;
            last[i] = k;
        }
        return Arrays.equals(first, last) ? first : null;
    }

    private static boolean holds(Type captured, Type local, HostIndex idx) {
        return captured.equals(local) || captured.getSort() == Type.OBJECT && local.getSort() == Type.OBJECT
                && idx.allSupers(local.getInternalName()).contains(captured.getInternalName());
    }
}
