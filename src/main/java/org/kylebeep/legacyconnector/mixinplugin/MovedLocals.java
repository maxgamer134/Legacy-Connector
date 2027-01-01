package org.kylebeep.legacyconnector.mixinplugin;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiPredicate;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LocalVariableNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.transformer.ClassInfo;
import org.spongepowered.asm.util.Locals;

/**
 * An {@code @Inject} handler of a translated mod that captures local variables is skipped when the game's method has other ones at the point, even when the
 * difference is a variable the handler never reads: a loop's iterator that is gone, a hit that is now typed as a block hit. Mixin asks for a {@code @Surrogate}
 * with the variables that are there; each layout of the method the handler can be served from without a guess gets one, which passes the variables on.
 *
 * <p>Without a guess means: every variable the handler reads is found by its type (or a type below it), with as many variables of that type in scope as the
 * handler was written for, and either at its old place or at the place left when those it does not read and that are gone are taken out. What it does not read is passed
 * as zero or null. Everything else stays skipped as before.
 */
final class MovedLocals {
    private MovedLocals() {}

    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String SURROGATE = "Lorg/spongepowered/asm/mixin/injection/Surrogate;";
    private static final String CALLBACK = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo";
    /** Steps of Mixin's count of locals spent on one method at most: each count walks the method from its start. */
    private static final int MOST_STEPS = 4_000_000;

    /** Adds the surrogates to the mixin as Mixin keeps it; called before the mixins of {@code target} apply. */
    static void prepare(IMixinInfo mixin, ClassNode target) throws ReflectiveOperationException {
        if (LocalCaptureFrames.capturing(mixin.getClassNode(0)).isEmpty()) return;
        Method getState = mixin.getClass().getDeclaredMethod("getState");
        getState.setAccessible(true);
        Object state = getState.invoke(mixin);
        Field kept = state.getClass().getDeclaredField("classNode");
        kept.setAccessible(true);
        ClassNode node = (ClassNode) kept.get(state);
        ClassInfo info = ClassInfo.forName(node.name);
        if (info == null) return;
        for (MethodNode handler : List.copyOf(node.methods)) {
            List<MethodNode> added = new ArrayList<>();
            for (MethodNode method : targets(handler, target)) {
                added.addAll(add(node, handler, method, layouts(target, method), MovedLocals::below));
            }
            if (added.isEmpty()) continue;
            ClassInfo.Method known = info.findMethod(handler, ClassInfo.INCLUDE_ALL);
            Method addMethod = ClassInfo.class.getDeclaredMethod("addMethod", MethodNode.class);
            addMethod.setAccessible(true);
            for (MethodNode surrogate : added) {
                addMethod.invoke(info, surrogate);
                // Mixin has given the handler its name in the game's class already; it looks for a surrogate of that name
                ClassInfo.Method record = info.findMethod(surrogate, ClassInfo.INCLUDE_ALL);
                if (known != null && known.isRenamed() && record != null) record.renameTo(known.getName());
            }
            System.out.println("[LegacyConnector] " + mixin.getClassName() + "." + handler.name + ": finds its local variables among those of 1.21.1's "
                    + target.name.substring(target.name.lastIndexOf('/') + 1));
        }
    }

    /** The methods of the class a handler that captures locals hooks. */
    private static List<MethodNode> targets(MethodNode handler, ClassNode target) {
        List<MethodNode> out = new ArrayList<>();
        if (handler.visibleAnnotations == null) return out;
        for (AnnotationNode a : handler.visibleAnnotations) {
            if (!INJECT.equals(a.desc) || !(value(a, "locals") instanceof String[] capture) || !"CAPTURE_FAILSOFT".equals(capture[1])) continue;
            Object methods = value(a, "method");
            for (Object selector : methods instanceof List<?> l ? l : methods == null ? List.of() : List.of(methods)) {
                String name = LocalCaptureFrames.methodName(String.valueOf(selector));
                for (MethodNode m : target.methods) if (m.name.equals(name) && !out.contains(m)) out.add(m);
            }
        }
        return out;
    }

    private static Object value(AnnotationNode a, String key) {
        if (a.values == null) return null;
        for (int i = 0; i + 1 < a.values.size(); i += 2) if (key.equals(a.values.get(i))) return a.values.get(i + 1);
        return null;
    }

    /** What is in scope at any place of the method, as Mixin counts it: the types of the variables after the parameters. */
    private static Set<List<Type>> layouts(ClassNode owner, MethodNode method) {
        Set<List<Type>> out = new LinkedHashSet<>();
        int first = (method.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1;
        for (Type t : Type.getArgumentTypes(method.desc)) first += t.getSize();
        long steps = 0;
        int at = 0;
        for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext(), at++) {
            AbstractInsnNode before = insn.getPrevious();
            boolean changed = before instanceof LabelNode || before instanceof FrameNode
                    || before instanceof VarInsnNode v && v.getOpcode() >= Opcodes.ISTORE && v.getOpcode() <= Opcodes.ASTORE;
            if (!changed || (steps += at) > MOST_STEPS) continue;
            for (int compatibility : new int[] {org.spongepowered.asm.mixin.FabricUtil.COMPATIBILITY_LATEST, org.spongepowered.asm.mixin.FabricUtil.COMPATIBILITY_0_9_2}) {
                LocalVariableNode[] locals = Locals.getLocalsAt(owner, method, insn, compatibility);
                if (locals == null || locals.length <= first) continue;
                out.add(Arrays.stream(locals, first, locals.length).filter(Objects::nonNull).filter(l -> l.desc != null).map(l -> Type.getType(l.desc)).toList());
            }
        }
        return out;
    }

    /** The surrogates the handler gets for these layouts of {@code target}, already in the class. */
    static List<MethodNode> add(ClassNode mixin, MethodNode handler, MethodNode target, Collection<List<Type>> layouts, BiPredicate<Type, Type> below) {
        List<MethodNode> added = new ArrayList<>();
        Type[] arguments = Type.getArgumentTypes(handler.desc), passed = Type.getArgumentTypes(target.desc);
        if (arguments.length <= passed.length + 1 || !arguments[passed.length].getDescriptor().startsWith(CALLBACK)
                || !Arrays.equals(arguments, 0, passed.length, passed, 0, passed.length)) return added;
        List<Type> wanted = List.of(arguments).subList(passed.length + 1, arguments.length);
        boolean[] read = read(handler, arguments, passed.length + 1);
        for (List<Type> layout : layouts) {
            if (layout.isEmpty()) continue;
            int[] from = places(wanted, read, layout, below);
            if (from == null) continue;
            List<Type> there = layout.subList(0, Math.min(wanted.size(), layout.size())); // Mixin passes as many as the handler captures
            if (there.equals(wanted)) continue;
            List<Type> all = new ArrayList<>(List.of(arguments).subList(0, passed.length + 1));
            all.addAll(there);
            String desc = Type.getMethodDescriptor(Type.VOID_TYPE, all.toArray(Type[]::new));
            if (mixin.methods.stream().anyMatch(m -> m.name.equals(handler.name) && m.desc.equals(desc))) continue;
            MethodNode surrogate = surrogate(mixin.name, handler, desc, arguments, all, passed.length + 1, from);
            mixin.methods.add(mixin.methods.indexOf(handler) + 1, surrogate);
            added.add(surrogate);
        }
        return added;
    }

    /** Where in the layout each variable the handler captures is: its index, or -1 for one it does not read; null when that is not certain. */
    static int[] places(List<Type> wanted, boolean[] read, List<Type> layout, BiPredicate<Type, Type> below) {
        int shown = Math.min(wanted.size(), layout.size());
        int[] same = new int[wanted.size()], closed = new int[wanted.size()];
        boolean sameFits = true, closedFits = true;
        int next = 0;
        for (int i = 0; i < wanted.size(); i++) {
            same[i] = closed[i] = -1;
            Type type = wanted.get(i);
            if (!read[i]) { // still there: it keeps its place; else the later ones moved up
                if (next < shown && type.equals(layout.get(next))) next++;
                continue;
            }
            if (count(wanted, type, below) != count(layout, type, below)) return null;
            if (i < shown && fits(type, layout.get(i), below)) same[i] = i;
            else sameFits = false;
            if (next < shown && fits(type, layout.get(next), below)) closed[i] = next++;
            else closedFits = false;
        }
        if (sameFits) return same;
        return closedFits ? closed : null;
    }

    private static long count(List<Type> types, Type type, BiPredicate<Type, Type> below) {
        return types.stream().filter(t -> fits(type, t, below)).count();
    }

    private static boolean fits(Type wanted, Type there, BiPredicate<Type, Type> below) {
        return wanted.equals(there) || wanted.getSort() == Type.OBJECT && there.getSort() == Type.OBJECT && below.test(there, wanted);
    }

    /** Whether the one class is a subclass of the other. Everything is an Object: that says nothing about which variable is meant. */
    private static boolean below(Type type, Type above) {
        if (above.getInternalName().equals("java/lang/Object")) return false;
        ClassInfo info = ClassInfo.forName(type.getInternalName());
        return info != null && info.hasSuperClass(above.getInternalName(), ClassInfo.Traversal.NONE, true);
    }

    /** Which of the captured variables the handler's code touches. */
    private static boolean[] read(MethodNode handler, Type[] arguments, int first) {
        boolean[] out = new boolean[arguments.length - first];
        int slot = (handler.access & Opcodes.ACC_STATIC) != 0 ? 0 : 1;
        for (int i = 0; i < arguments.length; slot += arguments[i].getSize(), i++) {
            if (i < first) continue;
            for (AbstractInsnNode in : handler.instructions) {
                if (in instanceof VarInsnNode v && v.var == slot && v.getOpcode() < Opcodes.ISTORE || in instanceof IincInsnNode n && n.var == slot) out[i - first] = true;
            }
        }
        return out;
    }

    private static MethodNode surrogate(String owner, MethodNode handler, String desc, Type[] arguments, List<Type> there, int first, int[] from) {
        boolean isStatic = (handler.access & Opcodes.ACC_STATIC) != 0;
        MethodNode s = new MethodNode(handler.access & ~(Opcodes.ACC_SYNTHETIC | Opcodes.ACC_BRIDGE), handler.name, desc, null, null);
        s.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode(SURROGATE)));
        int[] slots = new int[there.size()];
        int slot = isStatic ? 0 : 1;
        for (int i = 0; i < slots.length; slot += there.get(i).getSize(), i++) slots[i] = slot;
        if (!isStatic) s.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        for (int i = 0; i < arguments.length; i++) {
            int place = i < first ? i : from[i - first] < 0 ? -1 : first + from[i - first];
            if (place >= 0) s.instructions.add(new VarInsnNode(arguments[i].getOpcode(Opcodes.ILOAD), slots[place]));
            else s.instructions.add(new InsnNode(switch (arguments[i].getSort()) {
                case Type.LONG -> Opcodes.LCONST_0;
                case Type.FLOAT -> Opcodes.FCONST_0;
                case Type.DOUBLE -> Opcodes.DCONST_0;
                case Type.ARRAY, Type.OBJECT -> Opcodes.ACONST_NULL;
                default -> Opcodes.ICONST_0;
            }));
        }
        int call = isStatic ? Opcodes.INVOKESTATIC : (handler.access & Opcodes.ACC_PRIVATE) != 0 ? Opcodes.INVOKESPECIAL : Opcodes.INVOKEVIRTUAL;
        s.instructions.add(new MethodInsnNode(call, owner, handler.name, handler.desc, false));
        s.instructions.add(new InsnNode(Opcodes.RETURN));
        s.maxLocals = slot;
        s.maxStack = (Type.getArgumentsAndReturnSizes(handler.desc) >> 2);
        return s;
    }
}
