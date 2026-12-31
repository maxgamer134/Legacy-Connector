package org.kylebeep.legacyconnector.core.worldgen;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.Interpreter;
import org.objectweb.asm.tree.analysis.Value;

/**
 * What a mod's generation code keeps between two calls, read from its bytecode: the old game made one chunk at a time, so generators keep coordinates, buffers
 * and random numbers in fields, and two calls at once mix them up. From an entry point (a generator's {@code generate}, a provider's {@code populate}) all code
 * of the jar that can be reached is followed, and every write is sorted by where the written object comes from:
 *
 * <ul>
 * <li>an object made in the call, or the call's own random: nothing to do;</li>
 * <li>a field of the generator, or a static field, that every path of the call assigns before it reads it: scratch, a value of the call;</li>
 * <li>set up by the first call behind a test of the field ({@code if (x == null)}, {@code if (!ready)}): nothing to do once it is there, {@link Verdict#once};</li>
 * <li>a random number generator the call does not seed: {@link Verdict#running};</li>
 * <li>anything else: {@link Verdict#shared}, named by class and field.</li>
 * </ul>
 *
 * What cannot be told (reflection, another mod's code, an object of unknown origin) is shared: that costs time, the other mistake costs land. Code of the
 * layer and of the game is not followed unless {@link Code} hands it out; what the game calls back in the jar when a block is placed is.
 */
public final class GenerationState {
    /** The classes outside the jar. */
    public interface Code {
        /** A class whose code is followed too, or null. */
        ClassNode get(String name);

        /** The superclass and the interfaces of a class that is not followed, or null when nothing is known of it. */
        List<String> parents(String name);

        /** Every class of another jar that extends or implements the class. */
        default Collection<String> subclasses(String name) {
            return List.of();
        }

        /** What the code of other mods does with a field of the jar ({@code a/B.c}): {@code r}, {@code w}, {@code rw} or nothing. */
        default String touched(String field) {
            return "";
        }

        /** A class of the layer, followed or not, or null when it cannot be read. */
        default ClassNode layer(String name) {
            return null;
        }

        /**
         * Which generator or placed block of another old mod writes a field of any class, or nothing. {@code own}: the reader reads it of itself, so that
         * another object's own does not matter.
         */
        default String writtenBy(String field, boolean own) {
            return "";
        }

        /** The mod {@link #writtenBy} names, by one of its classes. */
        default Collection<String> writing(String field, boolean own) {
            return List.of();
        }

        /** The other mods that do something with a field of the jar, each by one of its classes. */
        default Collection<String> touching(String field) {
            return List.of();
        }

        /** Whether a class belongs to another old mod. */
        default boolean foreign(String name) {
            return false;
        }
    }

    /** Where a value may come from. {@code path}: the fields it was read through, outermost first. */
    static final class Src {
        final Kind kind;
        final int param;
        final String path;
        private final int hash;
        /** How many fields the path has. */
        private final int depth;
        /** What {@link #then} and {@link GenerationState#join} answered: the same few places are asked for again and again. */
        private Map<String, Src> then, joined;

        Src(Kind kind, int param, String path) {
            this.kind = kind;
            this.param = param;
            this.path = path.intern(); // the same few paths are looked up all the time: found by identity
            hash = (kind.ordinal() * 31 + param) * 31 + path.hashCode();
            int steps = path.isEmpty() ? 0 : 1;
            for (int i = path.indexOf('>'); i >= 0; i = path.indexOf('>', i + 1)) steps++;
            depth = steps;
        }

        @Override
        public boolean equals(Object o) {
            return o == this || o instanceof Src s && s.hash == hash && s.kind == kind && s.param == param && s.path.equals(path);
        }

        @Override
        public int hashCode() {
            return hash;
        }

        Src then(String step) {
            if (kind == Kind.FRESH || kind == Kind.WORLD) return this;
            if (this == MANY) return new Src(kind, param, path + ">" + step); // not of one jar alone: nothing is kept in it
            if (then == null) then = new HashMap<>(4);
            Src known = then.get(step);
            if (known == null) then.put(step, known = after(step));
            return known;
        }

        private Src after(String step) {
            if (path.isEmpty()) return new Src(kind, param, step);
            if (path.endsWith(DEEP) || step.equals(ELEMENT) && path.endsWith(ELEMENT)) return this;
            return new Src(kind, param, depth >= DEPTH ? path + DEEP : path + ">" + step);
        }

        /** The field itself, with what is meant of it. */
        String last() {
            String p = path.endsWith(DEEP) ? path.substring(0, path.length() - DEEP.length()) : path;
            int at = p.lastIndexOf('>');
            String step = p.substring(at + 1);
            return at >= 0 && INNER.contains(step) ? new Src(kind, param, p.substring(0, at)).last() + step : step;
        }
    }

    enum Kind {
        /** Made in this call. */ FRESH,
        /** An argument (0: the object itself), or reached from one. */ PARAM,
        /** A static field, or reached from one. */ STATIC,
        /** Handed out by the game: the world, a registered block, a tile entity. */ WORLD,
        /** Named by what hides it. */ OTHER
    }

    /** So many places one method may touch, and so many steps the code of one jar may take (counted, not timed: the same jar has the same answer everywhere; a step stands for about the same work wherever it is counted). */
    private static final int PLACES = 1500;
    static long most = 12_000_000L, mostPlaced = 2_500_000L; // the survey tries others
    /** A call that more methods may answer than this is one place where all their summaries meet, instead of all of them at every call. */
    private static final int FEW = 4;
    private static final String ANY = "any ";
    private static final int DEPTH = 4, WIDEST = 24, LONGEST = 20_000, MOST = 40_000, ROUNDS = 40;
    /** Inside an array, inside a collection, the state of a random; further down than is followed. */
    private static final String ELEMENT = "[]", INSIDE = "{}", SEED = "#seed", DEEP = ">...";
    private static final Set<String> INNER = Set.of(ELEMENT, INSIDE, SEED);
    private static final int READ = 1, WRITE = 2, /** Written where only the first call comes. */ ONCE = 4, /** Read before the call assigned it. */ SEEN = 8;

    /** What a method does to what it did not make itself. */
    private static final class Summary {
        /** Grows with everything that is added here; {@code values} only with what decides where values come from. */
        int version, values;
        Read read;
        final Map<Src, Integer> effects = new HashMap<>();
        final Set<Src> returns = new HashSet<>();
        /** What ends up inside an argument's object. */
        final Map<Integer, Set<Src>> kept = new HashMap<>();
        /** Assigned on every way out; null while no way out is known. */
        Set<Src> assigned;
        /** Fields whose being set tells that {@link #ONCE} is over. */
        final Set<Src> guards = new HashSet<>();
        boolean writesWorld;
        final Set<Key> callers = new LinkedHashSet<>();
        int rounds;
        /** When the method was first called for: what it calls comes later and is read first. */
        int order;
    }

    private record Key(String owner, String name, String desc) {
        @Override
        public String toString() {
            return simple(owner) + "." + name;
        }
    }

    /**
     * What one entry point keeps.
     *
     * @param own scratch in the generator's own fields; @param statics scratch in static fields; @param running randoms that run on over calls
     * @param copies the places of {@code own} as seen from the generator, field by field: what a call needs a copy of
     * @param once the fields that are set when the first call's setting up is over, from a static field ("static ") or the generator ("own ")
     * @param shared everything else that is written, with the reason
     * @param reads state it reads and does not write: harmless only while no other generation code writes it
     * @param ownReads the same for the generator's own fields
     */
    public record Verdict(String root, Set<String> own, Set<String> copies, Set<String> statics, Set<String> once, Set<String> running, Map<String, String> shared,
            Set<String> reads, Set<String> ownReads) {
        static Verdict not(String root, String what, String why) {
            return new Verdict(root, Set.of(), Set.of(), Set.of(), Set.of(), Set.of(), Map.of(what, why), Set.of(), Set.of());
        }

        Verdict with(Map<String, String> more) {
            return new Verdict(root, own, copies, statics, once, running, more, reads, ownReads);
        }

        /** Several calls may run at once, each with its own scratch values. */
        public boolean free() {
            return shared.isEmpty();
        }
    }

    private final Code code;
    private final Map<String, ClassNode> own = new LinkedHashMap<>();
    private final Map<String, Set<String>> subclasses = new HashMap<>();
    private final Map<Key, Summary> summaries = new HashMap<>();
    private final java.util.PriorityQueue<Key> queue = new java.util.PriorityQueue<>((a, b) -> Integer.compare(summaries.get(b).order, summaries.get(a).order));
    private long steps, until = most;
    /** Only what calls answer is asked for: where values come from is worked out first, what is done with them after. */
    private boolean values;
    /** Some code could not be read to its end: what it writes is not known. */
    private final Set<Key> unread = new LinkedHashSet<>();
    private String exhausted;
    private final Set<Key> queued = new HashSet<>();

    /** @param jar the classes of the jar, as they are written */
    public GenerationState(Collection<ClassNode> jar, Code code) {
        this.code = code;
        for (ClassNode c : jar) own.put(c.name, c);
        for (ClassNode c : jar) {
            for (String up : above(c.name)) if (!up.equals(c.name)) subclasses.computeIfAbsent(up, k -> new TreeSet<>()).add(c.name);
        }
    }

    // ------------------------------------------------------------------ classes

    private ClassNode node(String name) {
        ClassNode c = own.get(name);
        return c != null ? c : code.get(name);
    }

    private List<String> parents(String name) {
        ClassNode c = node(name);
        if (c == null) {
            List<String> known = code.parents(name);
            return known == null ? List.of() : known;
        }
        List<String> out = new ArrayList<>();
        if (c.superName != null) out.add(c.superName);
        out.addAll(c.interfaces);
        return out;
    }

    private final Map<String, Set<String>> above = new HashMap<>();

    /** The class and everything it extends or implements, nearest first. */
    private Set<String> above(String name) {
        Set<String> known = above.get(name);
        if (known != null) return known;
        Set<String> seen = new LinkedHashSet<>(List.of(name));
        ArrayDeque<String> up = new ArrayDeque<>(seen);
        while (!up.isEmpty()) for (String p : parents(up.poll())) if (seen.add(p)) up.add(p);
        above.put(name, seen);
        return seen;
    }

    private final Map<String, Src> statics = new HashMap<>(), others = new HashMap<>(), handed = new HashMap<>();
    private final List<Src> params = new ArrayList<>();

    /** One object for each place, which keeps what was asked of it. */
    private Src place(Kind kind, String path) {
        return (kind == Kind.STATIC ? statics : others).computeIfAbsent(path, p -> new Src(kind, 0, p));
    }

    private Src param(int index) {
        while (params.size() <= index) params.add(new Src(Kind.PARAM, params.size(), ""));
        return params.get(index);
    }

    private boolean extendsAny(String name, Set<String> simpleNames) {
        for (String n : above(name)) if (game(n) && simpleNames.contains(simple(n))) return true;
        return false;
    }

    private static String simple(String name) {
        return name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('$')) + 1);
    }

    /** The layer's and the game's own classes. */
    private static boolean game(String name) {
        return name.startsWith("legacyconnector/") || name.startsWith("net/minecraft/") || name.startsWith("net/minecraftforge/") || name.startsWith("net/neoforged/")
                || name.startsWith("cpw/mods/") || name.startsWith("com/mojang/") || name.startsWith("org/kylebeep/legacyconnector/");
    }

    private static final String[] LIBRARIES = {"java/", "javax/", "jdk/", "com/google/", "org/apache/", "org/slf4j/", "gnu/trove/", "it/unimi/", "scala/", "kotlin/", "org/lwjgl/",
            "org/joml/", "com/typesafe/"};

    private static boolean library(String name) {
        if (name.startsWith("[")) return true;
        for (String p : LIBRARIES) if (name.startsWith(p)) return true;
        return false;
    }

    private MethodNode declared(String owner, String name, String desc) {
        ClassNode c = node(owner);
        return c == null ? null : methods.computeIfAbsent(c, k -> {
            Map<String, MethodNode> out = new HashMap<>();
            for (MethodNode m : k.methods) out.putIfAbsent(m.name + m.desc, m);
            return out;
        }).get(name + desc);
    }

    private final Map<ClassNode, Map<String, MethodNode>> methods = new java.util.IdentityHashMap<>();
    /** The followed methods a call may run, by what the call names. */
    private final Map<Key, List<Key>> answering = new HashMap<>();

    private List<Key> answering(Key named) {
        return answering.computeIfAbsent(named, k -> {
            Set<Key> out = new LinkedHashSet<>();
            Key exact = find(k.owner, k.name, k.desc);
            if (exact != null) out.add(exact);
            Set<String> below = new TreeSet<>(subclasses.getOrDefault(k.owner, Set.of()));
            if (!game(k.owner) && !library(k.owner)) below.addAll(code.subclasses(k.owner));
            for (String sub : below) {
                MethodNode o = declared(sub, k.name, k.desc);
                if (o != null && (o.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_STATIC)) == 0) out.add(new Key(sub, k.name, k.desc));
            }
            return List.copyOf(out);
        });
    }

    /** The followed method a call on {@code owner} runs when nothing overrides it, or null. */
    private Key find(String owner, String name, String desc) {
        for (String n : above(owner)) {
            MethodNode m = declared(n, name, desc);
            if (m != null && (m.access & Opcodes.ACC_ABSTRACT) == 0) return new Key(n, name, desc);
        }
        return null;
    }

    /** Who answers a call that nobody in followed code does: the nearest class above that is not followed. An unknown mod's class before the game's. */
    private String outside(String owner) {
        String game = null, library = null;
        for (String n : above(owner)) {
            if (node(n) != null) continue;
            if (library(n)) {
                if (library == null || library.equals("java/lang/Object")) library = n;
            } else if (!game(n)) return n;
            else if (game == null) game = n;
        }
        return game != null ? game : library != null ? library : "java/lang/Object";
    }

    private record Field(String owner, boolean isFinal) {
    }

    private Field field(String owner, String name) {
        for (String n = owner; n != null;) {
            ClassNode c = node(n);
            if (c == null) return new Field(n, false);
            for (FieldNode f : c.fields) if (f.name.equals(name)) return new Field(n, (f.access & Opcodes.ACC_FINAL) != 0);
            n = c.superName;
        }
        return new Field(owner, false);
    }

    private final Map<String, Map<String, String>> named = new HashMap<>();

    private String step(String owner, String name) {
        return named.computeIfAbsent(owner, k -> new HashMap<>()).computeIfAbsent(name, k -> field(owner, name).owner + "." + name);
    }

    // ------------------------------------------------------------------ values

    private static final class Val implements Value {
        final int size;
        final Set<Src> from;
        private final int hash;

        Val(int size, Set<Src> from) {
            this.size = size;
            this.from = from;
            hash = from.hashCode() * 31 + size;
        }

        @Override
        public int getSize() {
            return size;
        }

        @Override
        public boolean equals(Object o) {
            return o == this || o instanceof Val v && v.hash == hash && v.size == size && v.from.equals(from);
        }

        @Override
        public int hashCode() {
            return hash;
        }
    }

    private static final Val ONE = new Val(1, Set.of()), TWO = new Val(2, Set.of());
    private static final Src FRESH = new Src(Kind.FRESH, 0, ""), WORLD = new Src(Kind.WORLD, 0, "");
    private static final Src MANY = new Src(Kind.OTHER, 0, "an object of many origins");

    private static final Set<String> CONSTANT = Set.of("java/lang/String", "java/lang/Integer", "java/lang/Long", "java/lang/Double", "java/lang/Float", "java/lang/Boolean",
            "java/lang/Byte", "java/lang/Short", "java/lang/Character", "java/lang/Number", "java/lang/Class", "java/lang/Enum", "java/util/UUID", "java/util/regex/Pattern",
            "java/util/Locale", "java/math/BigInteger", "java/math/BigDecimal");

    private static Val plain(Type t) {
        return t.getSize() == 2 ? TWO : ONE;
    }

    /** Whether nobody can change a value of the type. */
    private boolean constant(Type t) {
        return t.getSort() != Type.ARRAY && (t.getSort() != Type.OBJECT || CONSTANT.contains(t.getInternalName()) || fixed(t.getInternalName()));
    }

    private final Map<String, Boolean> fixed = new HashMap<>();
    /** The game's own values. */
    private static final Set<String> VALUES = Set.of("IBlockState", "BlockState", "ResourceLocation");
    private static final Set<String> VALUE_FIELDS = Set.of("BlockPos.ORIGIN", "Vec3i.NULL_VECTOR", "Vec3d.ZERO");

    /** Whether the class's objects are values: the game's enums, and classes whose fields are all final and values themselves, as those of all classes below. */
    private boolean fixed(String name) {
        if (name.equals("java/lang/Object")) return false; // may be anything
        Boolean known = fixed.get(name);
        if (known != null) return known;
        Set<String> seen = new LinkedHashSet<>(List.of(name));
        ArrayDeque<String> todo = new ArrayDeque<>(seen);
        while (!todo.isEmpty()) {
            String n = todo.poll();
            if (CONSTANT.contains(n) || n.equals("java/lang/Object") || Boolean.TRUE.equals(fixed.get(n))) continue;
            List<String> more = Boolean.FALSE.equals(fixed.get(n)) ? null : wanted(n);
            if (more == null) {
                fixed.put(name, false);
                return false;
            }
            for (String t : more) if (seen.add(t)) todo.add(t);
        }
        for (String n : seen) fixed.put(n, true);
        return true;
    }

    /** The classes that must be values for this one to be, or null when it is none. */
    private List<String> wanted(String name) {
        if (library(name)) return null;
        if (game(name) && node(name) == null) return VALUES.contains(simple(name)) || above(name).contains("java/lang/Enum") ? List.of() : null;
        ClassNode c = node(name);
        if (c == null || (c.access & (Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT)) == Opcodes.ACC_INTERFACE + Opcodes.ACC_ABSTRACT) return null;
        List<String> out = new ArrayList<>(List.of(c.superName));
        for (FieldNode f : c.fields) {
            if ((f.access & Opcodes.ACC_STATIC) != 0) continue;
            Type t = Type.getType(f.desc);
            if ((f.access & Opcodes.ACC_FINAL) == 0 || t.getSort() == Type.ARRAY) return null;
            if (t.getSort() != Type.OBJECT) continue;
            if (t.getInternalName().equals("java/lang/Object")) return null; // may be anything
            out.add(t.getInternalName());
        }
        out.addAll(subclasses.getOrDefault(name, Set.of()));
        out.addAll(code.subclasses(name));
        return out;
    }

    /** What each field is declared as, by its place's last step. */
    private final Map<String, String> declared = new HashMap<>();

    private String step(FieldInsnNode f) {
        String at = step(f.owner, f.name);
        declared.putIfAbsent(at, f.desc);
        return at;
    }

    /** Whether the place is one of the game's objects that hold no others: a block that came out of a list is no list. */
    private boolean single(Src s) {
        String type = s.path.isEmpty() ? null : declared.get(s.last());
        if (type == null || !type.startsWith("L")) return false;
        String name = type.substring(1, type.length() - 1);
        if (!game(name) || code.parents(name) == null && node(name) == null) return false;
        for (String n : above(name)) if (!game(n) && !n.equals("java/lang/Object") && !n.equals("java/lang/Comparable") && !n.equals("java/lang/Enum") && !n.equals("java/io/Serializable")
                && !n.startsWith("java/lang/constant/")) return false;
        return true;
    }

    /** The same places without what cannot be inside of them. */
    private Set<Src> within(Set<Src> from, Set<Src> inside) {
        Set<Src> out = new HashSet<>();
        for (Src s : from) {
            out.add(single(s) ? s : s.then(INSIDE));
            if (s.kind == Kind.FRESH) out.addAll(inside);
        }
        return out;
    }

    private static Set<Src> limited(Set<Src> all) {
        return all.size() > WIDEST ? Set.of(MANY) : Set.copyOf(all);
    }

    /** Every value once: a long method compares the same few at each of its jumps. */
    private final Map<Set<Src>, Val> vals = new HashMap<>();
    private final Map<Val, Map<Val, Val>> merged = new java.util.IdentityHashMap<>();

    private Val of(Set<Src> from) {
        if (from.isEmpty()) return ONE;
        Val known = vals.get(from);
        if (known == null) {
            known = new Val(1, limited(from));
            vals.put(known.from, known);
        }
        return known;
    }

    private Val merge(Val a, Val b) {
        if (a.from.containsAll(b.from) || a.from.contains(MANY)) return a;
        Set<Src> all = new HashSet<>(a.from);
        all.addAll(b.from);
        return a.size == 1 ? of(all) : new Val(a.size, limited(all));
    }

    private static Set<Src> through(Set<Src> from, String step, Set<Src> inside) {
        Set<Src> out = new HashSet<>();
        for (Src s : from) {
            out.add(s.then(step));
            if (s.kind == Kind.FRESH) out.addAll(inside);
        }
        return out;
    }

    private static Set<Src> outer(Set<Src> from) {
        Set<Src> out = new HashSet<>(from);
        out.remove(FRESH);
        return out;
    }

    // ------------------------------------------------------------------ one method

    private final class Reader extends Interpreter<Val> {
        final Map<Integer, Integer> params = new HashMap<>();
        /** What objects made in this method may hold of others. */
        final Set<Src> inside = new HashSet<>();
        final Key self;

        Reader(Key self, MethodNode m) {
            super(Opcodes.ASM9);
            this.self = self;
            int local = 0, index = 0;
            if ((m.access & Opcodes.ACC_STATIC) == 0) params.put(local++, index++);
            for (Type t : Type.getArgumentTypes(m.desc)) {
                params.put(local, index++);
                local += t.getSize();
            }
        }

        @Override
        public Val newValue(Type type) {
            return type == null ? ONE : type == Type.VOID_TYPE ? null : plain(type);
        }

        @Override
        public Val newParameterValue(boolean instance, int local, Type type) {
            return constant(type) ? plain(type) : of(Set.of(param(params.get(local))));
        }

        @Override
        public Val newOperation(AbstractInsnNode insn) {
            switch (insn.getOpcode()) {
                case Opcodes.NEW:
                    return of(Set.of(FRESH));
                case Opcodes.GETSTATIC: {
                    FieldInsnNode f = (FieldInsnNode) insn;
                    Type t = Type.getType(f.desc);
                    return constant(t) || game(f.owner) && VALUE_FIELDS.contains(simple(f.owner) + "." + f.name) ? plain(t) : of(Set.of(place(Kind.STATIC, step(f.owner, f.name))));
                }
                case Opcodes.LCONST_0, Opcodes.LCONST_1, Opcodes.DCONST_0, Opcodes.DCONST_1:
                    return TWO;
                case Opcodes.LDC:
                    return ((LdcInsnNode) insn).cst instanceof Long || ((LdcInsnNode) insn).cst instanceof Double ? TWO : ONE;
                default:
                    return ONE;
            }
        }

        @Override
        public Val copyOperation(AbstractInsnNode insn, Val v) {
            return v;
        }

        @Override
        public Val unaryOperation(AbstractInsnNode insn, Val v) {
            switch (insn.getOpcode()) {
                case Opcodes.GETFIELD: {
                    FieldInsnNode f = (FieldInsnNode) insn;
                    Type t = Type.getType(f.desc);
                    return constant(t) ? plain(t) : of(through(v.from, step(f), inside));
                }
                case Opcodes.NEWARRAY, Opcodes.ANEWARRAY:
                    return of(Set.of(FRESH));
                case Opcodes.CHECKCAST:
                    return constant(Type.getObjectType(((TypeInsnNode) insn).desc)) ? ONE : v;
                case Opcodes.LNEG, Opcodes.DNEG, Opcodes.I2L, Opcodes.I2D, Opcodes.L2D, Opcodes.F2L, Opcodes.F2D, Opcodes.D2L:
                    return TWO;
                default:
                    return ONE;
            }
        }

        @Override
        public Val binaryOperation(AbstractInsnNode insn, Val a, Val b) {
            switch (insn.getOpcode()) {
                case Opcodes.AALOAD:
                    return of(through(a.from, ELEMENT, inside));
                case Opcodes.LALOAD, Opcodes.DALOAD, Opcodes.LADD, Opcodes.LSUB, Opcodes.LMUL, Opcodes.LDIV, Opcodes.LREM, Opcodes.LSHL, Opcodes.LSHR, Opcodes.LUSHR,
                        Opcodes.LAND, Opcodes.LOR, Opcodes.LXOR, Opcodes.DADD, Opcodes.DSUB, Opcodes.DMUL, Opcodes.DDIV, Opcodes.DREM:
                    return TWO;
                default:
                    return ONE;
            }
        }

        @Override
        public Val ternaryOperation(AbstractInsnNode insn, Val a, Val b, Val c) {
            return ONE;
        }

        @Override
        public Val naryOperation(AbstractInsnNode insn, List<? extends Val> args) {
            if (insn.getOpcode() == Opcodes.MULTIANEWARRAY) return of(Set.of(FRESH));
            Type t = Type.getReturnType(insn instanceof MethodInsnNode m ? m.desc : ((InvokeDynamicInsnNode) insn).desc);
            return constant(t) ? plain(t) : of(call(self, insn, args, inside).returns);
        }

        @Override
        public void returnOperation(AbstractInsnNode insn, Val v, Val expected) {
        }

        @Override
        public Val merge(Val a, Val b) {
            if (a == b || a.equals(b)) return a;
            if (a.size != b.size) return ONE;
            Map<Val, Val> with = merged.computeIfAbsent(a, k -> new java.util.IdentityHashMap<>(4));
            Val both = with.get(b);
            if (both == null) with.put(b, both = GenerationState.this.merge(a, b));
            return both;
        }
    }

    /** What one instruction does. */
    private static final class Deed {
        Map<Src, Integer> effects = new HashMap<>();
        Set<Src> assigned = new HashSet<>();
        Set<Src> returns = new HashSet<>(), guards = new HashSet<>();
        boolean writesWorld;
        /** The effects once they are complete: a deed is kept for as long as its jar is read, and a map takes many times the room. */
        Src[] at;
        byte[] how;

        Deed done() {
            at = new Src[effects.size()];
            how = new byte[at.length];
            int i = 0;
            for (var e : effects.entrySet()) {
                at[i] = e.getKey();
                how[i++] = (byte) (int) e.getValue();
            }
            effects = null;
            returns = null;
            assigned = Set.copyOf(assigned);
            guards = Set.copyOf(guards);
            return this;
        }

        boolean touches(Src s) {
            for (Src x : at) if (x.equals(s)) return true;
            return false;
        }

        void read(Src s) {
            effects.merge(s, READ | SEEN, (a, b) -> a | b);
        }

        void write(Src s) {
            effects.merge(s, WRITE, (a, b) -> a | b);
        }
    }

    /** Objects that belong to one place of the world, or to one stack: who changes them is at that place. */
    private static final Set<String> PLACED = Set.of("TileEntity", "Entity", "ItemStack", "NBTBase", "Chunk", "BlockEntity", "ChunkAccess", "Tag", "CompoundTag");

    /** One object for all places. */
    private static final Set<String> REGISTERED = Set.of("Block", "Item", "BiomeGenBase", "Biome", "WorldGenerator");

    private void write(Deed d, Src at, String step, String owner) {
        if (at.kind == Kind.FRESH) return;
        if (at.kind != Kind.WORLD) d.write(at.then(step));
        else if (owner != null && !extendsAny(owner, PLACED)) d.write(place(Kind.OTHER, step));
    }

    private void read(Deed d, Src at, String step, String owner) {
        if (at.kind == Kind.FRESH) return;
        if (at.kind != Kind.WORLD) d.read(at.then(step));
        else if (owner != null && !game(owner) && !extendsAny(owner, PLACED)) d.read(place(Kind.OTHER, step));
    }

    /** {@code holder.step} has a value of this call from here on, whatever it had. */
    private static void assign(Deed d, Val holder, String step) {
        if (holder.from.size() != 1) return;
        Src only = holder.from.iterator().next();
        if (one(only)) {
            Src at = only.then(step);
            if (!at.path.endsWith(DEEP)) d.assigned.add(at);
        }
    }

    /** Whether the place names one object only. */
    private static boolean one(Src s) {
        return (s.kind == Kind.PARAM || s.kind == Kind.STATIC) && !s.path.contains(ELEMENT) && !s.path.contains(INSIDE) && !s.path.endsWith(DEEP);
    }

    private static final Set<String> CHANGES = Set.of("add", "addAll", "addFirst", "addLast", "put", "putAll", "putIfAbsent", "remove", "removeAll", "removeFirst", "removeLast", "removeIf",
            "retainAll", "clear", "set", "push", "pop", "poll", "pollFirst", "pollLast", "offer", "offerFirst", "offerLast", "compute", "computeIfAbsent", "computeIfPresent", "merge",
            "replace", "replaceAll", "sort", "insert", "append", "delete", "deleteCharAt", "setLength", "reverse", "flip", "increment", "adjustValue", "adjustOrPutValue", "enqueue",
            "dequeue", "or", "and", "xor", "andNot", "setElementAt", "addElement", "removeElement", "removeAllElements", "trimToSize", "ensureCapacity", "reset", "write", "setSize",
            "invalidate", "invalidateAll", "setTime", "setTimeInMillis", "getAndIncrement", "incrementAndGet", "getAndAdd", "addAndGet", "decrementAndGet", "getAndSet", "compareAndSet",
            "lazySet");
    private static final Set<String> VIEWS = Set.of("java/util/Iterator", "java/util/ListIterator", "java/util/Enumeration", "java/util/Map$Entry");

    private static final List<String> MOVING = List.of("java/text/", "java/util/regex/Matcher", "java/util/Scanner", "java/util/StringTokenizer", "java/util/WeakHashMap", "java/util/Formatter",
            "java/security/MessageDigest", "java/util/zip/", "java/io/", "java/nio/");

    /** Library classes whose objects change with nearly every call, whatever it is named. */
    private static boolean moves(String owner) {
        return starts(owner, MOVING);
    }

    /** What a random keeps. Only java.util.Random is made for several threads: another one that runs on is something shared, as a collection is. */
    private static String numbers(String random) {
        return random.equals("java/util/Random") ? SEED : INSIDE;
    }

    private static boolean random(String owner) {
        return owner.equals("java/util/Random") || owner.endsWith("/MersenneTwister") || owner.equals("java/util/SplittableRandom");
    }

    private Deed library(String owner, MethodInsnNode m, List<? extends Val> args, Set<Src> inside) {
        Deed d = new Deed();
        String name = m.name;
        boolean instance = m.getOpcode() != Opcodes.INVOKESTATIC;
        if (name.equals("<init>")) {
            for (int i = 1; i < args.size(); i++) inside.addAll(outer(args.get(i).from));
            return d;
        }
        if (owner.startsWith("java/lang/reflect/") && (name.equals("invoke") || name.startsWith("set") && !name.equals("setAccessible") || name.equals("newInstance"))
                || owner.equals("java/lang/Class") && name.equals("newInstance") || owner.startsWith("java/lang/invoke/") && name.startsWith("invoke")) {
            Src s = place(Kind.OTHER, "reflection");
            d.read(s);
            d.write(s);
            d.returns.add(s);
            return d;
        }
        if (owner.equals("java/lang/System") && name.equals("arraycopy")) {
            for (Src s : args.get(0).from) read(d, s, ELEMENT, null);
            for (Src s : args.get(2).from) write(d, s, ELEMENT, null);
            return d;
        }
        if (owner.equals("java/util/Arrays") && (name.equals("fill") || name.startsWith("sort") || name.startsWith("parallel"))) {
            for (Src s : args.get(0).from) write(d, s, ELEMENT, null);
            if (name.equals("fill") && args.size() == 2) assign(d, args.get(0), ELEMENT);
            return d;
        }
        if (random(owner) && instance) {
            String numbers = numbers(owner);
            for (Src s : args.get(0).from) {
                if (!name.equals("setSeed")) read(d, s, numbers, null);
                write(d, s, numbers, null);
            }
            if (name.equals("setSeed")) assign(d, args.get(0), numbers);
            return d;
        }
        if (owner.startsWith("java/lang/") && !owner.startsWith("java/lang/StringBu") && !owner.equals("java/lang/Iterable") && !owner.equals("java/lang/ThreadLocal")
                && !owner.equals("java/lang/Object") || owner.startsWith("java/io/PrintStream") || owner.contains("/logging/") || owner.startsWith("org/slf4j/")) return d;
        if (name.equals("clone")) {
            d.returns.add(FRESH);
            for (Src s : args.get(0).from) read(d, s, ELEMENT, null);
            inside.addAll(outer(through(args.get(0).from, ELEMENT, inside)));
            return d;
        }
        if (owner.equals("java/lang/Object")) return d;
        if (instance) {
            boolean view = VIEWS.contains(owner);
            boolean changes = view ? name.equals("remove") || name.equals("setValue") || name.equals("set") || name.equals("add")
                    : CHANGES.contains(name) || name.startsWith("next") || moves(owner);
            for (Src s : args.get(0).from) {
                if (single(s)) continue;
                if (changes) write(d, s, INSIDE, null);
                if (!name.equals("clear")) read(d, s, INSIDE, null);
            }
            if (name.equals("clear")) assign(d, args.get(0), INSIDE);
            if (changes && args.get(0).from.contains(FRESH)) for (int i = 1; i < args.size(); i++) inside.addAll(outer(args.get(i).from));
        } else if (owner.equals("java/util/Collections") && Set.of("sort", "shuffle", "reverse", "swap", "addAll").contains(name)) {
            for (Src s : args.get(0).from) {
                read(d, s, INSIDE, null);
                write(d, s, INSIDE, null);
            }
        }
        if (!constant(Type.getReturnType(m.desc))) {
            d.returns.add(FRESH);
            for (Val a : args) d.returns.addAll(within(a.from, inside));
        }
        return d;
    }

    /** The game's classes whose objects change when their methods are called. */
    private static final Set<String> HOLDERS = Set.of("ItemStack", "NBTTagCompound", "NBTTagList", "TileEntity", "Entity", "StructureBoundingBox", "ChunkCoordinates", "MutableBlockPos",
            "WorldSavedData", "SavedData", "InventoryBasic", "MapGenBase", "WorldGenerator", "StructureStart", "StructureComponent", "Vec3", "AxisAlignedBB", "BiomeDecorator");
    private static final List<String> ASKS = List.of("get", "is", "has", "copy", "intersects", "can", "mcc$write", "setBlockAndNotifyAdequately", "func_150515_a");
    private static final List<String> BUILDS = List.of("setBlock", "spawnEntity", "setTileEntity", "notify", "generate", "mcc$write", "func_", "place", "addFreshEntity", "removeBlock",
            "destroyBlock", "decorate");

    private static boolean starts(String name, List<String> with) {
        for (String w : with) if (name.startsWith(w)) return true;
        return false;
    }

    /** Static fields of the old game that the layer keeps for each thread. */
    private static final Set<String> PER_THREAD = Set.of("BlockFalling.mcc$get$fallInstantly", "BlockFalling.mcc$set$fallInstantly");

    /** A call that leaves the jar for the layer or the game. */
    private Deed game(String owner, MethodInsnNode m, List<? extends Val> args, Set<Src> inside) {
        Deed d = new Deed();
        boolean instance = m.getOpcode() != Opcodes.INVOKESTATIC;
        Type returned = Type.getReturnType(m.desc);
        // a random that is handed on is drawn from there: its code is not read
        Type[] handed = Type.getArgumentTypes(m.desc);
        for (int i = 0; i < handed.length; i++) {
            if (handed[i].getSort() != Type.OBJECT || !random(handed[i].getInternalName())) continue;
            for (Src s : args.get(args.size() - handed.length + i).from) {
                read(d, s, numbers(handed[i].getInternalName()), null);
                write(d, s, numbers(handed[i].getInternalName()), null);
            }
        }
        if (!instance && PER_THREAD.contains(simple(m.owner) + "." + m.name)) return d;
        // a field of the old game that the layer keeps behind two methods
        if (!instance && m.name.startsWith("mcc$get$")) {
            String step = m.owner + "." + m.name.substring(8);
            if (args.isEmpty()) d.read(place(Kind.STATIC, step));
            else for (Src s : args.get(0).from) read(d, s, step, m.owner);
            if (!constant(returned)) d.returns.addAll(args.isEmpty() ? Set.of(place(Kind.STATIC, step)) : through(args.get(0).from, step, inside));
            return d;
        }
        if (!instance && m.name.startsWith("mcc$set$")) {
            String step = m.owner + "." + m.name.substring(8);
            if (args.size() < 2) {
                Src s = place(Kind.STATIC, step);
                d.write(s);
                d.assigned.add(s);
            } else {
                for (Src s : args.get(0).from) write(d, s, step, m.owner);
                assign(d, args.get(0), step);
                if (args.get(0).from.contains(FRESH)) inside.addAll(outer(args.get(1).from));
            }
            return d;
        }
        if (m.name.equals("<init>")) {
            for (int i = 1; i < args.size(); i++) inside.addAll(outer(args.get(i).from));
            return d;
        }
        if (starts(m.name, BUILDS)) d.writesWorld = true;
        if (instance) {
            // a game generator whose code is not followed keeps nothing between calls, but for the ones that look for structures
            boolean asks = starts(m.name, ASKS) || m.name.equals("generate") && !extendsAny(owner, Set.of("MapGenBase"));
            if (!asks && extendsAny(owner, HOLDERS)) for (Src s : args.get(0).from) if (s.kind != Kind.WORLD) {
                read(d, s, owner + ".*", owner);
                write(d, s, owner + ".*", owner);
            }
            if (args.get(0).from.contains(FRESH)) for (int i = 1; i < args.size(); i++) inside.addAll(outer(args.get(i).from));
        }
        if (constant(returned)) return d;
        if (returned.getSort() == Type.OBJECT && extendsAny(returned.getInternalName(), Set.of("WorldSavedData", "SavedData"))) d.returns.add(place(Kind.OTHER, "saved data"));
        else {
            d.returns.add(WORLD);
            if (instance) d.returns.addAll(args.get(0).from);
        }
        return d;
    }

    private Deed foreign(Deed d, String owner) {
        Src s = place(Kind.OTHER, "code of another mod: " + owner.replace('/', '.'));
        d.read(s);
        d.write(s);
        d.returns.add(s);
        return d;
    }

    /** Generation code that a call may start in an object nobody can name. */
    private static final Set<String> GENERATES = Set.of("generate", "decorate", "populate", "provideChunk", "generateChunk", "genTerrainBlocks", "replaceBlocksForBiome", "buildSurface");
    private static final Set<String> GENERATORS = Set.of("WorldGenerator", "BiomeGenBase", "Biome", "BiomeDecorator", "IChunkProvider", "IChunkGenerator", "MapGenBase", "IWorldGenerator");

    /** Whether an object comes from the game, or from whoever called the method. */
    private static boolean handedOut(Src s) {
        return s.kind == Kind.WORLD || s.kind == Kind.OTHER || s.kind == Kind.PARAM && s.param > 0 && s.path.isEmpty();
    }

    /** Everything a call may do, in the terms of the method that calls. */
    private Deed call(Key from, AbstractInsnNode insn, List<? extends Val> args, Set<Src> inside) {
        if (insn instanceof InvokeDynamicInsnNode dyn) {
            Deed d = new Deed();
            d.returns.add(FRESH);
            for (Val a : args) inside.addAll(outer(a.from));
            // the function's body counts as run here
            for (Object o : dyn.bsmArgs) {
                if (!(o instanceof Handle h) || h.getTag() < Opcodes.H_INVOKEVIRTUAL) continue;
                Key k = find(h.getOwner(), h.getName(), h.getDesc());
                if (k != null) apply(d, summary(k, from), args, inside, true);
                else if (!library(h.getOwner()) && !game(h.getOwner()) && node(h.getOwner()) == null) foreign(d, h.getOwner());
            }
            return d;
        }
        MethodInsnNode m = (MethodInsnNode) insn;
        Collection<Key> targets = List.of();
        Key exact = m.owner.startsWith("[") ? null : find(m.owner, m.name, m.desc);
        if (exact != null) targets = List.of(exact);
        boolean open = m.getOpcode() == Opcodes.INVOKEVIRTUAL || m.getOpcode() == Opcodes.INVOKEINTERFACE;
        if (open && !m.owner.equals("java/lang/Object") && !m.owner.startsWith("[")) {
            Key named = new Key(m.owner, m.name, m.desc);
            targets = answering(named);
            if (targets.size() > FEW) targets = List.of(new Key(ANY + m.owner, m.name, m.desc)); // read as one method that does what any of them does
        }
        List<Deed> all = new ArrayList<>();
        if (exact == null) {
            String out = m.owner.startsWith("[") ? "java/util/Arrays" : outside(m.owner);
            if (library(out)) {
                // an abstract method of the jar's own that only the jar's classes answer
                if (!out.equals("java/lang/Object") || targets.isEmpty()) all.add(library(out, m, args, inside));
            } else if (game(out)) all.add(game(out, m, args, inside));
            else all.add(foreign(new Deed(), out));
        }
        for (Key k : targets) all.add(apply(new Deed(), summary(k, from), args, inside, false));
        if (open && GENERATES.contains(m.name) && game(m.owner) && args.get(0).from.stream().anyMatch(GenerationState::handedOut) && extendsAny(m.owner, GENERATORS)) {
            // a biome's decoration, the tree a biome hands out: any mod may have made it
            Src s = place(Kind.OTHER, "generator of the game's or any mod's: " + simple(m.owner) + "." + m.name);
            Deed d = new Deed();
            d.read(s);
            d.write(s);
            all.add(d);
        }
        if (all.size() == 1) return all.get(0);
        Deed d = new Deed();
        Set<Src> assigned = null;
        for (Deed one : all) {
            one.effects.forEach((s, e) -> d.effects.merge(s, e, (a, b) -> a | b));
            d.returns.addAll(one.returns);
            d.guards.addAll(one.guards);
            d.writesWorld |= one.writesWorld;
            if (assigned == null) assigned = new HashSet<>(one.assigned);
            else assigned.retainAll(one.assigned);
        }
        if (assigned != null) d.assigned.addAll(assigned);
        return d;
    }

    /** What is known of a called method; its caller is read again when that grows. */
    private Summary summary(Key k, Key caller) {
        Summary s = summaries.get(k);
        if (s == null) {
            summaries.put(k, s = new Summary());
            s.order = summaries.size();
            enqueue(k);
        }
        if (caller != null) s.callers.add(caller);
        if (asked != null) asked.add(new Asked(s, s.version, s.values));
        return s;
    }

    private void enqueue(Key k) {
        if (queued.add(k)) queue.add(k);
    }

    /** A summary that was used, as it was then. */
    private record Asked(Summary of, int version, int values) {
    }

    private List<Asked> asked;

    /** One call in a method: what it is handed, what came of it, and whose summaries said so. */
    private static final class Site {
        int at;
        List<Val> args;
        List<Asked> asked;
    }

    /** A method as it was read last. Where its values come from stays as it is until a summary says more of that, and a call does what it did until a summary it used says more. */
    private static final class Read {
        List<Asked> asked;
        List<Site> sites;
        boolean[] live;
        Deed[] deeds;
        List<int[]> edges;
        Set<Src> inside;
        Set<Src> returns;
        Map<Integer, Set<Src>> kept;
    }

    /** A place in the callee's terms, in the caller's. */
    private Set<Src> translate(Src s, List<? extends Val> args, Set<Src> inside) {
        if (s.kind != Kind.PARAM) return Set.of(s);
        if (s.param >= args.size()) return Set.of(); // a function's own arguments
        Set<Src> out = new HashSet<>();
        for (Src a : args.get(s.param).from) {
            if (a.kind == Kind.FRESH) {
                out.add(FRESH);
                int cut = s.path.indexOf('>');
                if (s.path.isEmpty()) out.addAll(inside);
                else if (cut >= 0) for (Src held : inside) out.add(join(held, s.path.substring(cut + 1)));
            } else out.add(join(a, s.path));
        }
        steps += 2L * out.size();
        return out;
    }

    /** The answer of {@link #translate} when it is one place, else null. */
    private Src single(Src s, List<? extends Val> args) {
        if (s.kind != Kind.PARAM) return s;
        if (s.param >= args.size()) return null;
        Set<Src> from = args.get(s.param).from;
        if (from.size() != 1) return null;
        Src a = from.iterator().next();
        if (a.kind == Kind.FRESH) return null;
        steps += 2;
        return join(a, s.path);
    }

    private Src join(Src base, String path) {
        if (path.isEmpty()) return base;
        if (base.kind == Kind.WORLD) {
            Src known = handed.get(path);
            if (known != null) return known;
            String last = new Src(Kind.PARAM, 0, path).last();
            int dot = last.lastIndexOf('.');
            String owner = dot < 0 ? null : last.substring(0, dot);
            known = owner == null || extendsAny(owner, PLACED) || game(owner) && !extendsAny(owner, REGISTERED) ? WORLD : place(Kind.OTHER, last);
            handed.put(path, known);
            return known;
        }
        if (base == MANY) return along(base, path);
        if (base.joined == null) base.joined = new HashMap<>(4);
        Src known = base.joined.get(path);
        if (known == null) base.joined.put(path, known = along(base, path));
        return known;
    }

    private static Src along(Src base, String path) {
        Src out = base;
        for (String step : path.split(">")) {
            if (!step.equals("...")) out = out.then(step);
            else if (!out.path.endsWith(DEEP)) out = new Src(out.kind, out.param, out.path + DEEP);
        }
        return out;
    }

    private Deed apply(Deed d, Summary s, List<? extends Val> args, Set<Src> inside, boolean function) {
        steps++;
        if (!values) {
            s.effects.forEach((x, e) -> {
                Src only = single(x, args);
                if (only != null) {
                    if (only.kind != Kind.FRESH && only.kind != Kind.WORLD) d.effects.merge(only, e, (a, b) -> a | b);
                    return;
                }
                for (Src at : translate(x, args, inside)) if (at.kind != Kind.FRESH && at.kind != Kind.WORLD) d.effects.merge(at, e, (a, b) -> a | b);
            });
            for (Src x : s.guards) for (Src at : translate(x, args, inside)) if (at.kind != Kind.FRESH) d.guards.add(at);
        }
        if (!function) for (Src r : s.returns) d.returns.addAll(translate(r, args, inside));
        s.kept.forEach((param, held) -> {
            if (param < args.size() && args.get(param).from.contains(FRESH)) for (Src h : held) inside.addAll(outer(translate(h, args, inside)));
        });
        d.writesWorld |= s.writesWorld;
        if (values || function || s.assigned == null) return d;
        for (Src a : s.assigned) {
            if (a.kind == Kind.STATIC) d.assigned.add(a);
            else if (a.kind == Kind.PARAM && a.param < args.size() && args.get(a.param).from.size() == 1) {
                Src base = args.get(a.param).from.iterator().next();
                Src at = one(base) ? join(base, a.path) : null;
                if (at != null && !at.path.endsWith(DEEP)) d.assigned.add(at);
            }
        }
        return d;
    }

    /** What one instruction does, given what is on the stack before it. */
    private Deed deed(Key self, AbstractInsnNode insn, Frame<Val> f, Set<Src> inside, Summary into) {
        int top = f.getStackSize() - 1;
        Deed d = new Deed();
        switch (insn.getOpcode()) {
            case Opcodes.GETFIELD: {
                FieldInsnNode g = (FieldInsnNode) insn;
                if (field(g.owner, g.name).isFinal) return null;
                for (Src s : f.getStack(top).from) read(d, s, step(g.owner, g.name), g.owner);
                return d;
            }
            case Opcodes.GETSTATIC: {
                FieldInsnNode g = (FieldInsnNode) insn;
                if (game(g.owner) && node(g.owner) == null || field(g.owner, g.name).isFinal) return null;
                d.read(place(Kind.STATIC, step(g.owner, g.name)));
                return d;
            }
            case Opcodes.PUTFIELD: {
                FieldInsnNode g = (FieldInsnNode) insn;
                Val holder = f.getStack(top - 1);
                for (Src s : holder.from) write(d, s, step(g.owner, g.name), g.owner);
                assign(d, holder, step(g.owner, g.name));
                keep(holder, f.getStack(top), inside, into);
                return d;
            }
            case Opcodes.PUTSTATIC: {
                FieldInsnNode g = (FieldInsnNode) insn;
                Src at = place(Kind.STATIC, step(g.owner, g.name));
                d.write(at);
                d.assigned.add(at);
                return d;
            }
            case Opcodes.IALOAD, Opcodes.LALOAD, Opcodes.FALOAD, Opcodes.DALOAD, Opcodes.AALOAD, Opcodes.BALOAD, Opcodes.CALOAD, Opcodes.SALOAD: {
                for (Src s : f.getStack(top - 1).from) read(d, s, ELEMENT, null);
                return d;
            }
            case Opcodes.IASTORE, Opcodes.LASTORE, Opcodes.FASTORE, Opcodes.DASTORE, Opcodes.AASTORE, Opcodes.BASTORE, Opcodes.CASTORE, Opcodes.SASTORE: {
                for (Src s : f.getStack(top - 2).from) write(d, s, ELEMENT, null);
                if (insn.getOpcode() == Opcodes.AASTORE) keep(f.getStack(top - 2), f.getStack(top), inside, into);
                return d;
            }
            case Opcodes.INVOKEVIRTUAL, Opcodes.INVOKESPECIAL, Opcodes.INVOKESTATIC, Opcodes.INVOKEINTERFACE, Opcodes.INVOKEDYNAMIC: {
                return call(self, insn, args(insn, f), inside);
            }
            case Opcodes.ARETURN:
                into.returns.addAll(f.getStack(top).from);
                if (f.getStack(top).from.contains(FRESH)) into.returns.addAll(inside);
                return null;
            default:
                return null;
        }
    }

    /** What a call is handed. */
    private static List<Val> args(AbstractInsnNode insn, Frame<Val> f) {
        String desc = insn instanceof MethodInsnNode m ? m.desc : ((InvokeDynamicInsnNode) insn).desc;
        int n = Type.getArgumentTypes(desc).length + (insn.getOpcode() == Opcodes.INVOKESTATIC || insn.getOpcode() == Opcodes.INVOKEDYNAMIC ? 0 : 1);
        List<Val> args = new ArrayList<>(n);
        for (int i = n - 1; i >= 0; i--) args.add(f.getStack(f.getStackSize() - 1 - i));
        return args;
    }

    private static void keep(Val holder, Val held, Set<Src> inside, Summary into) {
        for (Src s : holder.from) {
            if (s.kind == Kind.FRESH) inside.addAll(outer(held.from));
            else if (s.kind == Kind.PARAM) into.kept.computeIfAbsent(s.param, k -> new HashSet<>()).addAll(outer(held.from));
        }
    }

    private void unreadable(Key k, Summary old, String why) {
        Summary now = new Summary();
        Src s = place(Kind.OTHER, why + ": " + k);
        now.effects.put(s, READ | WRITE | SEEN);
        now.assigned = Set.of();
        if (!why.equals("native code")) unread.add(k);
        publish(old, now);
    }

    private void read(Key k) {
        if (++summaries.get(k).rounds > ROUNDS && !k.owner.startsWith(ANY)) {
            unreadable(k, summaries.get(k), "code too long to follow");
            return;
        }
        // what is put into an object of this method is only known when its calls are read: once more with that, until nothing is added
        Set<Src> held = Set.of();
        for (Set<Src> more; (more = read(k, held)) != null;) held = more;
        asked = null;
    }

    /** @return what the method's own objects hold, when that is more than it was read with; null when it is done */
    private Set<Src> read(Key k, Set<Src> held) {
        Summary old = summaries.get(k), now = new Summary();
        if (k.owner.startsWith(ANY)) {
            for (Key one : answering(new Key(k.owner.substring(ANY.length()), k.name, k.desc))) {
                Summary s = summary(one, k);
                steps += 1 + s.effects.size();
                s.effects.forEach((at, e) -> now.effects.merge(at, e, (a, b) -> a | b));
                now.returns.addAll(s.returns);
                now.guards.addAll(s.guards);
                s.kept.forEach((param, held2) -> now.kept.computeIfAbsent(param, x -> new HashSet<>()).addAll(held2));
                now.writesWorld |= s.writesWorld;
                if (s.assigned == null) continue; // not read yet: this is read again when it is
                if (now.assigned == null) now.assigned = new HashSet<>(s.assigned);
                else now.assigned.retainAll(s.assigned);
            }
            if (now.effects.size() > PLACES) unreadable(k, old, "code that touches too much to follow");
            else {
                if (now.returns.size() > WIDEST) {
                    now.returns.clear();
                    now.returns.add(MANY);
                }
                publish(old, now);
            }
            return null;
        }
        if (old.read != null && again(k, old)) return null;
        MethodNode m = declared(k.owner, k.name, k.desc);
        if (m == null || (m.access & Opcodes.ACC_NATIVE) != 0) {
            unreadable(k, old, "native code");
            return null;
        }
        if (m.instructions.size() > LONGEST) {
            unreadable(k, old, "code too long to follow");
            return null;
        }
        List<Asked> used = asked = new ArrayList<>();
        Reader reader = new Reader(k, m);
        reader.inside.addAll(held);
        List<int[]> edges = new ArrayList<>();
        Frame<Val>[] frames;
        int before;
        do {
            before = reader.inside.size();
            edges.clear();
            Analyzer<Val> analyzer = new Analyzer<>(reader) {
                @Override
                protected void newControlFlowEdge(int a, int b) {
                    edges.add(new int[] {a, b, 0});
                }

                @Override
                protected boolean newControlFlowExceptionEdge(int a, int b) {
                    edges.add(new int[] {a, b, 1});
                    return true;
                }
            };
            steps += m.instructions.size() * (4L + (m.maxLocals + m.maxStack) / 4);
            try {
                values = true;
                frames = analyzer.analyze(k.owner, m);
            } catch (AnalyzerException | RuntimeException e) {
                unreadable(k, old, "code that cannot be read");
                return null;
            } finally {
                values = false;
            }
            if (reader.inside.size() > WIDEST) {
                reader.inside.clear();
                reader.inside.add(MANY);
                break;
            }
        } while (reader.inside.size() != before);
        int n = m.instructions.size();
        Deed[] deeds = new Deed[n];
        boolean[] live = new boolean[n];
        List<Site> sites = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            if (frames[i] == null) continue;
            live[i] = true;
            Site last = before(old.read, i, frames[i], m.instructions.get(i), reader.inside);
            if (last != null) {
                deeds[i] = old.read.deeds[i];
                sites.add(last);
                used.addAll(last.asked);
                continue;
            }
            asked = new ArrayList<>(2);
            deeds[i] = deed(k, m.instructions.get(i), frames[i], reader.inside, now);
            if (deeds[i] != null) deeds[i].done();
            if (asked.isEmpty()) continue;
            Site site = new Site();
            site.at = i;
            site.args = args(m.instructions.get(i), frames[i]);
            site.asked = asked;
            sites.add(site);
            used.addAll(asked);
        }
        asked = null;
        if (reader.inside.size() > before && !reader.inside.contains(MANY)) return reader.inside.size() > WIDEST ? Set.of(MANY) : Set.copyOf(reader.inside);
        if (reader.inside.size() != before) old.read = null;
        else {
            Read read = old.read = new Read();
            read.asked = List.copyOf(new LinkedHashSet<>(used));
            read.sites = sites;
            read.live = live;
            read.deeds = deeds;
            read.edges = List.copyOf(edges);
            read.inside = reader.inside;
            read.returns = Set.copyOf(now.returns);
            read.kept = new HashMap<>();
            now.kept.forEach((param, all) -> read.kept.put(param, Set.copyOf(all)));
        }
        finish(k, m, old, now, live, deeds, edges);
        return null;
    }

    /** A call as it was read last, when it is handed the same and no summary it used says more since. */
    private static Site before(Read read, int at, Frame<Val> f, AbstractInsnNode insn, Set<Src> inside) {
        if (read == null || !(insn instanceof MethodInsnNode || insn instanceof InvokeDynamicInsnNode)) return null;
        Site site = null;
        for (int low = 0, high = read.sites.size() - 1; low <= high && site == null;) {
            int middle = (low + high) >>> 1, there = read.sites.get(middle).at;
            if (there == at) site = read.sites.get(middle);
            else if (there < at) low = middle + 1;
            else high = middle - 1;
        }
        if (site == null) return null;
        for (Asked a : site.asked) if (a.of.version != a.version) return null;
        if (!args(insn, f).equals(site.args)) return null;
        // what the method's own objects hold matters only where one of them is handed over
        for (Val v : site.args) if (v.from.contains(FRESH) && !inside.equals(read.inside)) return null;
        return site;
    }

    /** Reads a method whose values are where they were: only the calls whose summaries say more are looked at again. */
    private boolean again(Key k, Summary old) {
        Read read = old.read;
        for (Asked a : read.asked) if (a.of.values != a.values) return false;
        MethodNode m = declared(k.owner, k.name, k.desc);
        for (Site site : read.sites) {
            boolean more = false;
            for (Asked a : site.asked) more |= a.of.version != a.version;
            if (!more) continue;
            asked = new ArrayList<>(2);
            read.deeds[site.at] = call(k, m.instructions.get(site.at), site.args, read.inside).done();
            site.asked = asked;
            asked = null;
        }
        Summary now = new Summary();
        now.returns.addAll(read.returns);
        read.kept.forEach((param, all) -> now.kept.put(param, new HashSet<>(all)));
        finish(k, m, old, now, read.live, read.deeds, read.edges);
        return true;
    }

    /** What the method does, from what its instructions do. */
    private void finish(Key k, MethodNode m, Summary old, Summary now, boolean[] live, Deed[] deeds, List<int[]> edges) {
        int n = deeds.length;
        steps += n;
        List<Set<Src>> in = assigned(m, live, deeds, edges, now);
        Src[] setUp = setUp(m, live, deeds, edges, in);
        for (int i = 0; i < n; i++) {
            Deed d = deeds[i];
            if (d == null) continue;
            steps += d.at.length;
            Src guard = setUp[i];
            if (guard != null) now.guards.add(guard);
            for (int j = 0; j < d.at.length; j++) {
                Src s = d.at[j];
                int e = d.how[j] & ~SEEN;
                boolean first = guard != null && (guard.kind == Kind.STATIC || s.kind == Kind.PARAM && s.param == guard.param);
                now.effects.merge(s, first && (e & WRITE) != 0 ? e & ~WRITE | ONCE : e, (a, b) -> a | b);
            }
            now.guards.addAll(d.guards);
            now.writesWorld |= d.writesWorld;
        }
        if (now.returns.size() > WIDEST) {
            now.returns.clear();
            now.returns.add(MANY);
        }
        if (now.effects.size() > PLACES) {
            unreadable(k, old, "code that touches too much to follow");
            return;
        }
        publish(old, now);
    }

    /** Which places have a value of this call at each instruction, and which are read before they have. */
    private List<Set<Src>> assigned(MethodNode m, boolean[] live, Deed[] deeds, List<int[]> edges, Summary now) {
        int n = deeds.length;
        if (n == 0) return List.of();
        List<List<int[]>> next = new ArrayList<>(n);
        for (int i = 0; i < n; i++) next.add(new ArrayList<>(2));
        for (int[] e : edges) next.get(e[0]).add(e);
        List<Set<Src>> in = new ArrayList<>(java.util.Collections.nCopies(n, null));
        in.set(0, Set.of());
        ArrayDeque<Integer> work = new ArrayDeque<>(List.of(0));
        while (!work.isEmpty()) {
            int i = work.poll();
            steps += 1 + in.get(i).size() / 4;
            Set<Src> after = after(in.get(i), deeds[i]);
            for (int[] e : next.get(i)) {
                Set<Src> give = e[2] == 1 ? in.get(i) : after, had = in.get(e[1]);
                if (had == null) in.set(e[1], give);
                else if (give.containsAll(had)) continue;
                else {
                    Set<Src> both = new HashSet<>(had);
                    both.retainAll(give);
                    in.set(e[1], both);
                }
                work.add(e[1]);
            }
        }
        for (int i = 0; i < n; i++) {
            if (in.get(i) == null || !live[i]) continue;
            Deed d = deeds[i];
            if (d != null) for (int j = 0; j < d.at.length; j++) if ((d.how[j] & SEEN) != 0 && !covered(in.get(i), d.at[j])) now.effects.merge(d.at[j], SEEN, (a, b) -> a | b);
            int op = m.instructions.get(i).getOpcode();
            if (op >= Opcodes.IRETURN && op <= Opcodes.RETURN) {
                if (now.assigned == null) now.assigned = new HashSet<>(in.get(i));
                else now.assigned.retainAll(in.get(i));
            }
        }
        return in;
    }

    /**
     * The instructions only the first call reaches, each with the field that says so: behind a test of the field for null or false, where the field is set on
     * every way out (but an exception's) and no block is placed.
     */
    private Src[] setUp(MethodNode m, boolean[] live, Deed[] deeds, List<int[]> edges, List<Set<Src>> in) {
        int n = deeds.length;
        Src[] out = new Src[n];
        int[] first = null, following = null; // the edges by where they start: made for the first test of a field
        for (int i = 0; i < n; i++) {
            AbstractInsnNode get = m.instructions.get(i);
            if (deeds[i] == null || get.getOpcode() != Opcodes.GETFIELD && get.getOpcode() != Opcodes.GETSTATIC || deeds[i].at.length != 1) continue;
            Src field = deeds[i].at[0];
            if (!one(field) || out[i] != null) continue;
            AbstractInsnNode test = get.getNext();
            while (test != null && test.getOpcode() < 0) test = test.getNext();
            if (!(test instanceof org.objectweb.asm.tree.JumpInsnNode jump)) continue;
            int at = m.instructions.indexOf(test), jumps = m.instructions.indexOf(jump.label), op = test.getOpcode();
            int to = op == Opcodes.IFNONNULL || op == Opcodes.IFNE ? at + 1 : op == Opcodes.IFNULL || op == Opcodes.IFEQ ? jumps : -1;
            if (to < 0 || jumps == at + 1) continue;
            boolean[] others = new boolean[n]; // who is reached without that edge
            others[0] = true;
            steps += n / 2;
            if (first == null) {
                java.util.Arrays.fill(first = new int[n], -1);
                following = new int[edges.size()];
                for (int e = 0; e < following.length; e++) {
                    following[e] = first[edges.get(e)[0]];
                    first[edges.get(e)[0]] = e;
                }
            }
            int[] reached = new int[n];
            for (int done = 0, known = 1; done < known; done++) {
                for (int e = first[reached[done]]; e >= 0; e = following[e]) {
                    int next = edges.get(e)[1];
                    if (others[next] || reached[done] == at && next == to) continue;
                    others[next] = true;
                    reached[known++] = next;
                }
            }
            boolean sets = !others[to];
            for (int j = 0; j < n && sets; j++) {
                if (others[j] || !live[j]) continue;
                Deed d = deeds[j];
                if (d != null && d.writesWorld || unsets(m.instructions.get(j), field, d)) sets = false;
                int o = m.instructions.get(j).getOpcode();
                boolean over = o >= Opcodes.IRETURN && o <= Opcodes.RETURN;
                if (over && !in.get(j).contains(field)) sets = false;
            }
            for (int[] e : edges) if (sets && e[2] == 0 && !others[e[0]] && others[e[1]] && !after(in.get(e[0]), deeds[e[0]]).contains(field)) sets = false;
            if (sets) for (int j = 0; j < n; j++) if (!others[j] && live[j]) out[j] = field;
        }
        return out;
    }

    /** Whether the instruction puts null or zero into the field. */
    private static boolean unsets(AbstractInsnNode insn, Src field, Deed d) {
        if (d == null || insn.getOpcode() != Opcodes.PUTFIELD && insn.getOpcode() != Opcodes.PUTSTATIC || !d.touches(field)) return false;
        AbstractInsnNode value = insn.getPrevious();
        while (value != null && value.getOpcode() < 0) value = value.getPrevious();
        return value == null || value.getOpcode() == Opcodes.ACONST_NULL || value.getOpcode() == Opcodes.ICONST_0;
    }

    private static Set<Src> after(Set<Src> in, Deed d) {
        if (d == null || d.assigned.isEmpty() && d.at.length == 0) return in;
        Set<Src> out = new HashSet<>(in);
        // another object in a field: what was assigned inside the one before says nothing about it
        if (!in.isEmpty()) for (int i = 0; i < d.at.length; i++) {
            if ((d.how[i] & (WRITE | ONCE)) == 0) continue;
            Src at = d.at[i];
            out.removeIf(s -> s.kind == at.kind && s.param == at.param && s.path.length() > at.path.length() && s.path.charAt(at.path.length()) == '>' && s.path.startsWith(at.path));
        }
        out.addAll(d.assigned);
        return out.equals(in) ? in : out;
    }

    private static boolean covered(Set<Src> assigned, Src s) {
        if (assigned.isEmpty()) return false;
        if (assigned.contains(s)) return true;
        for (int at = s.path.lastIndexOf('>'); at > 0; at = s.path.lastIndexOf('>', at - 1)) if (assigned.contains(new Src(s.kind, s.param, s.path.substring(0, at)))) return true;
        return false;
    }

    private void publish(Summary old, Summary now) {
        boolean grown = false;
        for (var e : now.effects.entrySet()) {
            int had = old.effects.getOrDefault(e.getKey(), 0), both = e.getValue() | had;
            if (both == had) continue;
            old.effects.put(e.getKey(), both);
            grown = true;
        }
        boolean more = old.returns.addAll(now.returns);
        grown |= old.guards.addAll(now.guards);
        for (var e : now.kept.entrySet()) more |= old.kept.computeIfAbsent(e.getKey(), x -> new HashSet<>()).addAll(e.getValue());
        if (more) old.values++;
        grown |= more;
        if (now.writesWorld && !old.writesWorld) grown = old.writesWorld = true;
        if (now.assigned != null) {
            if (old.assigned == null) {
                old.assigned = new HashSet<>(now.assigned);
                grown = true;
            } else grown |= old.assigned.retainAll(now.assigned);
        }
        if (!grown) return;
        old.version++;
        for (Key c : old.callers) enqueue(c);
    }

    /** The work done so far, for the survey of a collection. */
    long steps() {
        return steps;
    }

    private void settle() {
        while (!queue.isEmpty()) {
            Key k = queue.poll();
            queued.remove(k);
            read(k);
            if (steps > until) throw new IllegalStateException("more than " + (until == most ? most : mostPlaced) + " steps");
            if (summaries.size() > MOST) throw new IllegalStateException("more than " + MOST + " methods");
        }
    }

    // ------------------------------------------------------------------ entry points

    /** Whether a class of the jar is a block or a tile entity, for which {@link #placed} answers. */
    boolean isPlaced(String name) {
        return own.containsKey(name) && extendsAny(name, Set.of("TileEntity", "BlockEntity", "Block"));
    }

    /** What the game calls in a jar's blocks and tile entities when a generator places one. */
    private static final Set<String> CALLED_BACK = Set.of("onBlockAdded", "breakBlock", "onNeighborBlockChange", "neighborChanged", "canBlockStay", "canPlaceBlockAt", "createNewTileEntity",
            "createTileEntity", "hasTileEntity", "getLightValue", "getLightOpacity", "getStateFromMeta", "getMetaFromState", "onBlockPreDestroy", "validate", "setWorldObj", "setWorld", "setPos",
            "readFromNBT", "markDirty", "updateContainingBlockInfo", "onLoad", "onPlace", "onRemove", "newBlockEntity", "load", "setLevel");

    /**
     * What a call of {@code method} keeps. Its random is the call's own; every other object it is handed belongs to the world. What the blocks it places do
     * when they are placed is not looked at: the game's features and other mods place them as well, so their code has an answer of its own ({@link #placed}).
     */
    public Verdict verdict(String owner, String method, String desc) {
        return verdict(owner, method, desc, new Src(Kind.PARAM, 0, ""));
    }

    /**
     * The code of the jar's blocks and tile entities that runs when somebody places or removes a block. What a tile entity keeps in itself belongs to its place.
     * What is called back in a game class's name is not followed from there: each block and tile entity answers for itself.
     */
    public List<Verdict> placed() {
        List<Verdict> out = new ArrayList<>();
        until = steps + mostPlaced; // the code behind a block may be the whole mod: it has a limit of its own, and cannot use up the generators'
        for (ClassNode c : own.values()) {
            boolean tile = extendsAny(c.name, Set.of("TileEntity", "BlockEntity"));
            if (!tile && !extendsAny(c.name, Set.of("Block"))) continue;
            for (MethodNode m : c.methods) {
                if ((m.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_STATIC | Opcodes.ACC_NATIVE)) != 0 || !CALLED_BACK.contains(m.name) && !(tile && m.name.equals("<init>"))) continue;
                out.add(verdict(c.name, m.name, m.desc, m.name.equals("<init>") ? FRESH : WORLD));
            }
        }
        return out;
    }

    private Verdict verdict(String owner, String method, String desc, Src self) {
        Key root = find(owner, method, desc);
        String name = owner + "." + method;
        if (root == null) return Verdict.not(name, "no code of its own", "another class of the game or of a mod runs");
        if (exhausted != null) {
            unread.add(root);
            return Verdict.not(name, "too much code to follow", exhausted);
        }
        Map<Src, Integer> effects = new HashMap<>();
        Set<Src> guards = new HashSet<>();
        try {
            run(root, self, effects, guards);
        } catch (IllegalStateException e) {
            exhausted = e.getMessage(); // what was read so far is not finished: no later answer may rest on it
            unread.add(root);
            queue.clear();
            queued.clear();
            return Verdict.not(name, "too much code to follow", exhausted);
        }
        return sorted(owner, name, effects, guards);
    }

    private Verdict sorted(String owner, String name, Map<Src, Integer> effects, Set<Src> guards) {
        Map<String, String> shared = new TreeMap<>();
        Set<String> scratch = new TreeSet<>(), statics = new TreeSet<>(), running = new TreeSet<>(), reads = new TreeSet<>(), once = new TreeSet<>(), copies = new TreeSet<>(), ownReads = new TreeSet<>();
        Map<String, Set<Kind>> kinds = new HashMap<>();
        Map<String, Set<String>> ways = new HashMap<>();
        Set<String> through = new HashSet<>();
        for (Src s : effects.keySet()) {
            kinds.computeIfAbsent(s.last(), k -> new HashSet<>()).add(s.kind);
            ways.computeIfAbsent(s.last(), k -> new HashSet<>()).add(s.path);
        }
        for (Src g : guards) {
            if (one(g)) once.add((g.kind == Kind.STATIC ? "static " : "own ") + g.path);
            else shared.put(g.last(), "set up by the first call, in an object that cannot be named");
        }
        for (var e : effects.entrySet()) {
            Src s = e.getKey();
            String at = s.last();
            if ((e.getValue() & WRITE) == 0) {
                if ((e.getValue() & ONCE) == 0) (s.kind == Kind.PARAM ? ownReads : reads).add(at);
                if (s.kind == Kind.PARAM && (s.param != 0 || !s.path.equals(at))) through.add(at);
                continue;
            }
            boolean seen = (e.getValue() & SEEN) != 0 || s.path.endsWith(DEEP);
            boolean isStatic = s.kind == Kind.STATIC;
            if (at.endsWith(SEED) && seen) running.add((isStatic ? "static " : s.kind == Kind.PARAM && s.param == 0 ? "own " : "other ") + s.path);
            else if (s.kind == Kind.OTHER) shared.put(at, at.indexOf('.') < 0 || at.contains(": ") ? "cannot be followed" : "a field of a registered object");
            else if (kinds.get(at).size() > 1) shared.put(at, "reached both from the generator and from elsewhere");
            else if (seen) shared.put(at, (isStatic ? "static, " : "own, ") + (at.endsWith(ELEMENT) ? "array read before it is filled" : at.endsWith(INSIDE) ? "collection" : "read before it is set"));
            else if (isStatic && s.path.indexOf('>') >= 0 && !INNER.contains(s.path.substring(s.path.indexOf('>') + 1))) shared.put(at, "a field of an object in a static field");
            else if (!isStatic && ways.get(at).size() > 1) shared.put(at, "own, reached in two ways");
            else {
                (isStatic ? statics : scratch).add(at);
                if (!isStatic) copies.add(s.path);
            }
        }
        scratch.removeAll(shared.keySet());
        statics.removeAll(shared.keySet());
        reads.removeAll(shared.keySet());
        ownReads.removeAll(shared.keySet());
        ownReads.removeAll(scratch);
        ownReads.removeIf(at -> !through.contains(at) && neverChanges(owner, at));
        return new Verdict(name, scratch, copies, statics, once, running, shared, reads, ownReads);
    }

    /**
     * The fields the code that could not be read to its end may write, or null when all could: every method it may call is looked through, without asking which
     * object is meant. An array or a collection it does more with than look into it counts as written.
     */
    Set<String> writtenUnread() {
        if (unread.isEmpty()) return null;
        Set<String> out = new HashSet<>();
        Set<Key> seen = new HashSet<>(unread);
        ArrayDeque<Key> todo = new ArrayDeque<>(unread);
        while (!todo.isEmpty()) {
            Key k = todo.poll();
            if (k.owner.startsWith(ANY)) {
                for (Key one : answering(new Key(k.owner.substring(ANY.length()), k.name, k.desc))) if (seen.add(one)) todo.add(one);
                continue;
            }
            MethodNode m = declared(k.owner, k.name, k.desc);
            if (m == null) continue;
            Set<AbstractInsnNode> looked = null;
            for (AbstractInsnNode i : m.instructions) {
                if (i instanceof FieldInsnNode f) {
                    boolean writes = f.getOpcode() == Opcodes.PUTFIELD || f.getOpcode() == Opcodes.PUTSTATIC;
                    if (writes && !making(k.owner, m).contains(f)) out.add(step(f.owner, f.name));
                    if (!f.desc.startsWith("[") && !f.desc.startsWith("Ljava/util/")) continue;
                    if (looked == null) looked = onlyLooked(k.owner, m);
                    if (!looked.contains(f)) out.add(step(f.owner, f.name) + (f.desc.startsWith("[") ? ELEMENT : INSIDE));
                } else if (i instanceof MethodInsnNode c && !c.owner.startsWith("[")) {
                    for (Key one : answering(new Key(c.owner, c.name, c.desc))) if (seen.add(one)) todo.add(one);
                } else if (i instanceof InvokeDynamicInsnNode d) {
                    for (Object o : d.bsmArgs) if (o instanceof Handle h && h.getTag() >= Opcodes.H_INVOKEVIRTUAL) {
                        Key body = find(h.getOwner(), h.getName(), h.getDesc());
                        if (body != null && seen.add(body)) todo.add(body);
                    }
                }
            }
        }
        return out;
    }

    private final Map<MethodNode, Set<AbstractInsnNode>> making = new java.util.IdentityHashMap<>(), itself = new java.util.IdentityHashMap<>();

    /** The writes a constructor does to the object it makes: nobody else has that object yet. */
    private Set<AbstractInsnNode> making(String owner, MethodNode m) {
        return m.name.equals("<init>") ? making.computeIfAbsent(m, k -> toItself(owner, m)) : Set.of();
    }

    /** The writes to fields that a method does to its own object, also through the two methods a field of the old game may be kept behind. */
    private static Set<AbstractInsnNode> toItself(String owner, MethodNode m) {
        Set<AbstractInsnNode> out = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        if ((m.access & Opcodes.ACC_STATIC) != 0 || m.instructions.size() > 5000) return out;
        for (AbstractInsnNode i : m.instructions) if (i.getOpcode() == Opcodes.ASTORE && ((org.objectweb.asm.tree.VarInsnNode) i).var == 0) return out;
        Frame<org.objectweb.asm.tree.analysis.SourceValue>[] frames;
        try {
            frames = new Analyzer<>(new org.objectweb.asm.tree.analysis.SourceInterpreter()).analyze(owner, m);
        } catch (AnalyzerException | RuntimeException e) {
            return out;
        }
        for (int n = 0; n < frames.length; n++) {
            AbstractInsnNode i = m.instructions.get(n);
            if (frames[n] == null || !(i.getOpcode() == Opcodes.PUTFIELD || i instanceof MethodInsnNode c && setter(c))) continue;
            Set<AbstractInsnNode> from = frames[n].getStack(frames[n].getStackSize() - 2).insns;
            if (!from.isEmpty() && from.stream().allMatch(a -> a.getOpcode() == Opcodes.ALOAD && ((org.objectweb.asm.tree.VarInsnNode) a).var == 0)) out.add(i);
        }
        return out;
    }

    /** A field of the old game that is written by a method of the layer. */
    private static boolean setter(MethodInsnNode c) {
        return c.getOpcode() == Opcodes.INVOKESTATIC && c.name.startsWith("mcc$set$") && Type.getArgumentTypes(c.desc).length == 2;
    }

    /** Where a field is written: in a method of which class, to its own object or to one of which type. */
    private record Written(String type, boolean itself) {}

    /** By field: everything in the jar that writes it, but for constructors at work on their own object. */
    private Map<String, List<Written>> sites;

    /**
     * Whether nothing writes a field of an object of the class once it is made. A field that only constructors write is the same for every call, whoever else has
     * a class with the same field: a biome's own top block, though another biome changes its own while it makes ground.
     */
    boolean neverChanges(String type, String field) {
        int dot = field.lastIndexOf('.');
        if (dot < 0 || INNER.stream().anyMatch(field::endsWith)) return false;
        String declaring = field.substring(0, dot), name = field.substring(dot + 1);
        if (!own.containsKey(declaring) && !(game(declaring) && Set.of("BiomeGenBase", "Biome").contains(simple(declaring)))) return false;
        if (sites == null) {
            sites = new HashMap<>();
            for (ClassNode c : own.values()) for (MethodNode m : c.methods) {
                Set<AbstractInsnNode> mine = null;
                for (AbstractInsnNode i : m.instructions) {
                    String to, at;
                    if (i.getOpcode() == Opcodes.PUTFIELD) {
                        FieldInsnNode f = (FieldInsnNode) i;
                        to = step(f.owner, f.name);
                        at = f.owner;
                    } else if (i instanceof MethodInsnNode s && setter(s)) {
                        to = s.owner + "." + s.name.substring(8);
                        at = Type.getArgumentTypes(s.desc)[0].getInternalName();
                    } else continue;
                    if (mine == null) mine = itself.computeIfAbsent(m, k -> toItself(c.name, m));
                    if (mine.contains(i) && m.name.equals("<init>")) continue;
                    sites.computeIfAbsent(to, k -> new ArrayList<>()).add(mine.contains(i) ? new Written(c.name, true) : new Written(at, false));
                }
            }
        }
        Set<String> up = above(type);
        for (Written s : sites.getOrDefault(field, List.of())) if (up.contains(s.type) || !s.itself && !own.containsKey(s.type) && !game(s.type)) return false;
        if (code.touched(field).contains("w")) return false;
        // what the class is built on, outside the jar
        for (String n : up) {
            if (own.containsKey(n) || library(n)) continue;
            if (!game(n)) return false;
            ClassNode c = code.layer(n);
            if (c == null) return false;
            for (MethodNode m : c.methods) for (AbstractInsnNode i : m.instructions) {
                if (i.getOpcode() == Opcodes.PUTFIELD && ((FieldInsnNode) i).name.equals(name) && !making(n, m).contains(i)) return false;
            }
        }
        return true;
    }

    private static final Set<String> LOOKS = Set.of("get", "size", "isEmpty", "contains", "containsKey", "containsValue", "getOrDefault", "indexOf", "equals", "hashCode", "toString");

    /** The arrays and collections a method takes out of fields and only looks into: an array's elements and length, a collection's contents, one by one. */
    static Set<AbstractInsnNode> onlyLooked(String owner, MethodNode m) {
        Set<AbstractInsnNode> out = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        if (m.instructions.size() > 5000) return out;
        Frame<org.objectweb.asm.tree.analysis.SourceValue>[] frames;
        try {
            frames = new Analyzer<>(new org.objectweb.asm.tree.analysis.SourceInterpreter(Opcodes.ASM9) {
                @Override
                public org.objectweb.asm.tree.analysis.SourceValue copyOperation(AbstractInsnNode insn, org.objectweb.asm.tree.analysis.SourceValue v) {
                    return v;
                }
            }).analyze(owner, m);
        } catch (AnalyzerException | RuntimeException e) {
            return out;
        }
        for (AbstractInsnNode i : m.instructions) if (i.getOpcode() == Opcodes.GETFIELD || i.getOpcode() == Opcodes.GETSTATIC) out.add(i);
        for (int n = 0; n < frames.length; n++) {
            AbstractInsnNode i = m.instructions.get(n);
            int op = i.getOpcode(), top = frames[n] == null ? -1 : frames[n].getStackSize() - 1;
            if (op < 0 || top < 0) continue;
            int uses, looks = -1; // how many values the instruction takes, and which of them it only looks into (counted from the top)
            if (i instanceof MethodInsnNode c) {
                int args = Type.getArgumentTypes(c.desc).length;
                uses = args + (op == Opcodes.INVOKESTATIC ? 0 : 1);
                if (op != Opcodes.INVOKESTATIC && (c.owner.startsWith("[") && c.name.equals("clone") || c.owner.startsWith("java/util/") && LOOKS.contains(c.name))) looks = args;
            } else if (i instanceof InvokeDynamicInsnNode d) uses = Type.getArgumentTypes(d.desc).length;
            else if (op >= Opcodes.IALOAD && op <= Opcodes.SALOAD) {
                uses = 2;
                looks = 1;
            } else if (op == Opcodes.PUTFIELD || op == Opcodes.PUTSTATIC || op == Opcodes.ARETURN) uses = 1;
            else if (op >= Opcodes.IASTORE && op <= Opcodes.SASTORE) uses = 3;
            else continue; // copies, tests, the length
            for (int u = 0; u < uses && u <= top; u++) for (AbstractInsnNode from : frames[n].getStack(top - u).insns) {
                // an array inside an array is not followed further
                if (u != looks || from instanceof FieldInsnNode f && f.desc.startsWith("[[") && op == Opcodes.AALOAD) out.remove(from);
            }
        }
        return out;
    }

    /** The fields that code of the jar writes which none of the entry points asked for so far reaches. A constructor makes its own object, and a class is set up before anybody uses it. */
    Set<String> writtenElsewhere() {
        Set<String> out = new HashSet<>();
        for (ClassNode c : own.values()) for (MethodNode m : c.methods) {
            if (m.name.equals("<clinit>") || summaries.containsKey(new Key(c.name, m.name, m.desc))) continue;
            for (AbstractInsnNode i : m.instructions) {
                if (i.getOpcode() != Opcodes.PUTFIELD && i.getOpcode() != Opcodes.PUTSTATIC) continue;
                FieldInsnNode f = (FieldInsnNode) i;
                if (making(c.name, m).contains(f)) continue;
                out.add(step(f.owner, f.name));
            }
        }
        return out;
    }

    /** The fields (as in {@link Verdict#own}) that code of the jar reads which none of the entry points asked for so far reaches. */
    Set<String> readElsewhere() {
        Set<String> out = new HashSet<>();
        for (ClassNode c : own.values()) for (MethodNode m : c.methods) {
            if (m.name.startsWith("<") || summaries.containsKey(new Key(c.name, m.name, m.desc))) continue;
            for (AbstractInsnNode i : m.instructions) if (i.getOpcode() == Opcodes.GETFIELD || i.getOpcode() == Opcodes.GETSTATIC) out.add(step(((FieldInsnNode) i).owner, ((FieldInsnNode) i).name));
        }
        return out;
    }

    /** Follows a method the game calls. True when the code reached writes blocks. */
    private boolean run(Key k, Src self, Map<Src, Integer> effects, Set<Src> guards) {
        List<Val> args = new ArrayList<>();
        args.add(of(Set.of(self)));
        for (Type t : Type.getArgumentTypes(k.desc)) {
            boolean callsOwn = t.getSort() == Type.ARRAY || t.getSort() == Type.OBJECT && (random(t.getInternalName()) || t.getInternalName().endsWith("RandomSource"));
            args.add(constant(t) ? plain(t) : of(Set.of(callsOwn ? FRESH : WORLD)));
        }
        summary(k, null);
        settle();
        Deed d = apply(new Deed(), summaries.get(k), args, new HashSet<>(), false);
        d.effects.forEach((s, e) -> effects.merge(s, e, (a, b) -> a | b));
        guards.addAll(d.guards);
        return d.writesWorld;
    }
}
