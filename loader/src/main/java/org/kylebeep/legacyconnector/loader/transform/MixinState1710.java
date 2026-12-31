package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.kylebeep.legacyconnector.loader.shim.ClassInfo;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LookupSwitchInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TableSwitchInsnNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * What the changes of a jar's mixins on 1.7.10's own classes share. A mod can move a part of the game's state into fields of its mixins: one handler fills
 * them, others read them, and a third throws where the old state is asked for. {@link MixinsInPlace1710} can apply only some of these, and a part of such a
 * change is worse than none of it. So handlers that share a field are applied together or not at all, also when one of them reaches the field through an
 * interface that another mixin adds, or through helper classes of the mod. The same holds for what a mixin saves and what it loads.
 */
final class MixinState1710 {
    /** What a method of the jar does itself: fields of its mixin, calls (of any class; {@code {owner, name + desc}}), and what it sets to null. */
    private static final class Uses {
        final Set<String> reads = new HashSet<>(), writes = new HashSet<>(), tested = new HashSet<>();
        final List<String[]> calls = new ArrayList<>(), added = new ArrayList<>();
        /** {@code {class, field}} of the fields set to null, {@code {interface, name + desc}} of the interface methods given null. */
        final List<String[]> nulls = new ArrayList<>(), nullTo = new ArrayList<>();
    }

    private static final class Mixin {
        final ClassNode node;
        /** All it adds, with what those extend, and those it names itself: as the mod wrote it ({@code node} is reduced later). */
        final Set<String> interfaces, named;
        final Map<String, Uses> methods = new HashMap<>();
        boolean reported;
        /** Its class is in the translated jar's config, with the interfaces that are left in it. */
        boolean kept;

        Mixin(ClassNode node, Set<String> interfaces) {
            this.node = node;
            this.interfaces = interfaces;
            this.named = Set.copyOf(node.interfaces);
        }

        boolean adds(String type) {
            return kept && (named.contains(type) ? node.interfaces.contains(type) : interfaces.contains(type) && !node.interfaces.isEmpty());
        }
    }

    /** A handler or replaced method. {@code everywhere}: false for one that runs at the end of some of the class's constructors only. */
    private record Change(Mixin mixin, MethodNode method, String key, boolean placed, boolean constructor, boolean everywhere, List<?> targets) {}

    /** The field that stands for the form a mixin saves in. */
    private static final String SAVED = "(what it saves)";

    /** All classes of the jar, by name. */
    private Map<String, ClassNode> classes = Map.of();
    private final Map<String, Uses> plain = new HashMap<>();
    private final Map<String, Mixin> mixins = new TreeMap<>();
    private final List<Change> changes = new ArrayList<>();

    void classes(Map<String, ClassNode> classes) {
        this.classes = classes;
    }

    /** Takes the mixin as the mod wrote it, before anything is taken out of it. */
    void read(ClassNode node, Hierarchy hierarchy, boolean reported) {
        Mixin mixin = mixins.computeIfAbsent(node.name, n -> {
            Set<String> interfaces = new LinkedHashSet<>();
            Deque<String> todo = new ArrayDeque<>(node.interfaces);
            while (!todo.isEmpty()) {
                String i = todo.poll();
                if (!interfaces.add(i)) continue;
                ClassInfo info = hierarchy.find(i);
                if (info != null) todo.addAll(info.interfaces);
            }
            Mixin made = new Mixin(node, interfaces);
            for (MethodNode m : node.methods) made.methods.put(m.name + m.desc, uses(node, m));
            return made;
        });
        mixin.reported = reported;
    }

    /** What became of the mixin class itself. */
    void kept(String mixin, boolean kept) {
        Mixin m = mixins.get(mixin);
        if (m != null) m.kept = kept;
    }

    /** A handler of a mixin that was {@link #read}; {@code constructors}: those of the layer's classes, {@code targets}: the methods it changes. */
    void change(ClassNode node, MethodNode m, boolean placed, Set<String> constructors, List<?> targets) {
        boolean constructor = !targets.isEmpty() && targets.stream().allMatch(t -> String.valueOf(t).startsWith("<init>("));
        changes.add(new Change(mixins.get(node.name), m, m.name + m.desc, placed, constructor, targets.containsAll(constructors), List.copyOf(targets)));
    }

    /** Takes the changes back that need a part which is not applied, until nothing more falls out. */
    void settle(MixinsInPlace1710.Result result) {
        List<Set<String>> reads = new ArrayList<>(), writes = new ArrayList<>();
        Map<String, List<Integer>> sharing = new TreeMap<>();
        for (int i = 0; i < changes.size(); i++) {
            Set<String> read = new HashSet<>(), written = new HashSet<>();
            Change c = changes.get(i);
            reach(c.mixin.node.name, c.key, read, written, new HashSet<>());
            String form = form(c);
            if (form.equals("load")) read.add(c.mixin.node.name + "." + SAVED);
            if (form.equals("save")) written.add(c.mixin.node.name + "." + SAVED);
            reads.add(read);
            writes.add(written);
            Set<String> all = new HashSet<>(read);
            all.addAll(written);
            for (String f : all) sharing.computeIfAbsent(f, k -> new ArrayList<>()).add(i);
        }
        for (boolean changed = true; changed; ) {
            changed = false;
            for (var e : sharing.entrySet()) {
                String field = e.getKey(), name = field.substring(field.lastIndexOf('.') + 1);
                List<Integer> writers = e.getValue().stream().filter(i -> writes.get(i).contains(field)).toList();
                if (writers.isEmpty() || e.getValue().stream().noneMatch(i -> reads.get(i).contains(field))) continue;
                String why = null;
                if (e.getValue().stream().anyMatch(i -> !runs(changes.get(i), result))) {
                    why = name.equals(SAVED) ? "it saves or loads in a form whose other half is not applied" : "it shares the field " + name + " with a change that is not applied";
                }
                // (whoever else fills it: often that is the reader itself, which gives up when it finds nothing)
                else if (writers.stream().anyMatch(i -> changes.get(i).constructor && !changes.get(i).everywhere)) why = "the field " + name + " is not filled by every constructor of the layer's class";
                if (why != null) for (int i : e.getValue()) changed |= drop(changes.get(i), why, result);
            }
            for (Change c : changes) {
                String missing = runs(c, result) ? missing(c.mixin.node.name, c.key, new HashSet<>(), new HashSet<>()) : null;
                if (missing != null) changed |= drop(c, "it needs " + missing.substring(missing.lastIndexOf('/') + 1) + ", which the layer's class does not get", result);
            }
        }
    }

    private static boolean runs(Change c, MixinsInPlace1710.Result result) {
        return c.placed || c.mixin.node.methods.contains(c.method) && result.applied.contains(c.mixin.node.name + "." + c.method.name);
    }

    private static boolean drop(Change c, String why, MixinsInPlace1710.Result result) {
        if (c.placed || !runs(c, result)) return false;
        c.mixin.node.methods.remove(c.method);
        result.applied.remove(c.mixin.node.name + "." + c.method.name);
        if (!c.mixin.reported || MixinsInPlace1710.isOverwrite(c.method)) result.lost.put(MixinsInPlace1710.label(c.mixin.node, c.method), why);
        result.verdict(c.mixin.node, c.method, why);
        return true;
    }

    /** Whether the method that is changed loads ("load") or saves ("save") an object, or neither (""). */
    private static String form(Change c) {
        for (Object o : c.targets) {
            String t = VanillaMixinHooks.strip(String.valueOf(o).trim());
            int paren = t.indexOf('(');
            String name = (paren < 0 ? t : t.substring(0, paren)).toLowerCase(java.util.Locale.ROOT);
            if (paren < 0 ? !name.endsWith("nbt") && !name.endsWith("packetdata") : !t.contains("/nbt/NBTTagCompound;") && !t.contains("/network/PacketBuffer;")) continue;
            if (name.startsWith("read") || name.startsWith("load")) return "load";
            if (name.startsWith("write") || name.startsWith("save")) return "save";
        }
        return "";
    }

    /** What the method of that class does, or null when the jar does not have it. */
    private Uses usesOf(String owner, String key) {
        Mixin mixin = mixins.get(owner);
        if (mixin != null) return mixin.methods.get(key);
        String id = owner + "." + key;
        if (plain.containsKey(id)) return plain.get(id);
        MethodNode m = method(owner, key);
        Uses uses = m == null ? null : uses(classes.get(owner), m);
        plain.put(id, uses);
        return uses;
    }

    private MethodNode method(String owner, String key) {
        ClassNode c = classes.get(owner);
        if (c != null) for (MethodNode m : c.methods) if (key.equals(m.name + m.desc)) return m;
        return null;
    }

    /** The class of the jar, the named one or one it extends, whose method a call runs; or null. */
    private String declaring(String owner, String key) {
        Set<String> seen = new HashSet<>();
        for (String c = owner; c != null && seen.add(c); ) {
            if (usesOf(c, key) != null) return c;
            ClassNode node = classes.get(c);
            c = node == null ? null : node.superName;
        }
        return null;
    }

    /** The fields of mixins the method reaches: through its own class, the mod's other classes, and the interfaces that mixins add. */
    private void reach(String owner, String key, Set<String> reads, Set<String> writes, Set<String> seen) {
        Uses uses = usesOf(owner, key);
        if (uses == null || !seen.add(owner + "." + key)) return;
        if (mixins.containsKey(owner)) {
            for (String f : uses.reads) reads.add(owner + "." + f);
            for (String f : uses.writes) writes.add(owner + "." + f);
        }
        for (String[] c : uses.calls) {
            String in = declaring(c[0], c[1]);
            if (in != null) reach(in, c[1], reads, writes, seen);
        }
        for (String[] a : uses.added) for (Mixin m : mixins.values()) if (m.interfaces.contains(a[0])) reach(m.node.name, a[1], reads, writes, seen);
    }

    /** An interface the method calls without asking for it first, that only mixins add and none of them does here; or null. {@code asked}: on the way there. */
    private String missing(String owner, String key, Set<String> asked, Set<String> seen) {
        Uses uses = usesOf(owner, key);
        if (uses == null || !seen.add(owner + "." + key)) return null;
        Set<String> tested = new HashSet<>(asked);
        tested.addAll(uses.tested);
        for (String[] a : uses.added) {
            boolean meant = false, there = false;
            for (Mixin m : mixins.values()) {
                meant |= m.interfaces.contains(a[0]);
                there |= m.adds(a[0]);
            }
            if (meant && !there && !tested.contains(a[0])) return a[0];
        }
        for (String[] c : uses.calls) {
            String in = declaring(c[0], c[1]), missing = in == null ? null : missing(in, c[1], tested, seen);
            if (missing != null) return missing;
        }
        return null;
    }

    /**
     * A field of the class that the handler sets to null, itself, in a helper of the mod, or through an accessor: a mod that keeps the content somewhere else
     * does so when the object is made.
     */
    String emptied(ClassNode mixin, MethodNode start, Set<String> targets) {
        Set<String> seen = new HashSet<>();
        Deque<String[]> todo = new ArrayDeque<>();
        todo.add(new String[] {mixin.name, start.name + start.desc});
        while (!todo.isEmpty()) {
            String[] at = todo.poll();
            Uses uses = usesOf(at[0], at[1]);
            if (uses == null || !seen.add(at[0] + "." + at[1])) continue;
            for (String[] n : uses.nulls) if (targets.contains(n[0]) || n[0].equals(mixin.name)) return n[1];
            for (String[] n : uses.nullTo) {
                ClassNode accessor = classes.get(n[0]);
                MethodNode m = method(n[0], n[1]);
                if (m == null || MixinInterfaceParts.targets(accessor).stream().noneMatch(targets::contains)) continue;
                for (var l : java.util.Arrays.asList(m.visibleAnnotations, m.invisibleAnnotations)) {
                    if (l != null) for (var a : l) if (a.desc.equals("Lorg/spongepowered/asm/mixin/gen/Accessor;")) return m.name;
                }
            }
            for (String[] c : uses.calls) {
                String in = declaring(c[0], c[1]);
                if (in != null) todo.add(new String[] {in, c[1]});
            }
        }
        return null;
    }

    private static Uses uses(ClassNode mixin, MethodNode m) {
        Uses out = new Uses();
        for (AbstractInsnNode i : m.instructions) {
            AbstractInsnNode before = i.getPrevious();
            while (before != null && before.getOpcode() < 0) before = before.getPrevious();
            boolean nothing = before != null && before.getOpcode() == Opcodes.ACONST_NULL;
            if (i instanceof FieldInsnNode f) {
                boolean put = f.getOpcode() == Opcodes.PUTFIELD || f.getOpcode() == Opcodes.PUTSTATIC;
                FieldNode field = null;
                if (f.owner.equals(mixin.name)) for (FieldNode x : mixin.fields) if (x.name.equals(f.name) && x.desc.equals(f.desc)) field = x;
                if (field == null || MixinsInPlace1710.shadowed(mixin, f)) {
                    if (nothing && f.getOpcode() == Opcodes.PUTFIELD) out.nulls.add(new String[] {f.owner, f.name});
                    continue;
                }
                if (!put) out.reads.add(f.name);
                if (put || holdsState(field)) out.writes.add(f.name);
            } else if (i instanceof MethodInsnNode c) {
                (c.getOpcode() == Opcodes.INVOKEINTERFACE ? out.added : out.calls).add(new String[] {c.owner, c.name + c.desc});
                if (nothing && c.getOpcode() == Opcodes.INVOKEINTERFACE) out.nullTo.add(new String[] {c.owner, c.name + c.desc});
            } else if (i instanceof InvokeDynamicInsnNode d) {
                for (Object arg : d.bsmArgs) if (arg instanceof Handle h && h.getTag() > Opcodes.H_PUTSTATIC) out.calls.add(new String[] {h.getOwner(), h.getName() + h.getDesc()});
            } else if (i instanceof TypeInsnNode t && t.getOpcode() == Opcodes.INSTANCEOF) {
                out.tested.add(t.desc);
            }
        }
        return out;
    }

    /** Whoever has the object of the field can change what the others find in it. An array that never changes place in its class is a table. */
    private static boolean holdsState(FieldNode f) {
        boolean constant = (f.access & (Opcodes.ACC_STATIC | Opcodes.ACC_FINAL)) == (Opcodes.ACC_STATIC | Opcodes.ACC_FINAL);
        if (f.desc.startsWith("[")) return !constant;
        return f.desc.matches("L.*(Map|List|Set|Deque|Queue|Collection|Stack);");
    }

    /**
     * Whether every way through the method ends in a throw. A mod guards state it has moved so: whoever asks the old way is stopped. The layer's own classes
     * ask that way, and know nothing of the move.
     */
    boolean alwaysThrows(ClassNode mixin, MethodNode start) {
        return !returns(mixin, start, new HashSet<>());
    }

    private boolean returns(ClassNode mixin, MethodNode m, Set<MethodNode> within) {
        if (m.instructions.size() == 0 || !within.add(m)) return true;
        Set<AbstractInsnNode> seen = new HashSet<>();
        Deque<AbstractInsnNode> todo = new ArrayDeque<>(List.of(m.instructions.getFirst()));
        while (!todo.isEmpty()) {
            AbstractInsnNode i = todo.poll();
            if (!seen.add(i)) continue;
            if (m.tryCatchBlocks != null) {
                int at = m.instructions.indexOf(i);
                for (TryCatchBlockNode t : m.tryCatchBlocks) if (at >= m.instructions.indexOf(t.start) && at < m.instructions.indexOf(t.end)) todo.add(t.handler);
            }
            int op = i.getOpcode();
            if (op >= Opcodes.IRETURN && op <= Opcodes.RETURN) {
                within.remove(m);
                return true;
            }
            if (op == Opcodes.ATHROW) continue;
            if (i instanceof JumpInsnNode j) {
                todo.add(j.label);
                if (op == Opcodes.GOTO) continue;
            } else if (i instanceof TableSwitchInsnNode s) {
                todo.add(s.dflt);
                todo.addAll(s.labels);
                continue;
            } else if (i instanceof LookupSwitchInsnNode s) {
                todo.add(s.dflt);
                todo.addAll(s.labels);
                continue;
            } else if (i instanceof MethodInsnNode c && (c.owner.equals(mixin.name) || c.getOpcode() == Opcodes.INVOKESTATIC && classes.containsKey(c.owner))) {
                ClassNode owner = c.owner.equals(mixin.name) ? mixin : classes.get(c.owner);
                MethodNode called = null;
                for (MethodNode n : owner.methods) if (n.name.equals(c.name) && n.desc.equals(c.desc)) called = n;
                if (called != null && !returns(owner, called, within)) continue;
            }
            if (i.getNext() != null) todo.add(i.getNext());
        }
        within.remove(m);
        return false;
    }
}
