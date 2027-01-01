import java.io.IOException;
import java.io.PrintStream;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Who keeps old objects in memory: reads a heap dump (hprof) and prints the ways from the roots (static fields, threads, native handles) to every instance of the
 * given classes that is not the live one. Class and field names only, never a value (but the names of threads), so the text can be published; the dump cannot.
 *
 * <p>{@code java -Xmx6g tools/dev/HeapPaths.java <dump.hprof> [--live <class>.<static field>.<field>] <class> ...}
 *
 * <p>The first class is the owner (a server), the others belong to one (its levels): an instance of theirs with a field that holds the live owner is live too.
 * One walk through the whole heap from all roots stops at the old instances, so it meets everything outside them that refers to one: the holders. They come in
 * three groups: found on their own; found only through another holder (gone when that one lets go); found only through soft references (gone when memory is
 * short). Holders with the same way of classes and fields are one line with a count, the shortest way first. Weak references are not followed.
 */
public final class HeapPaths {
    private static final int UNSEEN = -2, ROOT = -1, TARGET = -3;
    private static final int MOST_HITS = 60_000, MAP_BITS = 30;
    private static final long MAP_MASK = (1L << MAP_BITS) - 1;
    private static final int NORMAL = 0, SOFT = 1, WEAK = 2;

    public static void main(String[] args) throws IOException {
        String live = null;
        List<String> rest = new ArrayList<>();
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--live") && i + 1 < args.length) live = args[++i];
            else rest.add(args[i]);
        }
        if (rest.size() < 2) {
            System.err.println("usage: java -Xmx6g HeapPaths.java <dump.hprof> [--live <class>.<static field>.<field>] <class> ...");
            System.exit(2);
        }
        new HeapPaths(Path.of(rest.get(0))).run(live, rest.subList(1, rest.size()), System.out);
    }

    // ------------------------------------------------------------------ the file

    private final MappedByteBuffer[] maps;
    private final long size, start;
    private final int idSize;

    private HeapPaths(Path file) throws IOException {
        try (FileChannel in = FileChannel.open(file, StandardOpenOption.READ)) {
            size = in.size();
            maps = new MappedByteBuffer[(int) ((size + MAP_MASK) >>> MAP_BITS)];
            for (int i = 0; i < maps.length; i++) {
                long from = (long) i << MAP_BITS;
                maps[i] = in.map(FileChannel.MapMode.READ_ONLY, from, Math.min(size - from, (1L << MAP_BITS) + 8)); // a number may lie across two maps
            }
        }
        long at = 0;
        while (u1(at) != 0) at++;
        idSize = i4(at + 1);
        start = at + 1 + 4 + 8;
        if (idSize != 8 && idSize != 4) throw new IOException("not a heap dump: ids of " + idSize + " bytes");
    }

    private int u1(long at) {
        return maps[(int) (at >>> MAP_BITS)].get((int) (at & MAP_MASK)) & 0xFF;
    }

    private int u2(long at) {
        return maps[(int) (at >>> MAP_BITS)].getShort((int) (at & MAP_MASK)) & 0xFFFF;
    }

    private int i4(long at) {
        return maps[(int) (at >>> MAP_BITS)].getInt((int) (at & MAP_MASK));
    }

    private long id(long at) {
        return idSize == 4 ? i4(at) & 0xFFFFFFFFL : maps[(int) (at >>> MAP_BITS)].getLong((int) (at & MAP_MASK));
    }

    private int width(int type) {
        return switch (type) {
            case 2 -> idSize;
            case 4, 8 -> 1;
            case 5, 9 -> 2;
            case 6, 10 -> 4;
            case 7, 11 -> 8;
            default -> throw new IllegalStateException("unknown field type " + type);
        };
    }

    private interface Entry {
        void at(int tag, long at);
    }

    /** Every record outside the heap segments ({@code at} is its body) and every entry of the segments ({@code at} is its tag byte, {@code tag} + 256). */
    private void each(Entry entry) {
        for (long at = start; at + 9 <= size; ) {
            int tag = u1(at);
            long length = i4(at + 5) & 0xFFFFFFFFL, body = at + 9, end = Math.min(size, body + length);
            if (tag == 0x0C || tag == 0x1C) {
                for (long in = body; in < end; in = next(in)) entry.at(256 + u1(in), in);
            } else {
                entry.at(tag, body);
            }
            at = body + length;
        }
    }

    private long next(long at) {
        int tag = u1(at);
        long in = at + 1;
        return switch (tag) {
            case 0xFF, 0x05, 0x07 -> in + idSize;
            case 0x01 -> in + 2L * idSize;
            case 0x02, 0x03, 0x08 -> in + idSize + 8;
            case 0x04, 0x06 -> in + idSize + 4;
            case 0x20 -> fields(at) + 2 + (long) u2(fields(at)) * (idSize + 1);
            case 0x21 -> in + 2L * idSize + 8 + (i4(in + 2L * idSize + 4) & 0xFFFFFFFFL);
            case 0x22 -> in + 2L * idSize + 8 + (i4(in + idSize + 4) & 0xFFFFFFFFL) * idSize;
            case 0x23 -> in + idSize + 9 + (i4(in + idSize + 4) & 0xFFFFFFFFL) * width(u1(in + idSize + 8));
            default -> throw new IllegalStateException("unknown heap entry " + tag + " at " + at);
        };
    }

    /** Where a class entry counts its static fields. */
    private long statics(long at) {
        long in = at + 1 + 7L * idSize + 8;
        int constants = u2(in);
        in += 2;
        for (int i = 0; i < constants; i++) in += 3 + width(u1(in + 2));
        return in;
    }

    /** Where a class entry counts its instance fields. */
    private long fields(long at) {
        long in = statics(at);
        int count = u2(in);
        in += 2;
        for (int i = 0; i < count; i++) in += idSize + 1 + width(u1(in + idSize));
        return in;
    }

    // ------------------------------------------------------------------ classes

    private static final class Cls {
        long id, superId, at;
        String name;
        int[] offsets;   // of the reference fields in an instance's bytes, its own first, then the superclass's
        String[] labels;
        byte[] kinds;
        int bytes;
        String[] staticNames;
        long[] staticValues;
        long loader;
    }

    private final Map<Long, Long> textAt = new HashMap<>();   // id -> body of the text record
    private final Map<Long, Integer> textLength = new HashMap<>();
    private final Map<Long, Long> nameOf = new HashMap<>();   // class id -> text id
    private final Map<Long, Cls> classes = new HashMap<>();
    private final Map<Long, Long> frames = new HashMap<>();
    private final Map<Integer, Long> traces = new HashMap<>();
    private final List<long[]> roots = new ArrayList<>();     // tag, id, thread serial, frame number
    private final Map<Integer, long[]> threads = new HashMap<>(); // serial -> thread object, trace serial
    private long count;

    private String text(long id) {
        Long at = textAt.get(id);
        if (at == null) return "?";
        byte[] bytes = new byte[textLength.get(id)];
        for (int i = 0; i < bytes.length; i++) bytes[i] = (byte) u1(at + i);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private void readTables() {
        // the length of a text is in its record's head, which the walk below does not hand on
        for (long r = start; r + 9 <= size; r += 9 + (i4(r + 5) & 0xFFFFFFFFL)) {
            if (u1(r) != 0x01) continue;
            long id = id(r + 9);
            textAt.put(id, r + 9 + idSize);
            textLength.put(id, i4(r + 5) - idSize);
        }
        each((tag, in) -> {
            switch (tag) {
                case 0x02 -> nameOf.put(id(in + 4), id(in + 8 + idSize));
                case 0x04 -> frames.put(id(in), in);
                case 0x05 -> traces.put(i4(in), in);
                case 256 + 0x20 -> {
                    Cls c = new Cls();
                    c.at = in;
                    c.id = id(in + 1);
                    c.superId = id(in + 1 + idSize + 4);
                    c.loader = id(in + 1 + 2L * idSize + 4);
                    classes.put(c.id, c);
                    count++;
                }
                case 256 + 0x21, 256 + 0x22, 256 + 0x23 -> count++;
                case 256 + 0x08 -> {
                    threads.put(i4(in + 1 + idSize), new long[] {id(in + 1), i4(in + 5 + idSize)});
                    roots.add(new long[] {0x08, id(in + 1), i4(in + 1 + idSize), -1});
                }
                case 256 + 0x02, 256 + 0x03 -> roots.add(new long[] {tag - 256, id(in + 1), i4(in + 1 + idSize), i4(in + 5 + idSize)});
                case 256 + 0x04, 256 + 0x06 -> roots.add(new long[] {tag - 256, id(in + 1), i4(in + 1 + idSize), -1});
                case 256 + 0x01, 256 + 0x07, 256 + 0xFF -> roots.add(new long[] {tag - 256, id(in + 1), -1, -1});
                default -> {}
            }
        });
        for (Cls c : classes.values()) {
            c.name = text(nameOf.getOrDefault(c.id, 0L)).replace('/', '.').replaceAll("[+.]0x[0-9a-f]+", "");
            long in = statics(c.at);
            int n = u2(in);
            in += 2;
            List<String> names = new ArrayList<>();
            List<Long> values = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                int type = u1(in + idSize);
                if (type == 2 && id(in + idSize + 1) != 0) {
                    names.add(text(id(in)));
                    values.add(id(in + idSize + 1));
                }
                in += idSize + 1 + width(type);
            }
            c.staticNames = names.toArray(new String[0]);
            c.staticValues = values.stream().mapToLong(Long::longValue).toArray();
        }
        for (Cls c : classes.values()) layout(c);
    }

    private void layout(Cls c) {
        if (c.offsets != null) return;
        long in = fields(c.at);
        int n = u2(in);
        in += 2;
        List<Integer> offsets = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        List<Byte> kinds = new ArrayList<>();
        int bytes = 0;
        for (int i = 0; i < n; i++, in += idSize + 1) {
            int type = u1(in + idSize);
            if (type == 2) {
                String field = text(id(in));
                offsets.add(bytes);
                labels.add(field);
                kinds.add((byte) NORMAL);
            }
            bytes += width(type);
        }
        Cls up = classes.get(c.superId);
        if (up != null) {
            layout(up);
            for (int i = 0; i < up.offsets.length; i++) {
                offsets.add(bytes + up.offsets[i]);
                labels.add(up.labels[i]);
                boolean referent = up.name.equals("java.lang.ref.Reference") && up.labels[i].equals("referent");
                kinds.add(!referent ? up.kinds[i] : c.name.equals("java.lang.ref.SoftReference") ? (byte) SOFT
                        : c.name.equals("java.lang.ref.WeakReference") || c.name.equals("java.lang.ref.PhantomReference") ? (byte) WEAK : (byte) NORMAL);
            }
            bytes += up.bytes;
        }
        c.offsets = offsets.stream().mapToInt(Integer::intValue).toArray();
        c.labels = labels.toArray(new String[0]);
        c.kinds = new byte[kinds.size()];
        for (int i = 0; i < c.kinds.length; i++) c.kinds[i] = kinds.get(i);
        c.bytes = bytes;
    }

    // ------------------------------------------------------------------ objects: a hash table of id and place in the file; the slot is the object's number

    private long[] ids, places;
    private int shift;

    private void readObjects() {
        int bits = Math.max(10, 64 - Long.numberOfLeadingZeros(count + count / 2));
        if (bits > 28) throw new IllegalStateException(count + " objects are too many");
        ids = new long[1 << bits];
        places = new long[1 << bits];
        shift = 64 - bits;
        each((tag, in) -> {
            if (tag < 256 + 0x20 || tag > 256 + 0x23) return;
            long id = id(in + 1);
            int slot = home(id);
            while (ids[slot] != 0 && ids[slot] != id) slot = slot + 1 & ids.length - 1;
            ids[slot] = id;
            places[slot] = in;
        });
    }

    private int home(long id) {
        return (int) ((id >>> 3) * 0x9E3779B97F4A7C15L >>> shift);
    }

    private int find(long id) {
        if (id == 0) return -1;
        int slot = home(id);
        while (ids[slot] != id) {
            if (ids[slot] == 0) return -1;
            slot = slot + 1 & ids.length - 1;
        }
        return slot;
    }

    /** The class of an instance; null for an array or a class object. */
    private Cls classOf(int slot) {
        long at = places[slot];
        return u1(at) == 0x21 ? classes.get(id(at + 5 + idSize)) : null;
    }

    private String typeOf(int slot) {
        long at = places[slot];
        return switch (u1(at)) {
            case 0x20 -> "class " + classes.get(ids[slot]).name;
            case 0x21 -> classOf(slot) == null ? "?" : classOf(slot).name;
            case 0x22 -> {
                Cls c = classes.get(id(at + 9 + idSize));
                yield c == null ? "Object[]" : c.name.replaceAll("^\\[+L?", "").replace(";", "") + "[]";
            }
            default -> "array";
        };
    }

    private interface Edge {
        void to(long id, int index, int kind);
    }

    private void edges(int slot, Edge edge) {
        long at = places[slot];
        switch (u1(at)) {
            case 0x20 -> {
                Cls c = classes.get(ids[slot]);
                for (int i = 0; i < c.staticValues.length; i++) edge.to(c.staticValues[i], i, NORMAL);
                if (c.loader != 0) edge.to(c.loader, c.staticValues.length, NORMAL);
            }
            case 0x21 -> {
                Cls c = classOf(slot);
                if (c == null) return;
                long data = at + 9 + 2L * idSize;
                for (int i = 0; i < c.offsets.length; i++) {
                    long to = id(data + c.offsets[i]);
                    if (to != 0) edge.to(to, i, c.kinds[i]);
                }
            }
            case 0x22 -> {
                int n = i4(at + 5 + idSize);
                long data = at + 9 + 2L * idSize;
                for (int i = 0; i < n; i++) {
                    long to = id(data + (long) i * idSize);
                    if (to != 0) edge.to(to, i, NORMAL);
                }
            }
            default -> {}
        }
    }

    /** The object a named field of an instance refers to, or 0. */
    private long field(int slot, String name) {
        Cls c = slot < 0 ? null : classOf(slot);
        if (c == null) return 0;
        for (int i = 0; i < c.labels.length; i++) if (c.labels[i].equals(name)) return id(places[slot] + 9 + 2L * idSize + c.offsets[i]);
        return 0;
    }

    private long live(String path) {
        if (path == null) return 0;
        int last = path.lastIndexOf('.'), before = path.lastIndexOf('.', last - 1);
        for (Cls c : classes.values()) {
            if (!c.name.equals(path.substring(0, before))) continue;
            for (int i = 0; i < c.staticNames.length; i++) {
                if (c.staticNames[i].equals(path.substring(before + 1, last))) return field(find(c.staticValues[i]), path.substring(last + 1));
            }
        }
        return 0;
    }

    // ------------------------------------------------------------------ the walk

    private int[] parent, queue;
    private int tail;
    private final Map<Integer, String> targets = new LinkedHashMap<>();
    private final Map<Integer, long[]> rootOf = new HashMap<>();
    private final List<int[]> hits = new ArrayList<>();   // holder, target, group
    private final long[] seen = new long[3];

    private void push(int slot, int from) {
        if (slot < 0 || parent[slot] != UNSEEN) return;
        parent[slot] = from;
        queue[tail++] = slot;
    }

    private void walk() {
        parent = new int[ids.length];
        Arrays.fill(parent, UNSEEN);
        queue = new int[(int) count + 1];
        for (int t : targets.keySet()) parent[t] = TARGET;
        for (Cls c : classes.values()) push(find(c.id), ROOT); // static fields first: they say more than a stack or a native handle
        roots.sort((a, b) -> Boolean.compare(a[0] != 0x08, b[0] != 0x08));
        for (long[] r : roots) {
            int slot = find(r[1]);
            if (slot < 0) continue;
            if (parent[slot] == TARGET) {
                hits.add(new int[] {-1 - roots.indexOf(r), slot, 0});
                seen[0]++;
            } else if (parent[slot] == UNSEEN) {
                rootOf.put(slot, r);
                push(slot, ROOT);
            }
        }
        IntList later = new IntList(), soft = new IntList(), children = new IntList();
        int head = 0;
        for (int group = 0; group < 3; group++) {
            if (group == 1) {
                for (int i = 0; i < later.size; i++) {
                    int from = later.items[i];
                    edges(from, (to, index, kind) -> {
                        if (kind == NORMAL) push(find(to), from);
                    });
                }
            } else if (group == 2) {
                for (int i = 0; i < soft.size; i += 2) {
                    int from = soft.items[i], to = soft.items[i + 1];
                    if (parent[to] == TARGET) hit(from, to, 2);
                    else push(to, from);
                }
            }
            for (; head < tail; head++) {
                int from = queue[head], in = group;
                boolean[] holds = {false};
                children.size = 0;
                edges(from, (id, index, kind) -> {
                    if (kind == WEAK) return;
                    int to = find(id);
                    if (to < 0) return;
                    if (kind == SOFT && in < 2) {
                        soft.add(from);
                        soft.add(to);
                    } else if (parent[to] == TARGET) {
                        holds[0] = true;
                        hit(from, to, in);
                    } else if (parent[to] == UNSEEN) {
                        children.add(to);
                    }
                });
                // what an old world's entity or wrapper refers to besides is no holder of its own; a collection or a class may hold others that are
                if (group == 0 && holds[0] && classOf(from) != null && owner(classOf(from).name) != null) {
                    later.add(from);
                    continue;
                }
                for (int i = 0; i < children.size; i++) push(children.items[i], from);
            }
        }
    }

    private void hit(int from, int to, int group) {
        if (seen[group]++ < MOST_HITS) hits.add(new int[] {from, to, group});
    }

    private static final class IntList {
        int[] items = new int[1024];
        int size;

        void add(int item) {
            if (size == items.length) items = Arrays.copyOf(items, size * 2);
            items[size++] = item;
        }
    }

    // ------------------------------------------------------------------ the text

    /** Whose class it is; null for Java's own. */
    private static String owner(String name) {
        String n = name.startsWith("class ") ? name.substring(6) : name;
        if (n.equals("array") || n.equals("?") || n.indexOf('.') < 0 || n.matches("(java|javax|jdk|sun|com\\.sun|it\\.unimi)\\..*")) return null;
        if (n.matches("(net\\.minecraft|com\\.mojang)\\..*")) return "the game";
        if (n.matches("(net\\.neoforged|cpw\\.mods\\.(modlauncher|cl|jarhandling|niofs)|net\\.minecraftforge\\.common\\.capabilities)\\..*")) return "NeoForge";
        if (n.startsWith("legacyconnector.") || n.startsWith("legacyconnector_synth.") || n.startsWith("org.kylebeep.legacyconnector.")) return "our layer";
        if (n.startsWith("org.openjdk.nashorn.")) return "the test's script console";
        String[] parts = n.split("\\.");
        return "mod or library " + String.join(".", Arrays.copyOf(parts, Math.min(3, parts.length - 1)));
    }

    private String label(int from, int to) {
        long id = ids[to];
        int[] found = {-1};
        edges(from, (value, index, kind) -> {
            if (found[0] < 0 && value == id && kind != WEAK) found[0] = index;
        });
        long at = places[from];
        if (u1(at) == 0x20) {
            Cls c = classes.get(ids[from]);
            return found[0] >= 0 && found[0] < c.staticNames.length ? "." + c.staticNames[found[0]] : ".<class loader>";
        }
        if (u1(at) == 0x22) return "";
        if (found[0] < 0) return ".?";
        Cls c = classOf(from);
        String text = "." + c.labels[found[0]] + (c.kinds[found[0]] == SOFT ? " (soft)" : "");
        if (c.name.equals("java.lang.ThreadLocal$ThreadLocalMap$Entry")) text += " (thread local " + staticHolding(field(from, "referent")) + ")";
        return text;
    }

    private final Map<Long, String> asked = new HashMap<>();

    /** The static field that holds the object, as a thread's own variable has no name of its own. */
    private String staticHolding(long id) {
        return asked.computeIfAbsent(id, i -> {
            for (Cls c : classes.values()) {
                for (int s = 0; s < c.staticValues.length; s++) if (c.staticValues[s] == i) return c.name + "." + c.staticNames[s];
            }
            return id == 0 ? "gone" : "in no static field, " + (find(i) < 0 ? "?" : typeOf(find(i)));
        });
    }

    private String threadName(int serial) {
        long[] thread = threads.get(serial);
        int text = thread == null ? -1 : find(field(find(thread[0]), "name"));
        int bytes = find(field(text, "value"));
        if (bytes < 0 || u1(places[bytes]) != 0x23) return "?";
        StringBuilder out = new StringBuilder();
        long at = places[bytes];
        int n = Math.min(80, i4(at + 5 + idSize));
        for (int i = 0; i < n; i++) {
            int c = u1(at + 10 + idSize + i);
            if (c >= ' ' && c < 127) out.append((char) c);
        }
        return out.toString().replaceAll("\\d+", "N"); // a pool's threads are one line
    }

    private String root(long[] r) {
        String thread = r[2] < 0 ? "" : " of thread '" + threadName((int) r[2]) + "'";
        return switch ((int) r[0]) {
            case 0x08 -> "thread '" + threadName((int) r[2]) + "'";
            case 0x03 -> "stack" + thread + frame((int) r[2], (int) r[3]);
            case 0x02, 0x04 -> "native code" + thread;
            case 0x01 -> "a native handle (JNI global)";
            case 0x06 -> "a block" + thread;
            case 0x07 -> "a monitor in use";
            default -> "a root of the virtual machine";
        };
    }

    private String frame(int serial, int number) {
        long[] thread = threads.get(serial);
        Long trace = thread == null ? null : traces.get((int) thread[1]);
        if (trace == null || number < 0 || number >= i4(trace + 8)) return "";
        Long frame = frames.get(id(trace + 12 + (long) number * idSize));
        if (frame == null) return "";
        int serialOfClass = i4(frame + 4L * idSize);
        return " in " + classBySerial(serialOfClass) + "." + text(id(frame + idSize));
    }

    private Map<Integer, String> bySerial;

    private String classBySerial(int serial) {
        if (bySerial == null) {
            bySerial = new HashMap<>();
            each((tag, in) -> {
                if (tag == 0x02) bySerial.put(i4(in), text(id(in + 8 + idSize)).replace('/', '.'));
            });
        }
        return bySerial.getOrDefault(serial, "?");
    }

    /** The way from the root to {@code holder} and on to {@code target}, one step each; the same step repeated (a chain of map nodes) is one. */
    private List<String> way(int holder, int target) {
        List<Integer> slots = new ArrayList<>();
        slots.add(target);
        for (int s = holder; s >= 0; s = parent[s]) slots.add(s);
        java.util.Collections.reverse(slots);
        List<String> out = new ArrayList<>();
        int first = slots.get(0);
        if (rootOf.containsKey(first)) out.add(root(rootOf.get(first)));
        for (int i = 0; i + 1 < slots.size(); i++) {
            int from = slots.get(i);
            String step = typeOf(from).replaceFirst("^class ", "static ") + label(from, slots.get(i + 1));
            if (out.isEmpty() || !out.get(out.size() - 1).equals(step)) out.add(step);
        }
        return out;
    }

    private static final class Line {
        List<String> way;
        int times;
        final TreeSet<String> held = new TreeSet<>();
    }

    private void run(String livePath, List<String> wanted, PrintStream out) {
        long began = System.nanoTime();
        readTables();
        readObjects();
        long live = live(livePath);
        Map<Long, Integer> owners = new LinkedHashMap<>();
        List<Integer> belongings = new ArrayList<>();
        int alive = 0;
        for (int slot = 0; slot < ids.length; slot++) {
            if (ids[slot] == 0 || u1(places[slot]) != 0x21) continue;
            Cls c = classOf(slot);
            int which = c == null ? -1 : wanted.indexOf(c.name);
            if (which == 0) {
                if (ids[slot] == live) alive++;
                else owners.put(ids[slot], owners.size() + 1);
            } else if (which > 0) {
                belongings.add(slot);
            }
        }
        for (var e : owners.entrySet()) targets.put(find(e.getKey()), simple(wanted.get(0)) + " #" + e.getValue());
        for (int slot : belongings) {
            boolean[] ofLive = {false};
            int[] of = {0};
            edges(slot, (to, index, kind) -> {
                if (live != 0 && to == live) ofLive[0] = true;
                Integer n = owners.get(to);
                if (n != null) of[0] = n;
            });
            if (ofLive[0]) alive++;
            else targets.put(slot, simple(typeOf(slot)) + " of #" + of[0]);
        }
        out.println(count + " objects; " + alive + " live and " + targets.size() + " old: " + new TreeSet<>(targets.values()));
        if (livePath != null && live == 0) out.println("nothing live at " + livePath + ": every instance counts as old");
        if (targets.isEmpty()) return;
        walk();
        String[] titles = {"HOLDERS", "ONLY THROUGH ANOTHER HOLDER (gone when that one lets go)", "ONLY THROUGH SOFT REFERENCES (gone when memory is short)"};
        int[] most = {80, 30, 20};
        for (int group = 0; group < 3; group++) {
            Map<String, Line> lines = new LinkedHashMap<>();
            for (int[] h : hits) {
                if (h[2] != group) continue;
                List<String> way = h[0] < 0 ? List.of(root(roots.get(-1 - h[0]))) : way(h[0], h[1]);
                Line line = lines.computeIfAbsent(String.join(" ", way), k -> new Line());
                line.way = way;
                line.times++;
                line.held.add(targets.get(h[1]));
            }
            out.println();
            out.println(titles[group] + ": " + lines.size() + " way(s), " + seen[group] + " reference(s)" + (seen[group] > MOST_HITS ? ", the first " + MOST_HITS + " looked at" : ""));
            List<Line> sorted = new ArrayList<>(lines.values());
            sorted.sort((a, b) -> a.way.size() - b.way.size());
            int n = 0;
            for (Line line : sorted) {
                if (++n > most[group]) {
                    out.println("  ... and " + (sorted.size() - most[group]) + " more");
                    break;
                }
                List<String> whose = new ArrayList<>();
                for (String step : line.way) {
                    String o = step.matches("(stack|thread|native code|a ).*") ? null : owner(step.replaceFirst("^static ", ""));
                    if (o != null && !whose.contains(o)) whose.add(o);
                }
                String held = line.held.size() <= 6 ? line.held.toString() : line.held.stream().limit(6).toList() + " and " + (line.held.size() - 6) + " more";
                out.println("  " + n + ". " + line.times + "x, whose: " + (whose.isEmpty() ? "Java" : String.join(" > ", whose)) + ", holds " + held);
                for (String step : line.way) out.println("       " + step);
            }
        }
        out.println();
        out.println("read in " + (System.nanoTime() - began) / 1_000_000_000L + " s");
    }

    private static String simple(String name) {
        return name.substring(name.lastIndexOf('.') + 1);
    }
}
