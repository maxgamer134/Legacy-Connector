package org.kylebeep.legacyconnector.originalcheck;

import java.io.IOException;
import java.io.PrintStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.kylebeep.legacyconnector.loader.LegacyVersion;

/**
 * Calls the pure members of the old game (no world, no registries) in the official client jar and in our shim with the same generated inputs and lists every
 * answer that differs: member, input, the original's answer, ours. Values only; nothing of the jar's code is written anywhere.
 *
 * <p>{@code OriginalCheck <version> <client jar> <class list> <known differences> <report> [class name part]}. Exit code 0: no unexplained difference; 1: there
 * are some (or an explained one is gone); 3: not run. See docs/wiki/Development.md, "Original against ours".
 */
public final class OriginalCheck {
    private static final int CALLS = 240;
    private static final int SECONDS = 20;
    private static final String STATE = "net.minecraft.block.state.IBlockState";

    enum Outcome { SAME, DIFFERS, KNOWN, ABSENT, NO_INPUT, ORIGINAL_FAILED, OURS_FAILED, NEEDS_WORLD, TIMEOUT, LEFT_OUT }

    static final class Result {
        Outcome outcome = Outcome.SAME;
        int calls, different, unexplained;
        /** Calls in which the original gave an answer instead of an exception. */
        int answered;
        /** Calls the original cannot answer without a world. */
        int worldless;
        boolean opaque;
        String note = "";
        final List<String> examples = new ArrayList<>();
        /** Every call that differs in the known way: written to the report when there are more of them than the line is for. */
        final List<String> expected = new ArrayList<>();
    }

    /** A difference that is meant to be: the member, a pattern every difference of it has to match, and why. */
    record Known(String member, Pattern only, String reason, int most) {}

    private interface Subject {
        Object call(Side side, Object target, Object[] args) throws Throwable;
    }

    private final Side original, ours;
    private final Inputs inputs;
    private final Render render;
    private final Map<String, Known> known;
    final Map<String, Result> results = new TreeMap<>();
    private final ExecutorService runner = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(null, r, "original-check", 8 << 20);
        t.setDaemon(true);
        return t;
    });

    OriginalCheck(Side original, Side ours, Map<String, Known> known) {
        this.original = original;
        this.ours = ours;
        this.known = known;
        this.inputs = new Inputs(original);
        this.render = new Render(original, ours, inputs.registered);
    }

    public static void main(String[] args) throws Exception {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        org.apache.logging.log4j.core.config.Configurator.setAllLevels("", org.apache.logging.log4j.Level.OFF);
        int code;
        try {
            code = run(args, out);
        } catch (Throwable e) {
            out.println("original check: NOT RUN (" + e + ")");
            e.printStackTrace(out);
            code = 3;
            // also where no logging of a game class can close it
            try (PrintStream file = new PrintStream(Path.of(args[4] + ".failed").toFile(), StandardCharsets.UTF_8)) {
                e.printStackTrace(file);
            } catch (IOException | RuntimeException x) {
                e.addSuppressed(x);
            }
        }
        out.flush();
        Runtime.getRuntime().halt(code);
    }

    /** Text in the class names, or {@code @file}: the classes of the file, one a line. */
    public static java.util.function.Predicate<String> named(String filter) throws IOException {
        if (!filter.startsWith("@")) return name -> name.contains(filter);
        return java.util.Set.copyOf(lines(Path.of(filter.substring(1))))::contains;
    }

    private static int run(String[] args, PrintStream out) throws Exception {
        LegacyVersion version = Arrays.stream(LegacyVersion.values()).filter(v -> v.id().equals(args[0])).findFirst().orElseThrow();
        if (!controlFindsTheDifference()) {
            out.println("original check: NOT RUN (the control difference was not found: the comparison itself is broken)");
            return 3;
        }
        String filter = args.length > 5 ? args[5] : "";
        String forge = System.getProperty("original.forge", "");
        String label = args[0] + (forge.isEmpty() ? "" : "-forge");
        List<Path> forgeJars = forge.isEmpty() ? List.of() : Arrays.stream(forge.split(java.util.regex.Pattern.quote(java.io.File.pathSeparator))).map(Path::of).toList();
        Side original = new Side("original", new OriginalClasses(Path.of(args[1]), version, forgeJars), "");
        out.println("the original is read");
        Side ours = new Side("ours", OriginalCheck.class.getClassLoader(), "legacyconnector.v" + args[0].replace('.', '_') + ".");
        if (args[0].equals("1.12.2") || args[0].equals("1.7.10")) Boot.both(original, args[0]);
        OriginalCheck check = new OriginalCheck(original, ours, known(Path.of(args[3]), label));
        List<String> classes = lines(Path.of(args[2])).stream().filter(named(filter)).toList();
        if (classes.isEmpty()) throw new IOException("no class to compare in " + args[2]);
        out.println("both sides started, " + classes.size() + " classes to compare");
        if (!forge.isEmpty()) check.leftOut(Path.of(args[3]).resolveSibling("left-out-forge.tsv"), args[0]);
        for (String c : classes) check.type(c);
        return check.report(label, out, Path.of(args[4]), filter.isEmpty());
    }

    static List<String> lines(Path file) throws IOException {
        return Files.readAllLines(file).stream().map(l -> l.replaceFirst("(^|\\s)#.*", "").stripTrailing()).filter(l -> !l.isBlank()).toList();
    }

    private static Map<String, Known> known(Path file, String version) throws IOException {
        Map<String, Known> out = new LinkedHashMap<>();
        for (String line : lines(file)) {
            String[] p = line.split("\t");
            if (p.length != 4 && p.length != 5) throw new IOException("version, member, pattern, reason expected: " + line);
            if (p[0].equals(version) || p[0].equals("*")) out.put(p[1], new Known(p[1], Pattern.compile(p[2], Pattern.DOTALL), p[3], p.length > 4 ? Integer.parseInt(p[4].trim()) : Integer.MAX_VALUE));
        }
        return out;
    }

    // ---- the calls

    /** Members of Forge's own that are never called: they reach outside the game or start it. */
    private final Map<Pattern, String> never = new LinkedHashMap<>();

    private void leftOut(Path file, String version) throws IOException {
        for (String line : lines(file)) {
            String[] p = line.split("\t");
            if (p.length != 3) throw new IOException("version, pattern, reason expected: " + line);
            if (p[0].equals(version) || p[0].equals("*")) never.put(Pattern.compile(p[1]), p[2]);
        }
        if (never.isEmpty()) throw new IOException("nothing is left out by " + file);
    }

    private boolean isLeftOut(String key) {
        String name = key.replaceFirst("\\(.*", "");
        for (var e : never.entrySet()) {
            if (!e.getKey().matcher(name).matches()) continue;
            Result r = new Result();
            r.outcome = Outcome.LEFT_OUT;
            r.note = e.getValue();
            results.put(key, r);
            return true;
        }
        return false;
    }

    void type(String name) {
        if (isLeftOut(name)) return;
        Class<?> c;
        try {
            c = original.type(name);
        } catch (ClassNotFoundException | LinkageError e) {
            fail(name, Outcome.ORIGINAL_FAILED, e);
            return;
        }
        try {
            ours.type(name);
        } catch (ClassNotFoundException e) {
            fail(name, Outcome.ABSENT, e);
            return;
        } catch (LinkageError e) {
            fail(name, Outcome.OURS_FAILED, e);
            return;
        }
        for (Field f : sorted(c.getDeclaredFields())) {
            if (Modifier.isPublic(f.getModifiers()) && Modifier.isStatic(f.getModifiers()) && !f.isSynthetic()) constant(name, f);
        }
        if (!Modifier.isAbstract(c.getModifiers()) && !c.isEnum()) for (Constructor<?> k : sorted(c.getDeclaredConstructors())) {
            if (!Modifier.isPublic(k.getModifiers())) continue;
            String[] p = names(k.getParameterTypes());
            member(name + ".<init>" + signature(p), null, p, side -> {
                Constructor<?> m = side.type(name).getDeclaredConstructor(side.types(p));
                m.setAccessible(true);
                return (s, target, a) -> m.newInstance(a);
            });
        }
        for (Method k : sorted(c.getDeclaredMethods())) {
            if (!Modifier.isPublic(k.getModifiers()) || k.isSynthetic() || fromLibrary(c, k)) continue;
            // fills the registries, which was done at the start
            if (Modifier.isStatic(k.getModifiers()) && k.getName().startsWith("register")) continue;
            String[] p = names(k.getParameterTypes());
            boolean isStatic = Modifier.isStatic(k.getModifiers());
            member(name + "." + k.getName() + signature(p), isStatic ? null : name, p, side -> {
                Method m = side.type(name.endsWith(".IBlockProperties") ? STATE : name).getMethod(k.getName(), side.types(p));
                m.setAccessible(true);
                return (s, target, a) -> m.invoke(target, a);
            });
        }
    }

    /** A method the game only passes on to a library class above it (PacketBuffer is a ByteBuf). */
    private static boolean fromLibrary(Class<?> c, Method m) {
        for (Class<?> up = c.getSuperclass(); up != null && up != Object.class; up = up.getSuperclass()) {
            if (Side.isGame(up.getName()) || up == Enum.class) continue;
            try {
                up.getMethod(m.getName(), m.getParameterTypes());
                return true;
            } catch (NoSuchMethodException e) {
                // the game's own
            }
        }
        return false;
    }

    /** The virtual machine lists them in another order in every run, and some calls leave their mark on a block. */
    private static <T> T[] sorted(T[] members) {
        Arrays.sort(members, Comparator.comparing(Object::toString));
        return members;
    }

    private static Field[] sorted(Field[] f) {
        Arrays.sort(f, Comparator.comparing(Field::getName));
        return f;
    }

    private String[] names(Class<?>[] types) {
        return Arrays.stream(types).map(original::nameOf).toArray(String[]::new);
    }

    private static String signature(String[] types) {
        return Arrays.stream(types).map(Expr::simple).collect(Collectors.joining(",", "(", ")"));
    }

    private void fail(String member, Outcome outcome, Throwable why) {
        Result r = new Result();
        r.outcome = outcome;
        r.note = why.toString();
        results.put(member, r);
    }

    private void constant(String owner, Field f) {
        String key = owner + "." + f.getName();
        Result r = new Result();
        try {
            f.setAccessible(true);
            Field o = ours.type(owner).getField(f.getName());
            o.setAccessible(true);
            render.opaque = false;
            String a = render.text(original, f.get(null)), b = render.text(ours, o.get(null));
            r.calls = r.answered = 1;
            r.opaque = render.opaque;
            if (!a.equals(b)) difference(key, r, "value", a, b);
        } catch (NoSuchFieldException e) {
            r.outcome = Outcome.ABSENT;
        } catch (Exception | LinkageError e) {
            r.outcome = Outcome.OURS_FAILED;
            r.note = e.toString();
        }
        finish(key, r);
    }

    private interface Lookup {
        Subject in(Side side) throws ReflectiveOperationException;
    }

    private void member(String key, String receiver, String[] parameters, Lookup lookup) {
        if (isLeftOut(key)) return;
        Subject theirs, own;
        try {
            theirs = lookup.in(original);
        } catch (ReflectiveOperationException | LinkageError e) {
            fail(key, Outcome.ORIGINAL_FAILED, e);
            return;
        }
        try {
            own = lookup.in(ours);
        } catch (ReflectiveOperationException e) {
            fail(key, Outcome.ABSENT, e);
            return;
        } catch (LinkageError e) {
            fail(key, Outcome.OURS_FAILED, e);
            return;
        }
        Result r = new Result();
        var work = runner.submit(() -> calls(key, receiver, parameters, theirs, own, r));
        try {
            work.get(SECONDS, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            work.cancel(true);
            r.outcome = Outcome.TIMEOUT;
            r.note = "no answer after " + SECONDS + " s";
        } catch (InterruptedException e) {
            throw new IllegalStateException(key, e);
        } catch (ExecutionException e) {
            // an input that could not be made: what was compared before it counts, and without that the member is not compared
            Throwable why = e.getCause();
            r.note = "an input could not be made: " + why;
            if (r.calls == 0 && r.outcome == Outcome.SAME) r.outcome = why instanceof LinkageError ? Outcome.ORIGINAL_FAILED : Outcome.NO_INPUT;
            System.out.println("INPUT FAILED " + key + ": " + why + (why.getStackTrace().length > 0 ? " at " + why.getStackTrace()[0] : ""));
        }
        if (System.getProperty("originalcheck.trace") != null) {
            System.err.println((Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory() >> 20) + " MB " + r.outcome + " " + key + " " + r.note);
        }
        if (r.calls == 0 && r.worldless > 0 && r.outcome == Outcome.SAME) r.outcome = Outcome.NEEDS_WORLD;
        finish(key, r);
    }

    private void calls(String key, String receiver, String[] parameters, Subject theirs, Subject own, Result r) {
        Random random = new Random(key.hashCode());
        inputs.member(key);
        int calls = parameters.length == 0 && receiver == null ? 1 : inputs.calls(receiver, CALLS);
        for (int i = 0; i < calls && !Thread.currentThread().isInterrupted(); i++) {
            inputs.worldly = false;
            Expr target = receiver == null ? null : inputs.receiver(receiver, random);
            Expr[] args = new Expr[parameters.length];
            boolean ok = receiver == null || target != null;
            // now and then the same value for all of them: nothing but zeros, or both corners in one place
            long same = random.nextInt(8) == 0 ? random.nextInt() : 0;
            for (int k = 0; k < args.length && ok; k++) {
                // equals(Object) and compareTo(Object) mean an object of the same kind
                boolean peer = receiver != null && parameters[k].equals("java.lang.Object") && args.length == 1 && random.nextInt(5) > 0 && key.contains(".equals(");
                if (parameters[k].equals(STATE) && target != null && inputs.registered.kind(receiver).endsWith(".Block") && inputs.registered.stateOf(target, random) != null) {
                    args[k] = inputs.registered.stateOf(target, random);
                    continue;
                }
                // a property the state has, and one of its values
                if (parameters[k].equals("net.minecraft.block.properties.IProperty") && STATE.equals(receiver)) {
                    args[k] = inputs.registered.property(target, random);
                    ok = args[k] != null;
                    continue;
                }
                if (parameters[k].equals("java.lang.Comparable") && k == 1 && STATE.equals(receiver)) {
                    args[k] = inputs.registered.value(args[0], random);
                    continue;
                }
                args[k] = peer && random.nextInt(3) == 0 ? target : inputs.make(peer ? receiver : parameters[k], same == 0 ? random : new Random(same));
                ok = args[k] != null;
            }
            if (!ok && i < calls - 1) continue; // some constructors take what cannot be made here
            if (!ok && r.calls > 0) return;
            if (!ok) {
                r.outcome = Outcome.NO_INPUT;
                r.note = "no input for " + (target == null && receiver != null ? receiver : String.join(", ", parameters));
                return;
            }
            render.opaque = false;
            Map<String, String> a = answer(original, theirs, target, args), b = answer(ours, own, target, args);
            if (a.containsKey("unusable")) {
                r.outcome = Outcome.ORIGINAL_FAILED;
                r.note = a.get("unusable");
                return;
            }
            if (b.containsKey("unusable")) {
                r.outcome = Outcome.OURS_FAILED;
                r.note = b.get("unusable");
                return;
            }
            // one of the two asks the missing world
            if (inputs.worldly && (a.containsKey("throws") || "NullPointerException".equals(b.get("throws")))) {
                r.worldless++;
                continue;
            }
            r.calls++;
            if (!a.containsKey("throws") && !a.containsKey("input")) r.answered++;
            r.opaque |= render.opaque;
            if (a.equals(b)) continue;
            String what = a.keySet().stream().filter(k -> !a.get(k).equals(b.get(k))).findFirst().orElseGet(() -> b.keySet().iterator().next());
            difference(key, r, (target == null ? "" : target.show()) + Expr.show(args) + " " + what, a.getOrDefault(what, "nothing"), b.getOrDefault(what, first(b)));
        }
    }

    private static String first(Map<String, String> answer) {
        var e = answer.entrySet().iterator().next();
        return e.getKey() + " " + e.getValue();
    }

    private Map<String, String> answer(Side side, Subject subject, Expr target, Expr[] args) {
        Map<String, String> out = new LinkedHashMap<>();
        Object t = null;
        Object[] a;
        try {
            if (target != null) t = target.in(side);
            a = Expr.values(side, args);
        } catch (LinkageError | OutOfMemoryError e) {
            out.put("unusable", e.toString());
            return out;
        } catch (Throwable e) {
            out.put("input", "cannot be made: " + e.getClass().getSimpleName());
            return out;
        }
        try {
            Object target0 = t;
            Object value = Expr.invoke(() -> subject.call(side, target0, a));
            out.put("returns", render.text(side, value));
        } catch (LinkageError | OutOfMemoryError e) {
            out.put("unusable", e.toString());
            return out;
        } catch (Throwable e) {
            // which of the "outside" exceptions depends on whether an array or a list lies below
            out.put("throws", e instanceof IndexOutOfBoundsException ? "IndexOutOfBoundsException" : Expr.simple(side.nameOf(e.getClass())));
        }
        // what the call did to its object and its arguments
        if (t != null) out.put("object after", render.text(side, t));
        for (int i = 0; i < a.length; i++) {
            if (a[i] != null && (a[i] instanceof Random || a[i].getClass().isArray() || side.isGameObject(a[i]))) out.put("argument " + (i + 1) + " after", render.text(side, a[i]));
        }
        return out;
    }

    private void difference(String key, Result r, String input, String theirs, String own) {
        r.different++;
        String line = input + ": original " + cut(theirs, own) + " | ours " + cut(own, theirs);
        Known k = known.get(key);
        if (k != null && k.only().matcher(line).find()) {
            if (k.most() < Integer.MAX_VALUE) r.expected.add(line);
            return;
        }
        r.unexplained++;
        if (r.examples.size() < Integer.getInteger("originalcheck.examples", 4)) r.examples.add(line.length() > 700 ? line.substring(0, 700) + "..." : line);
    }

    /** Long answers from shortly before the place where they part. */
    private static String cut(String s, String other) {
        if (s.length() < 160) return s;
        int i = 0;
        while (i < s.length() && i < other.length() && s.charAt(i) == other.charAt(i)) i++;
        int from = Math.max(0, i - 40);
        return (from > 0 ? "..." : "") + s.substring(from, Math.min(s.length(), from + 140)) + (from + 140 < s.length() ? "..." : "");
    }

    private void finish(String key, Result r) {
        Known k = known.get(key);
        // the inputs are the same in every run, so more differences than the line was written for are new ones
        if (k != null && r.unexplained == 0 && r.different > k.most()) {
            r.unexplained = r.different - k.most();
            r.examples.add(r.different + " calls differ, and the line in known.tsv is for " + k.most());
        }
        if (r.outcome == Outcome.SAME && r.different > 0) r.outcome = r.unexplained > 0 ? Outcome.DIFFERS : Outcome.KNOWN;
        results.put(key, r);
    }

    // ---- the report

    private int report(String version, PrintStream out, Path file, boolean whole) throws IOException {
        Map<Outcome, Long> count = results.values().stream().collect(Collectors.groupingBy(r -> r.outcome, TreeMap::new, Collectors.counting()));
        List<String> text = new ArrayList<>();
        List<String> stale = new ArrayList<>();
        if (whole) for (Known k : known.values()) {
            Result r = results.get(k.member());
            if (r == null || r.different == 0) stale.add(k.member() + (r == null ? " (not compared)" : " (" + r.outcome + ")"));
        }
        long compared = results.values().stream().filter(r -> r.calls > 0).count();
        long calls = results.values().stream().mapToLong(r -> r.calls).sum();
        for (var e : results.entrySet()) {
            Result r = e.getValue();
            if (r.outcome != Outcome.DIFFERS) continue;
            text.add("DIFFERS  " + e.getKey() + "  " + r.unexplained + " of " + r.calls + " calls");
            for (String x : r.examples) text.add("    " + x);
        }
        for (String s : stale) text.add("GONE     " + s + ": listed as a known difference, but there is none; delete its line");
        String summary = "original check " + version + ": " + compared + " members compared in " + calls + " calls, " + count.getOrDefault(Outcome.DIFFERS, 0L) + " differ, "
                + count.getOrDefault(Outcome.KNOWN, 0L) + " differ for a known reason, " + (stale.isEmpty() ? "" : stale.size() + " known differences are gone, ")
                + results.values().stream().filter(r -> r.calls > 0 && r.opaque).count() + " compared in part, " + results.values().stream().filter(r -> r.calls > 0 && r.answered == 0).count()
                + " only by their exceptions; not compared: " + count.getOrDefault(Outcome.ABSENT, 0L) + " missing in the shim, " + count.getOrDefault(Outcome.NO_INPUT, 0L) + " without inputs, "
                + count.getOrDefault(Outcome.ORIGINAL_FAILED, 0L) + " where the original does not run alone, " + count.getOrDefault(Outcome.OURS_FAILED, 0L) + " where ours does not, "
                + count.getOrDefault(Outcome.NEEDS_WORLD, 0L) + " that need a world, " + count.getOrDefault(Outcome.TIMEOUT, 0L) + " too slow"
                + (count.containsKey(Outcome.LEFT_OUT) ? ", " + count.get(Outcome.LEFT_OUT) + " left out on purpose" : "");
        for (String line : text) out.println(line);
        out.println(summary);
        List<String> full = new ArrayList<>(List.of(summary, ""));
        full.addAll(text);
        full.add("");
        for (var e : results.entrySet()) {
            Result r = e.getValue();
            Known k = known.get(e.getKey());
            full.add(r.outcome + "\t" + e.getKey() + "\t" + r.calls + " calls, " + r.answered + " answered" + (r.opaque ? ", compared in part" : "") + "\t" + (r.outcome == Outcome.KNOWN ? k.reason() : r.note));
        }
        for (var e : results.entrySet()) {
            Known k = known.get(e.getKey());
            if (k != null && e.getValue().different > k.most()) for (String x : e.getValue().expected) full.add("CALL\t" + e.getKey() + "\t" + x);
        }
        for (String m : render.missing) full.add("UNSEEN\t" + m + "\tshown by the original's objects, absent in ours");
        if (file.toAbsolutePath().getParent() != null) Files.createDirectories(file.toAbsolutePath().getParent());
        Files.write(file, full, StandardCharsets.UTF_8);
        if (compared == 0) {
            out.println("original check: NOT RUN (nothing could be compared)");
            return 3;
        }
        boolean ok = count.getOrDefault(Outcome.DIFFERS, 0L) == 0 && stale.isEmpty();
        String verdict = "original check " + version + ": " + (ok ? "ok" : "FAILED");
        // in a file as well: a member that was called can have closed what the program prints to
        Files.write(file.resolveSibling(file.getFileName() + ".verdict"), List.of(summary, verdict), StandardCharsets.UTF_8);
        out.println(verdict);
        return ok ? 0 : 1;
    }

    // ---- the control: a comparison that finds nothing here would find nothing anywhere

    public static final class ControlA {
        public static int half(int v) { return v >> 1; }

        public static int same(int v) { return v + 1; }
    }

    public static final class ControlB {
        public static int half(int v) { return v / 2; }

        public static int same(int v) { return 1 + v; }
    }

    private static boolean controlFindsTheDifference() {
        class Fixed extends Side {
            private final Class<?> type;

            Fixed(Class<?> type) {
                super("control", null, "");
                this.type = type;
            }

            @Override
            Class<?> type(String name) throws ClassNotFoundException {
                return name.equals("Control") ? type : super.type(name);
            }
        }
        OriginalCheck check = new OriginalCheck(new Fixed(ControlA.class), new Fixed(ControlB.class), Map.of());
        check.type("Control");
        return check.results.get("Control.half(int)").outcome == Outcome.DIFFERS && check.results.get("Control.same(int)").outcome == Outcome.SAME;
    }
}
