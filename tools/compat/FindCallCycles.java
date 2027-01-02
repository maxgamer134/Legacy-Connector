import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.Interpreter;
import org.objectweb.asm.tree.analysis.Value;

/**
 * Looks for call cycles the translation made: a method of a translated mod that calls a helper of the layer which calls, on the same object, a method
 * that ends in the first one again (its own override, or a bridge to it) and so overflows the stack. Static, so a report is a candidate: a condition on
 * the way (marked "guarded" when it is the layer's re-entry guard) can stop it. With --hooks the object is ignored and only cycles through one of the
 * layer's mixins are reported (a mod's hook that asks the game a question which a mixin answers with the same hook).
 *
 * <pre>java -cp asm.jar;asm-tree.jar;asm-analysis.jar tools/compat/FindCallCycles.java [--hooks] --game merged.jar --layer classes-or-jar... --mods jar-or-dir...</pre>
 * The mod jars are translated ones ({@code checkLegacyMod -PkeepDir}); the first --layer entry that has a class wins.
 */
public class FindCallCycles {
    static final int DEPTH = 10;
    static final List<Source> SOURCES = new ArrayList<>();
    static final Map<String, ClassNode> CLASSES = new HashMap<>();
    /** game class to the layer's mixin classes applied to it */
    static final Map<String, List<ClassNode>> MIXINS = new HashMap<>();
    static boolean hooks;

    record Source(Path dir, ZipFile zip) {
        byte[] read(String name) throws IOException {
            if (dir != null) {
                Path p = dir.resolve(name);
                return Files.isRegularFile(p) ? Files.readAllBytes(p) : null;
            }
            ZipEntry e = zip.getEntry(name);
            if (e == null) return null;
            try (InputStream in = zip.getInputStream(e)) {
                return in.readAllBytes();
            }
        }
    }

    static ClassNode node(byte[] bytes) {
        ClassNode n = new ClassNode();
        new ClassReader(bytes).accept(n, ClassReader.SKIP_FRAMES | ClassReader.SKIP_DEBUG);
        return n;
    }

    static ClassNode find(String name) {
        if (name == null || name.startsWith("java/") || name.startsWith("[")) return null;
        if (CLASSES.containsKey(name)) return CLASSES.get(name);
        ClassNode n = null;
        try {
            for (Source s : SOURCES) {
                byte[] b = s.read(name + ".class");
                if (b != null) {
                    n = node(b);
                    break;
                }
            }
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        CLASSES.put(name, n);
        return n;
    }

    static boolean layer(String owner) {
        return owner.startsWith("org/kylebeep/legacyconnector/") || owner.startsWith("legacyconnector/");
    }

    /** A method as run on an object of {@code self}: {@code slot} is the local that holds the object. */
    record Node(ClassNode owner, MethodNode method, String self, int slot) {
        String id() {
            return owner.name + "." + method.name + method.desc;
        }
    }

    static MethodNode own(ClassNode c, String name, String desc) {
        for (MethodNode m : c.methods) if (m.name.equals(name) && m.desc.equals(desc) && (m.access & Opcodes.ACC_ABSTRACT) == 0) return m;
        return null;
    }

    /** The implementation a virtual call of {@code name} runs on an object of the class {@code from}. */
    static Node resolve(String from, String name, String desc, String self, int slot) {
        Deque<String> interfaces = new ArrayDeque<>();
        for (ClassNode c = find(from); c != null; c = find(c.superName)) {
            MethodNode m = own(c, name, desc);
            if (m != null) return new Node(c, m, self, slot);
            for (ClassNode mixin : MIXINS.getOrDefault(c.name, List.of())) {
                MethodNode added = own(mixin, name, desc);
                if (added != null && annotations(added).isEmpty()) return new Node(mixin, added, self, slot);
                interfaces.addAll(mixin.interfaces);
            }
            interfaces.addAll(c.interfaces);
            if ((c.access & Opcodes.ACC_INTERFACE) != 0) break;
        }
        Set<String> seen = new HashSet<>();
        while (!interfaces.isEmpty()) {
            ClassNode c = find(interfaces.poll());
            if (c == null || !seen.add(c.name)) continue;
            MethodNode m = own(c, name, desc);
            if (m != null) return new Node(c, m, self, slot);
            interfaces.addAll(c.interfaces);
        }
        return null;
    }

    static final Map<String, Boolean> SUBTYPE = new HashMap<>();

    static boolean isSubtype(String type, String of) {
        if (type.equals(of)) return true;
        String key = type + " " + of;
        Boolean known = SUBTYPE.get(key);
        if (known != null) return known;
        SUBTYPE.put(key, false);
        ClassNode c = find(type);
        boolean is = false;
        if (c != null) {
            is = c.superName != null && isSubtype(c.superName, of);
            for (String i : c.interfaces) is |= isSubtype(i, of);
            for (ClassNode mixin : MIXINS.getOrDefault(c.name, List.of())) for (String i : mixin.interfaces) is |= isSubtype(i, of);
        }
        SUBTYPE.put(key, is);
        return is;
    }

    static List<AnnotationNode> annotations(MethodNode m) {
        List<AnnotationNode> all = new ArrayList<>();
        if (m.visibleAnnotations != null) all.addAll(m.visibleAnnotations);
        if (m.invisibleAnnotations != null) all.addAll(m.invisibleAnnotations);
        all.removeIf(a -> !a.desc.startsWith("Lorg/spongepowered/") && !a.desc.startsWith("Lcom/llamalad7/"));
        return all;
    }

    static Object value(AnnotationNode a, String key) {
        if (a.values != null) for (int i = 0; i < a.values.size(); i += 2) if (a.values.get(i).equals(key)) return a.values.get(i + 1);
        return null;
    }

    static void mixin(ClassNode c) {
        List<AnnotationNode> all = new ArrayList<>();
        if (c.visibleAnnotations != null) all.addAll(c.visibleAnnotations);
        if (c.invisibleAnnotations != null) all.addAll(c.invisibleAnnotations);
        for (AnnotationNode a : all) {
            if (!a.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;")) continue;
            if (value(a, "value") instanceof List<?> types) for (Object t : types) MIXINS.computeIfAbsent(((Type) t).getInternalName(), k -> new ArrayList<>()).add(c);
            if (value(a, "targets") instanceof List<?> names) for (Object t : names) MIXINS.computeIfAbsent(t.toString().replace('.', '/'), k -> new ArrayList<>()).add(c);
        }
    }

    /** The layer's injected handlers that run as part of a game method. */
    static List<Node> handlers(Node n) {
        List<Node> out = new ArrayList<>();
        for (ClassNode mixin : MIXINS.getOrDefault(n.owner.name, List.of())) {
            for (MethodNode h : mixin.methods) {
                for (AnnotationNode a : annotations(h)) {
                    if (!(value(a, "method") instanceof List<?> targets)) continue;
                    for (Object t : targets) {
                        String target = t.toString();
                        if (target.equals(n.method.name) || target.equals(n.method.name + n.method.desc)) out.add(new Node(mixin, h, n.self, 0));
                    }
                }
            }
        }
        return out;
    }

    /** A stack or local value: whether it is the object the walk follows. */
    record V(int size, boolean me) implements Value {
        public int getSize() {
            return size;
        }
    }

    static class Follow extends Interpreter<V> {
        final int slot;

        Follow(int slot) {
            super(Opcodes.ASM9);
            this.slot = slot;
        }

        static V other(int size) {
            return new V(size, false);
        }

        public V newValue(Type type) {
            return type == Type.VOID_TYPE ? null : other(type == null ? 1 : type.getSize());
        }

        @Override
        public V newParameterValue(boolean instance, int local, Type type) {
            return new V(type.getSize(), local == slot);
        }

        public V newOperation(AbstractInsnNode i) {
            int op = i.getOpcode();
            return other(op == Opcodes.LCONST_0 || op == Opcodes.LCONST_1 || op == Opcodes.DCONST_0 || op == Opcodes.DCONST_1
                    || i instanceof org.objectweb.asm.tree.LdcInsnNode l && (l.cst instanceof Long || l.cst instanceof Double)
                    || i instanceof org.objectweb.asm.tree.FieldInsnNode f && (f.desc.equals("J") || f.desc.equals("D")) ? 2 : 1);
        }

        public V copyOperation(AbstractInsnNode i, V v) {
            return v;
        }

        public V unaryOperation(AbstractInsnNode i, V v) {
            if (i instanceof TypeInsnNode t && t.getOpcode() == Opcodes.CHECKCAST) return v;
            int op = i.getOpcode();
            boolean wide = op == Opcodes.LNEG || op == Opcodes.DNEG || op == Opcodes.I2L || op == Opcodes.I2D || op == Opcodes.F2L || op == Opcodes.F2D
                    || op == Opcodes.L2D || op == Opcodes.D2L
                    || op == Opcodes.GETFIELD && (((org.objectweb.asm.tree.FieldInsnNode) i).desc.equals("J") || ((org.objectweb.asm.tree.FieldInsnNode) i).desc.equals("D"));
            return other(wide ? 2 : 1);
        }

        public V binaryOperation(AbstractInsnNode i, V a, V b) {
            int op = i.getOpcode();
            boolean wide = op == Opcodes.LALOAD || op == Opcodes.DALOAD || op >= Opcodes.IADD && op <= Opcodes.LXOR && (a.size == 2);
            return other(wide ? 2 : 1);
        }

        public V ternaryOperation(AbstractInsnNode i, V a, V b, V c) {
            return null;
        }

        public V naryOperation(AbstractInsnNode i, List<? extends V> values) {
            if (i instanceof MethodInsnNode m) return newValue(Type.getReturnType(m.desc));
            if (i instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode d) return newValue(Type.getReturnType(d.desc));
            return other(1);
        }

        public void returnOperation(AbstractInsnNode i, V v, V expected) {
        }

        public V merge(V a, V b) {
            return a.equals(b) ? a : new V(Math.min(a.size, b.size), a.me || b.me);
        }
    }

    static final Map<Node, List<Node>> EDGES = new HashMap<>();
    static final Set<Node> GUARDS = new HashSet<>();

    static List<Node> edges(Node n) {
        List<Node> known = EDGES.get(n);
        if (known != null) return known;
        List<Node> out = new ArrayList<>(handlers(n));
        EDGES.put(n, out);
        Frame<V>[] frames;
        try {
            frames = new Analyzer<>(new Follow(n.slot)).analyze(n.owner.name, n.method);
        } catch (AnalyzerException | RuntimeException e) {
            return out;
        }
        int at = 0;
        for (AbstractInsnNode i : n.method.instructions) {
            Frame<V> f = frames[at++];
            if (f == null || !(i instanceof MethodInsnNode c) || c.name.equals("<init>")) continue;
            if (c.name.equals("reentered") && c.owner.endsWith("/SuperCalls")) GUARDS.add(n);
            Type[] args = Type.getArgumentTypes(c.desc);
            boolean isStatic = c.getOpcode() == Opcodes.INVOKESTATIC;
            int first = f.getStackSize() - args.length;
            Node next = null;
            if (isStatic) {
                int local = 0;
                for (int a = 0; a < args.length; a++) {
                    if (f.getStack(first + a).me || hooks && a == 0) {
                        ClassNode owner = find(c.owner);
                        MethodNode m = owner == null ? null : own(owner, c.name, c.desc);
                        if (m != null) next = new Node(owner, m, n.self, local);
                        break;
                    }
                    local += args[a].getSize();
                }
            } else {
                boolean me = f.getStack(first - 1).me;
                if (!me && !hooks) continue;
                // behind an instanceof the start class does not pass, the call is on another kind of object
                if (me && !isSubtype(n.self, c.owner)) continue;
                if (c.getOpcode() == Opcodes.INVOKESPECIAL) {
                    next = resolve(c.owner, c.name, c.desc, n.self, 0);
                } else {
                    // without the object followed, a call on a supertype of the start class may be a call on the object
                    next = resolve(isSubtype(n.self, c.owner) ? n.self : c.owner, c.name, c.desc, n.self, 0);
                }
            }
            if (next != null && (!hooks || expand(next, n.self))) out.add(next);
        }
        return out;
    }

    /** Without an object to follow the walk stays near: the layer, the start class, what the layer mixes into and the methods that hand a question on. */
    static boolean expand(Node n, String self) {
        String o = n.owner.name;
        return layer(o) || isSubtype(self, o) && !o.startsWith("net/minecraft/") || MIXINS.containsKey(o) && !handlers(n).isEmpty() || o.startsWith("net/neoforged/neoforge/common/extensions/")
                || o.equals("net/minecraft/world/item/ItemStack") || o.equals("net/minecraft/world/level/block/state/BlockBehaviour$BlockStateBase");
    }

    static List<Node> cycle(Node start) {
        // breadth first: the shortest way back
        Map<Node, Node> parent = new HashMap<>();
        Map<Node, Integer> depth = new HashMap<>();
        Deque<Node> queue = new ArrayDeque<>();
        queue.add(start);
        depth.put(start, 0);
        while (!queue.isEmpty()) {
            Node n = queue.poll();
            if (depth.get(n) >= (hooks ? 8 : DEPTH)) continue;
            for (Node next : edges(n)) {
                if (next.owner == start.owner && next.method == start.method && next.slot == start.slot) {
                    List<Node> path = new ArrayList<>();
                    for (Node p = n; p != null; p = parent.get(p)) path.add(0, p);
                    boolean through = path.stream().anyMatch(p -> hooks ? p.owner.name.contains("/mixin/") && layer(p.owner.name) : layer(p.owner.name));
                    if (through) return path;
                    continue;
                }
                if (depth.putIfAbsent(next, depth.get(n) + 1) == null) {
                    parent.put(next, n);
                    queue.add(next);
                }
            }
        }
        return null;
    }

    static String shortName(Node n) {
        return n.owner.name.substring(n.owner.name.lastIndexOf('/') + 1) + "." + n.method.name;
    }

    static void jars(Path p, List<Path> out) throws IOException {
        if (Files.isDirectory(p)) {
            try (var walk = Files.walk(p)) {
                walk.filter(f -> f.toString().endsWith(".jar")).sorted().forEach(out::add);
            }
        } else out.add(p);
    }

    public static void main(String[] args) throws IOException {
        List<Path> layers = new ArrayList<>(), mods = new ArrayList<>();
        Path game = null;
        String mode = "";
        for (String a : args) {
            if (a.equals("--hooks")) hooks = true;
            else if (a.startsWith("--")) mode = a;
            else if (mode.equals("--game")) game = Path.of(a);
            else if (mode.equals("--layer")) layers.add(Path.of(a));
            else if (mode.equals("--mods")) jars(Path.of(a), mods);
        }
        if (game == null || mods.isEmpty()) {
            System.err.println("usage: [--hooks] --game merged.jar --layer classes-or-jar... --mods jar-or-dir...");
            System.exit(2);
        }
        for (Path p : layers) SOURCES.add(Files.isDirectory(p) ? new Source(p, null) : new Source(null, new ZipFile(p.toFile())));
        SOURCES.add(new Source(null, new ZipFile(game.toFile())));
        // the layer's mixins, over every layer entry (the first that has a class wins)
        Set<String> seen = new HashSet<>();
        for (Source s : SOURCES.subList(0, layers.size())) {
            List<String> names = new ArrayList<>();
            if (s.dir != null) {
                try (var walk = Files.walk(s.dir)) {
                    walk.filter(f -> f.toString().endsWith(".class")).forEach(f -> names.add(s.dir.relativize(f).toString().replace(File.separatorChar, '/')));
                }
            } else {
                s.zip.stream().map(ZipEntry::getName).filter(e -> e.endsWith(".class")).forEach(names::add);
            }
            for (String name : names) {
                if (!name.contains("/mixin/") || !layer(name) || !seen.add(name)) continue;
                ClassNode c = find(name.substring(0, name.length() - 6));
                if (c != null) mixin(c);
            }
        }
        Map<String, List<String>> found = new LinkedHashMap<>();
        int base = SOURCES.size();
        for (Path jar : mods) {
            try (ZipFile zip = new ZipFile(jar.toFile())) {
                // one jar at a time: its classes, then forget them and what was walked through them
                CLASSES.keySet().removeIf(k -> !layer(k) && !k.startsWith("net/minecraft/") && !k.startsWith("net/neoforged/"));
                EDGES.clear();
                GUARDS.clear();
                SUBTYPE.clear();
                SOURCES.add(new Source(null, zip));
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry e = entries.nextElement();
                    String name = e.getName();
                    if (!name.endsWith(".class") || name.startsWith("META-INF/") || layer(name) || name.startsWith("net/minecraft/") || name.startsWith("net/neoforged/")) continue;
                    ClassNode c = find(name.substring(0, name.length() - 6));
                    if (c == null) continue;
                    for (MethodNode m : c.methods) {
                        if ((m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) != 0 || m.name.startsWith("<")) continue;
                        List<Node> path = cycle(new Node(c, m, c.name, 0));
                        if (path == null) continue;
                        boolean guarded = path.stream().anyMatch(GUARDS::contains);
                        StringBuilder key = new StringBuilder(guarded ? "guarded " : "");
                        for (Node p : path) if (layer(p.owner.name)) key.append(shortName(p)).append(' ');
                        StringBuilder way = new StringBuilder(jar.getFileName().toString()).append(": ");
                        for (Node p : path) way.append(p.id()).append(" > ");
                        found.computeIfAbsent(key.toString().trim(), k -> new ArrayList<>()).add(way.append("again").toString());
                    }
                }
            } catch (IOException | RuntimeException e) {
                System.err.println(jar.getFileName() + ": " + e);
            } finally {
                while (SOURCES.size() > base) SOURCES.remove(SOURCES.size() - 1);
            }
        }
        found.forEach((key, ways) -> {
            System.out.println("== " + key + " (" + ways.size() + ")");
            ways.stream().limit(4).forEach(w -> System.out.println("   " + w));
        });
        System.out.println(found.size() + " kinds of cycle in " + mods.size() + " jars");
    }
}
