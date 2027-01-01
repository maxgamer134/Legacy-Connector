package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LookupSwitchInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TableSwitchInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.Interpreter;
import org.objectweb.asm.tree.analysis.Value;

/**
 * Mods that bring a metal of their own only when nobody else has it ask the ore dictionary and then register their block or item, or do not. While old
 * mods load, the dictionary also has what modern mods bring, so such a mod would stop registering its block beside a modern mod, and the block would be
 * gone from every world that holds it.
 *
 * <p>Rule. A question to the dictionary whose answer decides whether blocks, items and fluids are registered is sent to the dictionary's
 * {@code mcc$old} methods, which leave out what modern mods' tags say while mods load. So is one that decides, in the same method, whether a thing of the mod's own gets an ore name.
 * Every other question, a recipe's above all, keeps the full answer.</p>
 *
 * <p>Read backwards, through one jar: from each place that registers something, to the branches that decide whether it runs, and
 * from those to what the values they ask were made from, through variables, fields, collections, parameters and results. A question that is met on the way decides.
 * Each method is read once, and only those the way leads to.</p>
 */
public final class OreRegistrationQuestions {
    /** What was found in one jar; {@code unsure} are the questions sent to the old answer only because their method could not be read or the ways were too many. */
    public record Result(int questions, int registrations, int unsure, List<String> places) {}

    static final String PREFIX_OF_OLD = "mcc$old$";
    private static final Result NOTHING = new Result(0, 0, 0, List.of());
    private static final Set<String> QUESTIONS = Set.of("getOres", "doesOreNameExist", "getOreNames", "getOreIDs");
    private static final Set<String> CHANGES = Set.of("add", "addAll", "addFirst", "addLast", "put", "putAll", "putIfAbsent", "set", "remove", "removeAll", "retainAll",
            "clear", "offer", "push", "append", "computeIfAbsent", "compute", "merge", "insert", "addElement", "putInt", "$plus$eq");
    private static final Set<String> HELPERS = Set.of("register", "registerAll", "registerBlock", "registerItem", "registerBlocks", "registerItems", "registerItemBlock");
    private static final int MOST_BLOCKS = 6000;
    /** How far a jar is followed before all its questions count as unsure: steps, not time, so that the answer is the same on every computer. */
    private static final int MOST_WAYS = 400_000;
    static final long MOST_WORK = 120_000_000;
    /** How many calls a way remembers it went into, so that it comes out where it went in. */
    private static final int MOST_CALLS = 2;

    private final String dictionary;
    private final String prefix;
    private final boolean numbered;
    private final BiPredicate<String, String> subclass;
    private final Map<String, ClassNode> classes = new HashMap<>();
    private final Map<String, List<ClassNode>> below = new HashMap<>();
    private final Map<String, Method> methods = new HashMap<>();
    private final Map<String, List<Call>> callers = new HashMap<>();
    private final Map<String, Set<Method>> users = new HashMap<>();
    private final Map<MethodInsnNode, List<Method>> targets = new IdentityHashMap<>();
    private final Map<String, Node> fields = new HashMap<>();
    private final Map<AbstractInsnNode, Integer> asked = new IdentityHashMap<>();
    private final List<Method> askedIn = new ArrayList<>();
    private final BitSet found = new BitSet();
    private final BitSet unsure = new BitSet();
    private final ArrayDeque<Way> todo = new ArrayDeque<>();
    private final Set<Way> been = new HashSet<>();
    private final Set<Method> registering = new LinkedHashSet<>();
    private long work;

    /** The jar is too large to be followed to the end. */
    private static final class TooMuch extends RuntimeException {
        TooMuch() {
            super(null, null, false, false);
        }
    }

    private void work(long steps) {
        if ((work += steps) > most) throw new TooMuch();
    }

    /** A call, or the making of a lambda, in {@code in}. */
    private record Call(Method in, AbstractInsnNode call) {}

    /** What a place depends on. */
    private static class Node {
        final Set<Node> by = new LinkedHashSet<>(2);

        /** Where the way goes from here. */
        void go(OreRegistrationQuestions all, Inside inside) {
            all.work(by.size());
            for (Node n : by) all.way(n, inside);
        }
    }

    /** That something happens, not what it is made from. */
    private abstract static class Decided extends Node {
        abstract void find();
    }

    /** What a field holds. */
    private static class Kept extends Node {}

    private static final class Question extends Node {
        final int number;

        Question(int number) {
            this.number = number;
        }

        @Override
        void go(OreRegistrationQuestions all, Inside inside) {
            all.found.set(number);
        }
    }

    /** The calls a way went into, the last one first. */
    private record Inside(Site site, Inside before, int depth) {
        static Inside into(Site site, Inside before) {
            if (before == null || before.depth < MOST_CALLS) return new Inside(site, before, before == null ? 1 : before.depth + 1);
            List<Site> keep = new ArrayList<>();
            for (Inside i = before; keep.size() < MOST_CALLS - 1; i = i.before) keep.add(i.site);
            Inside out = null;
            for (int i = keep.size() - 1; i >= 0; i--) out = new Inside(keep.get(i), out, out == null ? 1 : out.depth + 1);
            return new Inside(site, out, MOST_CALLS);
        }
    }

    private record Way(Node at, Inside inside) {}

    /** One call of one method of the jar: what it is given and what decides that it happens. */
    private static final class Site {
        final Node runs;
        /** The same without what decides that the calling method is called. */
        final Node here;
        final Map<Integer, Node> given = new HashMap<>();

        Site(Node runs, Node here) {
            this.runs = runs;
            this.here = here;
        }
    }

    private final class Method {
        final ClassNode owner;
        final MethodNode node;
        /** What it was given as a parameter ({@code -1}: that it runs, {@code -2}: that, by its callers' own branches only), to be looked for at its calls. */
        final Map<Integer, Node> params = new HashMap<>();
        final Node answers = new Node();
        /** What it puts into a collection or array it was given. */
        final Map<Integer, Node> fills = new HashMap<>();
        final List<Site> sites = new ArrayList<>();
        boolean opened;
        boolean called;
        Node[] made;
        Map<AbstractInsnNode, Integer> at;
        Node[] decided;
        Flow flow;
        /** By block: what the branch at its end asks. */
        final Map<Integer, Set<Node>> branches = new HashMap<>();

        Method(ClassNode owner, MethodNode node) {
            this.owner = owner;
            this.node = node;
        }

        Node param(int slot) {
            return params.computeIfAbsent(slot, k -> new Node() {
                @Override
                void go(OreRegistrationQuestions all, Inside inside) {
                    if (inside != null) {
                        all.way(at(inside.site), inside.before);
                        return;
                    }
                    openCallers();
                    for (Site s : List.copyOf(sites)) all.way(at(s), null);
                }

                private Node at(Site s) {
                    return k == -1 ? s.runs : k == -2 ? s.here : s.given.get(k);
                }
            });
        }

        Node fills(int slot) {
            return fills.computeIfAbsent(slot, k -> new Node());
        }

        Node made(AbstractInsnNode i) {
            int n = at.get(i);
            if (made[n] == null) {
                made[n] = new Node();
                made[n].by.add(decided(flow.blockOf[n]));
            }
            return made[n];
        }

        /** What decides whether the instructions of a block run, once the method does. */
        Node decided(int block) {
            if (decided[block] != null) return decided[block];
            return decided[block] = new Decided() {
                private boolean known;

                @Override
                void find() {
                    if (known) return;
                    known = true;
                    for (int b : flow.deciders(block)) {
                        by.add(decided(b));
                        by.addAll(branches.getOrDefault(b, Set.of()));
                    }
                }

                @Override
                void go(OreRegistrationQuestions all, Inside inside) {
                    find();
                    super.go(all, inside);
                }
            };
        }

        /** That an instruction runs: its block does and the method is called. */
        Node runs(int at) {
            Node n = new Node();
            n.by.add(decided(flow.blockOf[at]));
            n.by.add(param(-1));
            return n;
        }

        /**
         * That an instruction changes a field or a list. Only the branches of its method and of the callers of that are asked: what a mod does while
         * the game runs also writes fields, and who called the callers would tie nearly everything to everything.
         */
        Node writes(int at) {
            Node n = new Node();
            n.by.add(decided(flow.blockOf[at]));
            n.by.add(param(-2));
            return n;
        }

        void openCallers() {
            if (called) return;
            called = true;
            for (Call c : callers.getOrDefault(node.name + node.desc, List.of())) {
                if (!(c.call instanceof MethodInsnNode call) || targets(call).contains(this)) open(c.in);
            }
        }
    }

    private final long most;

    private OreRegistrationQuestions(String prefix, boolean numbered, BiPredicate<String, String> subclass, long most) {
        this.most = most;
        this.prefix = prefix;
        this.dictionary = prefix + "net/minecraftforge/oredict/OreDictionary";
        this.numbered = numbered;
        this.subclass = subclass;
    }

    /**
     * @param prefix the shim's package
     * @param numbered whether making an item or block with a number was its registration (1.6.4 and older)
     * @param subclass whether the first class is the second or extends it
     */
    public static Result apply(Collection<ClassNode> nodes, String prefix, boolean numbered, BiPredicate<String, String> subclass) {
        return apply(nodes, prefix, numbered, subclass, MOST_WORK);
    }

    static Result apply(Collection<ClassNode> nodes, String prefix, boolean numbered, BiPredicate<String, String> subclass, long most) {
        var run = new OreRegistrationQuestions(prefix, numbered, subclass, most);
        for (ClassNode c : nodes) for (MethodNode m : c.methods) {
            Method method = null;
            for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) {
                if (!(i instanceof MethodInsnNode call) || !run.question(call)) continue;
                if (method == null) method = run.methods.computeIfAbsent(key(c.name, m.name, m.desc), k -> run.new Method(c, m));
                run.asked.put(i, run.askedIn.size());
                run.askedIn.add(method);
            }
        }
        return run.askedIn.isEmpty() ? NOTHING : run.follow(nodes);
    }

    private boolean question(MethodInsnNode call) {
        return call.getOpcode() == Opcodes.INVOKESTATIC && call.owner.equals(dictionary)
                && (QUESTIONS.contains(call.name) || call.name.equals("getOreID") && call.desc.startsWith("(L" + prefix + "net/minecraft/item/ItemStack;"));
    }

    private static String key(String owner, String name, String desc) {
        return owner + '.' + name + desc;
    }

    private Result follow(Collection<ClassNode> nodes) {
        for (ClassNode c : nodes) classes.put(c.name, c);
        for (ClassNode c : nodes) {
            below.computeIfAbsent(String.valueOf(c.superName), k -> new ArrayList<>()).add(c);
            for (String i : c.interfaces) below.computeIfAbsent(i, k -> new ArrayList<>()).add(c);
            for (MethodNode m : c.methods) methods.computeIfAbsent(key(c.name, m.name, m.desc), k -> new Method(c, m));
        }
        for (Method m : methods.values()) {
            for (AbstractInsnNode i = m.node.instructions.getFirst(); i != null; i = i.getNext()) {
                if (i instanceof MethodInsnNode call) {
                    callers.computeIfAbsent(call.name + call.desc, k -> new ArrayList<>()).add(new Call(m, call));
                    if (mayRegister(call)) registering.add(m);
                } else if (i instanceof FieldInsnNode f) {
                    String field = field(f);
                    if (field != null) users.computeIfAbsent(field, k -> new LinkedHashSet<>()).add(m);
                } else if (i instanceof InvokeDynamicInsnNode dyn) {
                    for (Object arg : dyn.bsmArgs) if (arg instanceof Handle h) callers.computeIfAbsent(h.getName() + h.getDesc(), k -> new ArrayList<>()).add(new Call(m, dyn));
                } else if (numbered && i.getOpcode() == Opcodes.NEW && thing(((TypeInsnNode) i).desc)) {
                    registering.add(m);
                }
            }
        }
        try {
            registering.forEach(this::open);
            while (!todo.isEmpty()) {
                if (been.size() > MOST_WAYS) throw new TooMuch();
                Way w = todo.poll();
                w.at.go(this, w.inside);
            }
        } catch (TooMuch e) {
            unsure.set(0, askedIn.size());
        }
        unsure.andNot(found);
        List<String> places = new ArrayList<>();
        asked.forEach((insn, n) -> {
            if (!found.get(n) && !unsure.get(n)) return;
            var call = (MethodInsnNode) insn;
            Method in = askedIn.get(n);
            places.add(in.owner.name.replace('/', '.') + "." + in.node.name + " (" + call.name + (found.get(n) ? ")" : ", not followed)"));
            call.name = PREFIX_OF_OLD + call.name;
        });
        places.sort(null);
        return new Result(askedIn.size(), found.cardinality(), unsure.cardinality(), places);
    }

    private void way(Node to, Inside inside) {
        if (to == null) return;
        var way = new Way(to, inside);
        if (been.add(way)) todo.add(way);
    }

    /** A field of the jar: everything any method puts into it, whichever object it belongs to. */
    private Node fieldNode(String field) {
        return fields.computeIfAbsent(field, k -> new Kept() {
            @Override
            void go(OreRegistrationQuestions all, Inside inside) {
                for (Method m : users.getOrDefault(k, Set.of())) {
                    open(m);
                    if (handedOut(m).contains(k)) m.openCallers();
                }
                super.go(all, null);
            }
        });
    }

    /** What a method of the jar gives back for one call of it, or puts into a collection it was given there. */
    private Node out(Method target, Site site, int fills) {
        return new Node() {
            @Override
            void go(OreRegistrationQuestions all, Inside inside) {
                open(target);
                all.way(fills < 0 ? target.answers : target.fills(fills), Inside.into(site, inside));
            }
        };
    }

    // ------------------------------------------------------------------ one method

    /** Reads a method, once: what each value, field and call in it depends on. */
    private void open(Method m) {
        if (m.opened) return;
        m.opened = true;
        AbstractInsnNode[] code = m.node.instructions.toArray();
        if (code.length == 0) return;
        m.made = new Node[code.length];
        m.at = new IdentityHashMap<>();
        for (int i = 0; i < code.length; i++) m.at.put(code[i], i);
        try {
            work(code.length);
            m.flow = new Flow(m.node.instructions, code, this::work);
            m.decided = new Node[m.flow.blocks.size()];
            Frame<Val>[] frames = new Analyzer<>(new Values(m)).analyze(m.owner.name, m.node);
            for (int i = 0; i < code.length; i++) if (frames[i] != null) effect(m, code[i], i, frames[i]);
            if (registering.contains(m)) registrations(m, frames);
        } catch (AnalyzerException | RuntimeException e) {
            if (e instanceof TooMuch || e.getCause() instanceof TooMuch) throw new TooMuch();
            // what lies behind it cannot be told either
            unsure.set(0, askedIn.size());
        }
    }

    private void effect(Method m, AbstractInsnNode insn, int at, Frame<Val> f) {
        int op = insn.getOpcode();
        if (op < 0) return;
        int top = f.getStackSize() - 1;
        if (insn instanceof JumpInsnNode && op != Opcodes.GOTO && op != Opcodes.JSR || op == Opcodes.TABLESWITCH || op == Opcodes.LOOKUPSWITCH) {
            Set<Node> by = new LinkedHashSet<>(f.getStack(top).of);
            if (op >= Opcodes.IF_ICMPEQ && op <= Opcodes.IF_ACMPNE) by.addAll(f.getStack(top - 1).of);
            m.branches.put(m.flow.blockOf[at], by);
        } else if (op >= Opcodes.IRETURN && op <= Opcodes.ARETURN) {
            m.answers.by.addAll(f.getStack(top).of);
            m.answers.by.add(m.decided(m.flow.blockOf[at]));
        } else if (op == Opcodes.PUTSTATIC || op == Opcodes.PUTFIELD) {
            String field = field((FieldInsnNode) insn);
            if (field == null) return;
            Node to = fieldNode(field);
            to.by.addAll(f.getStack(top).of);
            // an object made because of an answer fills its own fields: that it is there counts where it is put, not where its fields are read
            to.by.add(op == Opcodes.PUTFIELD && m.node.name.equals("<init>") ? m.decided(m.flow.blockOf[at]) : m.writes(at));
        } else if (op >= Opcodes.IASTORE && op <= Opcodes.SASTORE) {
            fill(m, f.getStack(top - 2), f.getStack(top).of, m.writes(at));
        } else if (insn instanceof InvokeDynamicInsnNode dyn) {
            int given = Type.getArgumentTypes(dyn.desc).length;
            for (Object arg : dyn.bsmArgs) {
                if (!(arg instanceof Handle h)) continue;
                Method target = declared(h.getOwner(), h.getName(), h.getDesc());
                if (target != null) site(m, target, f, top, given, (target.node.access & Opcodes.ACC_STATIC) == 0, at);
            }
        } else if (insn instanceof MethodInsnNode call && !asked.containsKey(call)) {
            call(m, call, at, f, top);
        }
    }

    private void call(Method m, MethodInsnNode call, int at, Frame<Val> f, int top) {
        boolean isStatic = call.getOpcode() == Opcodes.INVOKESTATIC;
        int count = Type.getArgumentTypes(call.desc).length + (isStatic ? 0 : 1), first = top - count + 1;
        List<Method> targets = targets(call);
        for (Method target : targets) {
            Site site = site(m, target, f, top, count, !isStatic, at);
            m.made(call).by.add(out(target, site, -1));
            site.given.forEach((slot, v) -> {
                Val val = ((Given) v).val;
                if (container(val.type)) fill(m, val, Set.of(), out(target, site, slot));
            });
        }
        if (!targets.isEmpty() || !library(call.owner)) return;
        if (!CHANGES.contains(call.name) && !(call.owner.equals("java/util/Collections") && call.name.equals("addAll"))) return;
        Set<Node> put = new LinkedHashSet<>();
        for (int i = first + 1; i <= top; i++) put.addAll(f.getStack(i).of);
        fill(m, f.getStack(first), put, m.writes(at));
    }

    private static boolean library(String owner) {
        return owner.startsWith("java/") || owner.startsWith("scala/") || owner.startsWith("com/google/") || owner.startsWith("it/unimi/") || owner.startsWith("gnu/trove/");
    }

    private static boolean container(String type) {
        return type != null && (type.startsWith("[") || library(type) && !type.equals("java/lang/String"));
    }

    private static final class Given extends Node {
        final Val val;

        Given(Val val) {
            this.val = val;
            by.addAll(val.of);
        }
    }

    /** The values on the stack become the parameters of a method of the jar. */
    private Site site(Method m, Method target, Frame<Val> f, int top, int count, boolean self, int at) {
        var site = new Site(m.runs(at), m.decided(m.flow.blockOf[at]));
        int slot = 0;
        Type[] types = Type.getArgumentTypes(target.node.desc);
        for (int i = 0; i < count; i++) {
            site.given.put(slot, new Given(f.getStack(top - count + 1 + i)));
            int type = self ? i - 1 : i;
            slot += type < 0 ? 1 : type < types.length ? types[type].getSize() : 1;
        }
        target.sites.add(site);
        return site;
    }

    /** {@code put} goes into a collection or array, because of {@code runs}. */
    private void fill(Method m, Val into, Set<Node> put, Node runs) {
        for (int slot : into.slots) add(m.fills(slot), put, runs);
        for (AbstractInsnNode source : into.from) {
            if (source.getOpcode() == Opcodes.GETFIELD || source.getOpcode() == Opcodes.GETSTATIC) {
                String field = field((FieldInsnNode) source);
                if (field != null) add(fieldNode(field), put, runs);
            } else {
                add(m.made(source), put, runs);
                // a list another method hands out is most often a field's
                if (source instanceof MethodInsnNode call) for (Method t : targets(call)) for (String field : handedOut(t)) add(fieldNode(field), put, runs);
            }
        }
    }

    private static void add(Node to, Set<Node> put, Node runs) {
        to.by.addAll(put);
        to.by.add(runs);
    }

    /** The fields whose values a method returns as they are. */
    private Set<String> handedOut(Method m) {
        Set<String> out = new HashSet<>();
        for (AbstractInsnNode i = m.node.instructions.getFirst(); i != null; i = i.getNext()) {
            if (i.getOpcode() != Opcodes.ARETURN) continue;
            AbstractInsnNode before = i.getPrevious();
            while (before != null && before.getOpcode() < 0) before = before.getPrevious();
            if (before instanceof FieldInsnNode f && field(f) != null) out.add(field(f));
        }
        return out;
    }

    // ------------------------------------------------------------------ what registers

    /** From every place of the method that registers something, the ways to what decides it. */
    private void registrations(Method m, Frame<Val>[] frames) {
        for (int i = 0; i < frames.length; i++) {
            Frame<Val> f = frames[i];
            if (f == null) continue;
            AbstractInsnNode insn = m.node.instructions.get(i);
            if (insn.getOpcode() == Opcodes.NEW && numbered && thing(((TypeInsnNode) insn).desc)) way(m.runs(i), null);
            if (!(insn instanceof MethodInsnNode call) || !mayRegister(call)) continue;
            Type[] types = Type.getArgumentTypes(call.desc);
            int top = f.getStackSize() - 1;
            if (!registers(call, f, top, types)) continue;
            if (call.owner.equals(dictionary)) names(m, i, f.getStack(top));
            else way(m.runs(i), null);
        }
    }

    /**
     * A mod that finds a name taken may give up its own thing under it: the next mod, which gets the old answer, would find the name empty and bring one
     * more. Only questions of the same method count. Helpers that tell whether a name is there also serve the recipes, which need the full answer.
     */
    private void names(Method m, int at, Val thing) {
        // an answer given another name is no thing of the mod's own
        if (!here(thing.of, false).isEmpty()) return;
        for (Question q : here(Set.of(m.decided(m.flow.blockOf[at])), true)) found.set(q.number);
    }

    /** The questions these come from without leaving the method, through its branches too or through values only. */
    private Set<Question> here(Set<Node> from, boolean branches) {
        var open = new ArrayDeque<>(from);
        Set<Node> seen = new HashSet<>();
        Set<Question> out = new LinkedHashSet<>();
        while (!open.isEmpty()) {
            Node n = open.poll();
            if (!seen.add(n) || n instanceof Kept || n instanceof Decided && !branches) continue;
            work(1 + n.by.size());
            if (n instanceof Question q) out.add(q);
            if (n instanceof Decided d) d.find();
            open.addAll(n.by);
        }
        return out;
    }

    /** Whether the call can be a registration, by its name and owner alone. */
    private boolean mayRegister(MethodInsnNode call) {
        if (call.owner.startsWith(prefix)) {
            // what one mod leaves out of the dictionary the next one brings itself
            if (call.owner.equals(dictionary)) return call.name.equals("registerOre");
            if (call.owner.endsWith("/fluids/FluidRegistry")) return call.name.equals("registerFluid");
            boolean game = call.owner.endsWith("/fml/common/registry/GameRegistry");
            if (game && (call.name.equals("registerBlock") || call.name.equals("registerItem"))) return true;
            return (call.name.equals("register") || call.name.equals("registerAll"))
                    && (game || call.owner.contains("net/minecraftforge/registries/") || call.owner.contains("net/minecraftforge/fml/common/registry/"));
        }
        // another mod's helper that is given the item or block itself (not a stack of it)
        if (!HELPERS.contains(call.name) || library(call.owner) || classes.containsKey(call.owner)) return false;
        for (Type t : Type.getArgumentTypes(call.desc)) if (t.getSort() == Type.OBJECT && thing(t.getInternalName())) return true;
        return false;
    }

    private boolean registers(MethodInsnNode call, Frame<Val> f, int top, Type[] types) {
        if (!call.owner.startsWith(prefix) || !call.name.equals("register") && !call.name.equals("registerAll")) return true;
        if (top >= types.length) for (AbstractInsnNode from : f.getStack(top - types.length).from) {
            // Forge's own lists of recipes, sounds, potions
            if (from instanceof FieldInsnNode list && list.owner.endsWith("/ForgeRegistries") && !list.name.equals("BLOCKS") && !list.name.equals("ITEMS")) return false;
        }
        for (int i = top - types.length + 1; i <= top; i++) if (mayBeThing(f.getStack(i).type)) return true;
        return false;
    }

    private boolean thing(String type) {
        return subclass.test(type, prefix + "net/minecraft/item/Item") || subclass.test(type, prefix + "net/minecraft/block/Block");
    }

    /** Whether a value of this type can be an item or block: no for a recipe, a sound, a biome. */
    private boolean mayBeThing(String type) {
        if (type == null) return true;
        while (type.startsWith("[")) type = type.substring(1);
        if (type.startsWith("L") && type.endsWith(";")) type = type.substring(1, type.length() - 1);
        if (subclass.test(type, prefix + "net/minecraft/item/crafting/IRecipe")) return false;
        if (type.equals("java/lang/Object") || type.contains("IForgeRegistryEntry") || thing(type)) return true;
        ClassNode own = classes.get(type);
        if (own != null) return (own.access & Opcodes.ACC_INTERFACE) != 0;
        return !type.startsWith(prefix + "net/minecraft/");
    }

    // ------------------------------------------------------------------ names

    /** The field's key with the class that declares it, null for a field of a class outside the jar. */
    private String field(FieldInsnNode f) {
        for (ClassNode c = classes.get(f.owner); c != null; c = classes.get(String.valueOf(c.superName))) {
            for (FieldNode d : c.fields) if (d.name.equals(f.name) && d.desc.equals(f.desc)) return c.name + '.' + f.name;
            for (String i : c.interfaces) {
                ClassNode of = classes.get(i);
                if (of != null) for (FieldNode d : of.fields) if (d.name.equals(f.name) && d.desc.equals(f.desc)) return of.name + '.' + f.name;
            }
        }
        return null;
    }

    private Method declared(String owner, String name, String desc) {
        Set<String> seen = new HashSet<>();
        var open = new ArrayDeque<String>(List.of(owner));
        while (!open.isEmpty()) {
            String at = open.poll();
            ClassNode c = classes.get(at);
            if (c == null || !seen.add(at)) continue;
            Method m = methods.get(key(at, name, desc));
            if (m != null) return m;
            if (c.superName != null) open.add(c.superName);
            open.addAll(c.interfaces);
        }
        return null;
    }

    /** The jar's methods a call can reach: the declared one and those that override it. */
    private List<Method> targets(MethodInsnNode call) {
        List<Method> known = targets.get(call);
        if (known == null) targets.put(call, known = findTargets(call));
        return known;
    }

    private List<Method> findTargets(MethodInsnNode call) {
        Method declared = declared(call.owner, call.name, call.desc);
        int op = call.getOpcode();
        if (op == Opcodes.INVOKESTATIC || op == Opcodes.INVOKESPECIAL) return declared == null ? List.of() : List.of(declared);
        if (!classes.containsKey(call.owner)) return List.of();
        var out = new LinkedHashSet<Method>();
        if (declared != null) out.add(declared);
        Set<String> seen = new HashSet<>();
        var open = new ArrayDeque<>(below.getOrDefault(call.owner, List.of()));
        while (!open.isEmpty()) {
            ClassNode c = open.poll();
            if (!seen.add(c.name)) continue;
            Method m = methods.get(key(c.name, call.name, call.desc));
            if (m != null) out.add(m);
            open.addAll(below.getOrDefault(c.name, List.of()));
        }
        return List.copyOf(out);
    }

    // ------------------------------------------------------------------ values

    /** A value: what it depends on, the instructions that made it or the parameters it is, its class when one is known. */
    private record Val(int size, Set<Node> of, Set<AbstractInsnNode> from, Set<Integer> slots, String type) implements Value {
        @Override
        public int getSize() {
            return size;
        }
    }

    private final class Values extends Interpreter<Val> {
        private final Method m;

        Values(Method m) {
            super(Opcodes.ASM9);
            this.m = m;
        }

        private Val make(int size, AbstractInsnNode by, String type) {
            return new Val(size, Set.of(m.made(by)), Set.of(by), Set.of(), type);
        }

        private static String name(Type t) {
            return t.getSort() == Type.OBJECT ? t.getInternalName() : t.getSort() == Type.ARRAY ? t.getDescriptor() : null;
        }

        @Override
        public Val newValue(Type type) {
            return type == Type.VOID_TYPE ? null : new Val(type == null ? 1 : type.getSize(), Set.of(), Set.of(), Set.of(), type == null ? null : name(type));
        }

        @Override
        public Val newParameterValue(boolean instance, int local, Type type) {
            return new Val(type.getSize(), Set.of(m.param(local)), Set.of(), Set.of(local), name(type));
        }

        @Override
        public Val newOperation(AbstractInsnNode i) {
            int op = i.getOpcode();
            int size = op == Opcodes.LCONST_0 || op == Opcodes.LCONST_1 || op == Opcodes.DCONST_0 || op == Opcodes.DCONST_1
                    || i instanceof org.objectweb.asm.tree.LdcInsnNode l && (l.cst instanceof Long || l.cst instanceof Double) ? 2 : 1;
            return i instanceof FieldInsnNode f ? read(f) : make(size, i, i instanceof TypeInsnNode t ? t.desc : null);
        }

        private Val read(FieldInsnNode f) {
            Type t = Type.getType(f.desc);
            String field = field(f);
            if (field != null) m.made(f).by.add(fieldNode(field));
            return make(t.getSize(), f, name(t));
        }

        @Override
        public Val copyOperation(AbstractInsnNode i, Val v) {
            if (i.getOpcode() < Opcodes.ISTORE || i.getOpcode() > Opcodes.ASTORE) return v;
            m.made(i).by.addAll(v.of);
            return new Val(v.size, Set.of(m.made(i)), v.from, v.slots, v.type);
        }

        @Override
        public Val unaryOperation(AbstractInsnNode i, Val v) {
            int op = i.getOpcode();
            if (op == Opcodes.CHECKCAST) return new Val(1, v.of, v.from, v.slots, ((TypeInsnNode) i).desc);
            // which object of the mod a field is read from does not matter: a field has the values of all
            if (op != Opcodes.GETFIELD || field((FieldInsnNode) i) == null) m.made(i).by.addAll(v.of);
            if (op == Opcodes.GETFIELD) return read((FieldInsnNode) i);
            int size = op == Opcodes.I2L || op == Opcodes.I2D || op == Opcodes.F2L || op == Opcodes.F2D || op == Opcodes.L2D || op == Opcodes.D2L
                    || op == Opcodes.LNEG || op == Opcodes.DNEG ? 2 : 1;
            return make(size, i, op == Opcodes.ANEWARRAY ? "[L" + ((TypeInsnNode) i).desc + ";" : null);
        }

        @Override
        public Val binaryOperation(AbstractInsnNode i, Val a, Val b) {
            int op = i.getOpcode();
            boolean wide = op == Opcodes.LALOAD || op == Opcodes.DALOAD || op >= Opcodes.IADD && op <= Opcodes.LXOR && ((op - Opcodes.IADD) % 4 == 1 || (op - Opcodes.IADD) % 4 == 3)
                    && op < Opcodes.ISHL || op == Opcodes.LSHL || op == Opcodes.LSHR || op == Opcodes.LUSHR || op == Opcodes.LAND || op == Opcodes.LOR || op == Opcodes.LXOR;
            String element = op == Opcodes.AALOAD && a.type != null && a.type.startsWith("[") ? name(Type.getType(a.type.substring(1))) : null;
            m.made(i).by.addAll(a.of);
            m.made(i).by.addAll(b.of);
            return make(wide ? 2 : 1, i, element);
        }

        @Override
        public Val ternaryOperation(AbstractInsnNode i, Val a, Val b, Val c) {
            return null;
        }

        @Override
        public Val naryOperation(AbstractInsnNode i, List<? extends Val> values) {
            if (i.getOpcode() == Opcodes.MULTIANEWARRAY) return make(1, i, null);
            Type returns = Type.getReturnType(i instanceof MethodInsnNode c ? c.desc : ((InvokeDynamicInsnNode) i).desc);
            Integer question = asked.get(i);
            if (question != null) m.made(i).by.add(new Question(question));
            // what a method of the jar makes is added with its call
            else if (!(i instanceof MethodInsnNode c) || targets(c).isEmpty()) for (Val v : values) m.made(i).by.addAll(v.of);
            // gives back the thing it was called on
            Val self = i instanceof MethodInsnNode c && c.name.equals("setRegistryName") && returns.getSort() == Type.OBJECT && !values.isEmpty() ? values.get(0) : null;
            return make(Math.max(1, returns.getSize()), i, self != null && self.type != null ? self.type : name(returns));
        }

        @Override
        public void returnOperation(AbstractInsnNode i, Val v, Val expected) {
        }

        private <T> Set<T> both(Set<T> a, Set<T> b) {
            work(1 + b.size());
            if (a.containsAll(b)) return a;
            work(a.size());
            Set<T> out = new HashSet<>(a);
            out.addAll(b);
            return out;
        }

        @Override
        public Val merge(Val a, Val b) {
            if (a == b) return a;
            Set<Node> of = both(a.of, b.of);
            Set<AbstractInsnNode> from = both(a.from, b.from);
            Set<Integer> slots = both(a.slots, b.slots);
            String type = java.util.Objects.equals(a.type, b.type) || a.type != null && b.type != null && !mayBeThing(a.type) && !mayBeThing(b.type) ? a.type : null;
            int size = Math.min(a.size, b.size);
            return of == a.of && from == a.from && slots == a.slots && java.util.Objects.equals(type, a.type) && size == a.size ? a : new Val(size, of, from, slots, type);
        }
    }

    // ------------------------------------------------------------------ which instructions a branch decides

    /** The blocks of a method and, for a branch, the instructions that run or not because of it. Ways through an exception are not followed. */
    private static final class Flow {
        private final int[] blockOf;
        private final List<int[]> blocks = new ArrayList<>();
        private final int[][] next;
        /** For each block the blocks every way from it to the end of the method passes, itself included. */
        private BitSet[] after;
        private BitSet ending;

        private final java.util.function.LongConsumer work;

        Flow(InsnList list, AbstractInsnNode[] code, java.util.function.LongConsumer work) {
            this.work = work;
            blockOf = new int[code.length];
            int start = 0;
            for (int i = 0; i < code.length; i++) {
                boolean last = i == code.length - 1, ends = last || ends(code[i]) || code[i + 1] instanceof LabelNode && !(code[i] instanceof LabelNode);
                blockOf[i] = blocks.size();
                if (!ends) continue;
                blocks.add(new int[] {start, i});
                start = i + 1;
            }
            int n = blocks.size();
            next = new int[n][];
            for (int b = 0; b < n; b++) {
                AbstractInsnNode end = code[blocks.get(b)[1]];
                int op = end.getOpcode();
                var to = new LinkedHashSet<Integer>();
                if (end instanceof JumpInsnNode j) {
                    to.add(blockOf[list.indexOf(j.label)]);
                    if (op != Opcodes.GOTO && b + 1 < n) to.add(b + 1);
                } else if (end instanceof TableSwitchInsnNode t) {
                    to.add(blockOf[list.indexOf(t.dflt)]);
                    for (LabelNode l : t.labels) to.add(blockOf[list.indexOf(l)]);
                } else if (end instanceof LookupSwitchInsnNode t) {
                    to.add(blockOf[list.indexOf(t.dflt)]);
                    for (LabelNode l : t.labels) to.add(blockOf[list.indexOf(l)]);
                } else if (!(op >= Opcodes.IRETURN && op <= Opcodes.RETURN || op == Opcodes.ATHROW) && b + 1 < n) {
                    to.add(b + 1);
                }
                next[b] = to.stream().mapToInt(Integer::intValue).toArray();
            }
        }

        /** Finds {@code after}; false when the method has too many blocks for that. */
        boolean solve() {
            int n = blocks.size();
            if (after != null || n > MOST_BLOCKS) return after != null;
            after = new BitSet[n];
            for (int b = 0; b < n; b++) {
                after[b] = new BitSet(n);
                if (next[b].length == 0) after[b].set(b);
                else after[b].set(0, n);
            }
            for (boolean news = true; news; ) {
                news = false;
                work.accept((long) n * (n / 64 + 1));
                for (int b = n - 1; b >= 0; b--) {
                    if (next[b].length == 0) continue;
                    BitSet now = (BitSet) after[next[b][0]].clone();
                    for (int k = 1; k < next[b].length; k++) now.and(after[next[b][k]]);
                    now.set(b);
                    if (now.equals(after[b])) continue;
                    after[b] = now;
                    news = true;
                }
            }
            return true;
        }

        private static boolean ends(AbstractInsnNode i) {
            int op = i.getOpcode();
            return i instanceof JumpInsnNode || i instanceof TableSwitchInsnNode || i instanceof LookupSwitchInsnNode || op >= Opcodes.IRETURN && op <= Opcodes.RETURN
                    || op == Opcodes.ATHROW;
        }

        /** The branches that decide whether a block runs: one way out of them always passes it, another may not. All of them where that can't be told. */
        List<Integer> deciders(int block) {
            List<Integer> out = new ArrayList<>();
            boolean solved = solve();
            if (solved && ending == null) {
                ending = new BitSet();
                for (boolean news = true; news; ) {
                    news = false;
                    for (int b = next.length - 1; b >= 0; b--) {
                        if (ending.get(b)) continue;
                        boolean ends = next[b].length == 0;
                        for (int to : next[b]) ends |= ending.get(to);
                        if (ends) ending.set(b);
                        news |= ends;
                    }
                }
            }
            boolean all = !solved || !ending.get(block);
            work.accept(next.length);
            for (int b = 0; b < next.length; b++) {
                if (next[b].length < 2) continue;
                boolean some = all, every = !all;
                if (!all) for (int to : next[b]) {
                    boolean passes = after[to].get(block);
                    some |= passes;
                    every &= passes;
                }
                if (some && (!every || b == block)) out.add(b);
            }
            return out;
        }
    }
}
