package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Handlers of 1.7.10 mixins that mean the same in the layer's class as in Minecraft's own, whatever code the method has there: a method replaced as a whole
 * ({@code @Overwrite}, {@code @WrapMethod}), the start of a method, its return, and an argument changed at the start. Mixin applies them to the layer's class,
 * where the mods' own calls and the mods' own subclasses meet them. The modern game's code does not go through these methods: a handler the run time has a
 * place for ({@link org.kylebeep.legacyconnector.loader.shim.ShimIndex#places}) runs there instead ({@link VanillaMixinHooks}) and never here as well.
 *
 * <p>Points inside a method (a call, a constant, a local variable) are not taken: the layer's methods have other code. Nor is a handler that only throws, or
 * a part of a change whose other parts are not applied ({@link MixinState1710}).
 */
final class MixinsInPlace1710 {
    private static final String INJECTION = "Lorg/spongepowered/asm/mixin/injection/", EXTRAS = "Lcom/llamalad7/mixinextras/injector/";
    private static final String OVERWRITE = "Lorg/spongepowered/asm/mixin/Overwrite;";
    private static final String INJECT = INJECTION + "Inject;", VARIABLE = INJECTION + "ModifyVariable;";
    private static final String RETURNED = EXTRAS + "ModifyReturnValue;", WRAP = EXTRAS + "wrapmethod/WrapMethod;";
    private static final String CALLBACK = "org/spongepowered/asm/mixin/injection/callback/CallbackInfo";
    private static final String SUGAR = "Lcom/llamalad7/mixinextras/sugar/";
    /** Run time: names a handler that failed, once ({@code v1_7_10/bridge/MixinFaults}). */
    static final String FAULTS = "org/kylebeep/legacyconnector/v1_7_10/bridge/MixinFaults";

    /** What became of the handlers and replaced methods of a jar's mixins. */
    static final class Result {
        /** {@code <translated mixin>.<method>} of the handlers that are applied to the layer's class. */
        final Set<String> applied = new TreeSet<>();
        /** 1.12.2, by the same names: the handlers left in a mixin on the layer's class others were taken out of ({@link VanillaMixinHooks#takePlaced}). */
        final Set<String> stays = new TreeSet<>();
        private final Set<String> dropped = new HashSet<>();
        /** Report name to the reason, of what {@link VanillaMixinHooks} does not report itself. */
        final Map<String, String> lost = new TreeMap<>();
        /** What the mixins share: decides last, when it is known of every mixin of the jar what is left of it. */
        final MixinState1710 state = new MixinState1710();
        /** Every handler and replaced method that was looked at, with its kind, what it changes and what became of it: a table for the offline check. */
        private final Map<String, String[]> verdicts = new TreeMap<>();

        void verdict(ClassNode mixin, MethodNode m, String verdict) {
            AnnotationNode a = change(m);
            if (a == null) return;
            verdicts.computeIfAbsent(mixin.name + "." + m.name + m.desc, k -> {
                List<?> on = VanillaMixinHooks.list(VanillaMixinHooks.value(a, "method"));
                return new String[] {"@" + a.desc.substring(a.desc.lastIndexOf('/') + 1, a.desc.length() - 1), String.join(",", MixinInterfaceParts.targets(mixin)),
                        a.desc.equals(OVERWRITE) ? m.name + m.desc : String.join(" ", on.stream().map(String::valueOf).toList()), ""};
            })[3] = verdict;
        }

        /** The table's lines: mixin and handler, kind, classes, methods, verdict. */
        List<String> table() {
            List<String> out = new ArrayList<>();
            verdicts.forEach((k, v) -> out.add(k + "\t" + String.join("\t", v)));
            return out;
        }

        /** Whether the mixin is not applied at all: the fields it adds are nowhere. */
        boolean isDropped(String mixin) {
            return dropped.contains(mixin);
        }

        /** A mixin that is left out after all (it needs another one that is). */
        void dropped(String mixin) {
            dropped.add(mixin);
            stays.removeIf(s -> s.startsWith(mixin + "."));
            for (String a : List.copyOf(applied)) {
                if (!a.startsWith(mixin + ".")) continue;
                applied.remove(a);
                lost.put(a.substring(a.lastIndexOf('/') + 1), "it needs a mixin that is not applied");
                verdicts.forEach((k, v) -> {
                    if (k.startsWith(a + "(")) v[3] = "it needs a mixin that is not applied";
                });
            }
        }
    }

    private MixinsInPlace1710() {}

    /**
     * The mixin's methods that can be applied to the layer's class, with their annotations made exact.
     *
     * @param placed whether the run time has a place for the handler of that name
     * @param refused why no change of this mixin may be applied (its config's choice is not known), or null
     * @param reported whether {@link VanillaMixinHooks} reports this mixin's handlers
     */
    static Set<MethodNode> changes(ClassNode mixin, Hierarchy hierarchy, Predicate<String> placed, String refused, boolean reported, Result result) {
        List<ClassInfo> targets = new ArrayList<>();
        for (String t : MixinInterfaceParts.targets(mixin)) {
            ClassInfo info = hierarchy.isShim(t) ? hierarchy.find(t) : null;
            if (info != null) targets.add(info);
            else if (isLegacyApi(t)) refused = refused != null ? refused : "the layer has no such class";
            else return Set.of(); // a mod's class: not this pass's business
        }
        Set<MethodNode> out = new LinkedHashSet<>();
        result.state.read(mixin, hierarchy, reported);
        Set<String> constructors = new HashSet<>();
        for (ClassInfo t : targets) for (String key : t.methods.keySet()) if (key.startsWith("<init>(")) constructors.add(key);
        for (MethodNode m : mixin.methods) {
            AnnotationNode a = change(m);
            if (a == null) continue;
            boolean there = placed.test(m.name);
            String why = there ? "at a place of the run time" : refused != null ? refused : (mixin.access & Opcodes.ACC_INTERFACE) != 0 ? "a mixin interface"
                    : result.state.alwaysThrows(mixin, m) ? "it only throws, and the layer's own code calls such methods" : unfit(mixin, m, a, targets, hierarchy, result.state);
            result.verdict(mixin, m, why == null ? "applied" : why);
            result.state.change(mixin, m, there, constructors,
                    a.desc.equals(OVERWRITE) ? List.of(m.name + m.desc) : VanillaMixinHooks.list(VanillaMixinHooks.value(a, "method")));
            if (there) continue;
            if (why == null) out.add(m);
            else if (!reported || a.desc.equals(OVERWRITE)) result.lost.put(label(mixin, m), why);
        }
        return out;
    }

    /** After {@link MixinInterfaceParts} kept what the mixin's code allows: records it, and what fell out. */
    static void applied(ClassNode mixin, Set<MethodNode> changes, boolean applies, boolean reported, Result result) {
        for (MethodNode m : changes) {
            boolean whole = find(m, OVERWRITE) != null;
            if (applies && mixin.methods.contains(m)) {
                result.applied.add(mixin.name + "." + m.name);
                if (find(m, INJECT) != null) guard(mixin, m);
            } else {
                String why = "it uses a member the layer's class does not have";
                result.verdict(mixin, m, why);
                if (whole || !reported) result.lost.put(label(mixin, m), why);
            }
        }
    }

    private static boolean isLegacyApi(String name) {
        return name.startsWith("legacyconnector") || name.startsWith("net/minecraft/") || name.startsWith("net/minecraftforge/") || name.startsWith("cpw/mods/fml/");
    }

    static boolean isOverwrite(MethodNode m) {
        return find(m, OVERWRITE) != null;
    }

    static String label(ClassNode mixin, MethodNode m) {
        return mixin.name.substring(mixin.name.lastIndexOf('/') + 1) + "." + m.name;
    }

    /** The annotation that changes a method of the target, or null. */
    private static AnnotationNode change(MethodNode m) {
        for (List<AnnotationNode> l : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
            if (l != null) for (AnnotationNode a : l) if (a.desc.equals(OVERWRITE) || a.desc.startsWith(INJECTION) || a.desc.startsWith(EXTRAS)) return a;
        }
        return null;
    }

    private static AnnotationNode find(MethodNode m, String desc) {
        AnnotationNode a = change(m);
        return a != null && a.desc.equals(desc) ? a : null;
    }

    /** Why the change does not carry over to the layer's class, or null (its annotation is made exact then). */
    private static String unfit(ClassNode mixin, MethodNode m, AnnotationNode a, List<ClassInfo> targets, Hierarchy hierarchy, MixinState1710 shared) {
        for (ClassInfo t : targets) if ((t.access & Opcodes.ACC_INTERFACE) != 0) return "a method of an interface";
        if (a.desc.equals(OVERWRITE)) return overwrite(mixin, m, targets, hierarchy);
        boolean inject = a.desc.equals(INJECT), variable = a.desc.equals(VARIABLE), returned = a.desc.equals(RETURNED);
        if (!inject && !variable && !returned && !a.desc.equals(WRAP)) return "@" + a.desc.substring(a.desc.lastIndexOf('/') + 1, a.desc.length() - 1);
        if (VanillaMixinHooks.value(a, "slice") != null) return "a slice";
        if (VanillaMixinHooks.value(a, "constraints") != null) return "constraints";
        if (inject && VanillaMixinHooks.value(a, "locals") instanceof String[] l && !l[1].equals("NO_CAPTURE")) return "captured values";
        if (variable && (!Boolean.TRUE.equals(VanillaMixinHooks.value(a, "argsOnly")) || VanillaMixinHooks.value(a, "name") != null)) return "a local variable";
        boolean head = false;
        List<AnnotationNode> tails = new ArrayList<>();
        if (!a.desc.equals(WRAP)) {
            List<?> ats = VanillaMixinHooks.list(VanillaMixinHooks.value(a, "at"));
            if (ats.isEmpty()) return "no place";
            for (Object o : ats) {
                if (!(o instanceof AnnotationNode at)) return "no place";
                String point = String.valueOf(VanillaMixinHooks.value(at, "value"));
                for (String key : List.of("ordinal", "shift", "by", "slice", "opcode", "args", "id")) if (VanillaMixinHooks.value(at, key) != null) return "a place with " + key;
                if (point.equals("TAIL")) tails.add(at);
                boolean first = point.equals("HEAD");
                if (first ? returned : variable || !point.equals("RETURN") && !point.equals("TAIL")) return "a place at " + point;
                head |= first;
            }
        }
        Type[] args = Type.getArgumentTypes(m.desc);
        int own = args.length; // of the target's parameters, how many the handler takes
        if (inject) {
            own = -1;
            for (int i = 0; i < args.length && own < 0; i++) if (args[i].getSort() == Type.OBJECT && args[i].getInternalName().startsWith(CALLBACK)) own = i;
            if (own < 0) return "captured values";
        }
        for (int i = 0; i < args.length; i++) {
            List<AnnotationNode> on = new ArrayList<>();
            for (List<AnnotationNode>[] all : java.util.Arrays.asList(m.visibleParameterAnnotations, m.invisibleParameterAnnotations)) {
                if (all != null && i < all.length && all[i] != null) on.addAll(all[i]);
            }
            for (AnnotationNode p : on) {
                if (!p.desc.startsWith(SUGAR)) continue;
                boolean free = p.desc.equals(SUGAR + "Share;") || p.desc.equals(SUGAR + "Cancellable;")
                        || p.desc.equals(SUGAR + "Local;") && Boolean.TRUE.equals(VanillaMixinHooks.value(p, "argsOnly")) && VanillaMixinHooks.value(p, "name") == null;
                if (!free) return "captured values";
                own = Math.min(own, i);
            }
            if (inject && i > own && on.stream().noneMatch(p -> p.desc.startsWith(SUGAR))) return "captured values";
        }
        List<?> named = VanillaMixinHooks.list(VanillaMixinHooks.value(a, "method"));
        if (named.isEmpty()) return "no method";
        List<Object> exact = new ArrayList<>();
        for (Object o : named) {
            for (ClassInfo t : targets) {
                String key = method(String.valueOf(o), t, inject && own > 0 ? java.util.Arrays.copyOf(args, own) : null);
                if (key == null) return "a method the layer's class does not have";
                int access = t.methods.get(key);
                if ((access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0) return "a method without code";
                if ((access & Opcodes.ACC_STATIC) != 0 && (m.access & Opcodes.ACC_STATIC) == 0) return "a static method of the layer's class";
                if (key.startsWith("<") && (head || !inject)) return "the start of a constructor";
                if (!exact.contains(key)) exact.add(key);
            }
        }
        if (targets.size() > 1 && exact.size() > named.size()) return "methods with different parameters";
        if (exact.stream().anyMatch(k -> String.valueOf(k).startsWith("<init>("))) {
            String emptied = shared.emptied(mixin, m, Set.copyOf(targets.stream().map(t -> t.name).toList()));
            if (emptied != null) return "it empties the field " + emptied + ", which the layer's class uses";
        }
        // the last return of the layer's method is not that of the game's: every return is the end of the method
        for (AnnotationNode at : tails) set(at, "value", "RETURN");
        set(a, "method", exact);
        for (String count : List.of("require", "expect", "allow")) remove(a, count);
        return null;
    }

    /** The key of the method of {@code t} a selector names, or null. {@code args}: the parameters the handler takes, when it takes any. */
    private static String method(String selector, ClassInfo t, Type[] args) {
        String s = VanillaMixinHooks.strip(selector.trim());
        int paren = s.indexOf('(');
        String name = paren < 0 ? s : s.substring(0, paren);
        if (!name.matches("[\\w$]+|<init>")) return null;
        if (paren >= 0) return t.methods.containsKey(s) ? s : null;
        String found = null;
        for (String key : t.methods.keySet()) {
            if (!key.startsWith(name + "(") || args != null && !java.util.Arrays.equals(args, Type.getArgumentTypes(key.substring(name.length())))) continue;
            if (found != null) return null; // which one the mod meant is not known
            found = key;
        }
        return found;
    }

    private static String overwrite(ClassNode mixin, MethodNode m, List<ClassInfo> targets, Hierarchy hierarchy) {
        for (ClassInfo t : targets) {
            Integer access = t.methods.get(m.name + m.desc);
            if (access == null) return "a method the layer's class does not have";
            if (((access ^ m.access) & Opcodes.ACC_STATIC) != 0) return "a method that is static in one of the two classes only";
        }
        String state = state(mixin, m, targets, hierarchy);
        if (state != null) return "it replaces a method with one on the field " + state + ", which the layer's class need not keep";
        // the layer's method can be more visible than the game's was, and Mixin refuses a replacement that is less so
        m.access = m.access & ~(Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED) | Opcodes.ACC_PUBLIC;
        return null;
    }

    /**
     * A field of the target the replacement reads or writes. The layer's method knows where the modern game keeps that state; the game's own field beside it
     * can be empty, so such a replacement would undo what works. (Fields the layer does follow are read through its accessors and are fine.)
     */
    private static String state(ClassNode mixin, MethodNode start, List<ClassInfo> targets, Hierarchy hierarchy) {
        Set<MethodNode> seen = new HashSet<>(Set.of(start));
        Deque<MethodNode> todo = new ArrayDeque<>(seen);
        while (!todo.isEmpty()) {
            for (AbstractInsnNode i : todo.poll().instructions) {
                if (i instanceof FieldInsnNode f && (f.getOpcode() == Opcodes.GETFIELD || f.getOpcode() == Opcodes.PUTFIELD)) {
                    if (f.owner.equals(mixin.name) && shadowed(mixin, f)) return f.name;
                    if (hierarchy.isShim(f.owner)) for (ClassInfo t : targets) if (t.name.equals(f.owner) || hierarchy.isSubclassOf(t.name, f.owner)) return f.name;
                }
                if (i instanceof MethodInsnNode c && c.owner.equals(mixin.name)) {
                    for (MethodNode n : mixin.methods) if (n.name.equals(c.name) && n.desc.equals(c.desc) && seen.add(n)) todo.add(n);
                }
            }
        }
        return null;
    }

    static boolean shadowed(ClassNode mixin, FieldInsnNode access) {
        for (var f : mixin.fields) {
            if (!f.name.equals(access.name)) continue;
            for (List<AnnotationNode> l : java.util.Arrays.asList(f.visibleAnnotations, f.invisibleAnnotations)) {
                if (l != null) for (AnnotationNode a : l) if (a.desc.equals("Lorg/spongepowered/asm/mixin/Shadow;")) return true;
            }
            return false;
        }
        return true;
    }

    /**
     * A handler that fails because the layer's object lacks something the game's had is named once and left; the method goes on as if it had no handler, as it
     * does at the run time's places. What a mod throws on purpose (a command's own exceptions) still leaves the method.
     */
    private static void guard(ClassNode mixin, MethodNode m) {
        if (m.instructions.size() == 0 || (mixin.version & 0xFFFF) < Opcodes.V1_7) return;
        List<Object> locals = new ArrayList<>();
        if ((m.access & Opcodes.ACC_STATIC) == 0) locals.add(mixin.name);
        int slots = locals.size();
        for (Type t : Type.getArgumentTypes(m.desc)) {
            locals.add(switch (t.getSort()) {
                case Type.BOOLEAN, Type.BYTE, Type.CHAR, Type.SHORT, Type.INT -> Opcodes.INTEGER;
                case Type.LONG -> Opcodes.LONG;
                case Type.FLOAT -> Opcodes.FLOAT;
                case Type.DOUBLE -> Opcodes.DOUBLE;
                default -> t.getInternalName();
            });
            slots += t.getSize();
        }
        boolean expanded = false;
        for (AbstractInsnNode i : m.instructions) {
            // the parameters must still be what they were wherever the handler fails
            if (i instanceof VarInsnNode v && v.var < slots && v.getOpcode() >= Opcodes.ISTORE && v.getOpcode() <= Opcodes.ASTORE) return;
            expanded |= i instanceof FrameNode f && f.type == Opcodes.F_NEW;
        }
        LabelNode from = new LabelNode(), to = new LabelNode();
        m.instructions.insert(from);
        m.instructions.add(to);
        FrameNode frame = new FrameNode(expanded ? Opcodes.F_NEW : Opcodes.F_FULL, locals.size(), locals.toArray(), 1, new Object[] {"java/lang/Throwable"});
        m.instructions.add(frame);
        m.instructions.add(new LdcInsnNode(label(mixin, m)));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, FAULTS, "told", "(Ljava/lang/Throwable;Ljava/lang/String;)V", false));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        if (m.tryCatchBlocks == null) m.tryCatchBlocks = new ArrayList<>();
        for (String type : List.of("java/lang/LinkageError", "java/lang/NullPointerException", "java/lang/ClassCastException", "java/lang/IndexOutOfBoundsException")) {
            m.tryCatchBlocks.add(new TryCatchBlockNode(from, to, to, type));
        }
        m.maxStack = Math.max(m.maxStack, 2);
    }

    private static void set(AnnotationNode a, String key, Object value) {
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            if (a.values.get(i).equals(key)) {
                a.values.set(i + 1, value);
                return;
            }
        }
        a.values.add(key);
        a.values.add(value);
    }

    private static void remove(AnnotationNode a, String key) {
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            if (!a.values.get(i).equals(key)) continue;
            a.values.remove(i + 1);
            a.values.remove(i);
            return;
        }
    }
}
