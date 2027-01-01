package org.kylebeep.legacyconnector.originalcheck.modern;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Runs the generated calls on one side and writes every answer: on the original's side the jar as generated, on ours the one the loader translated.
 *
 * <p>{@code Answers <original|ours> <version> <index.tsv> <answers out> <lacking getters in or -> <lacking getters out or -> [backwards] [part/of]}</p>
 */
public final class Answers {
    private static final int SECONDS = 5;

    /** Where and with which words a call threw: not compared, for the one who judges a difference. */
    private static final java.util.Queue<String> WHY = new java.util.concurrent.ConcurrentLinkedQueue<>();

    private Answers() {}

    public static void main(String[] args) throws Exception {
        var out = System.out;
        int code = 0;
        try {
            Start.side(args[0], args[1]);
            int n = run(args);
            out.println("answers of " + args[0] + ": " + n);
            if (n == 0) code = 8; // nothing asked is never ok
        } catch (Throwable e) {
            e.printStackTrace(out);
            code = 3;
        }
        out.flush();
        Runtime.getRuntime().halt(code);
    }

    private static int run(String[] args) throws Exception {
        List<String[]> index = new ArrayList<>();
        for (String line : Files.readAllLines(Path.of(args[2]))) index.add(line.split("\t", -1));
        Show show = new Show();
        if (!args[4].equals("-")) show.left.addAll(Files.readAllLines(Path.of(args[4])));
        for (String[] p : index) {
            if (p[0].equals("constant")) {
                try {
                    show.constant(p[2], handle(p[1], "get", MethodType.methodType(Object.class)).invoke());
                } catch (Throwable e) {
                    // it is a member of its own in the list and is asked there
                }
            } else if (p[0].equals("guard")) {
                try {
                    guard(handle(p[1], "get", MethodType.methodType(Object.class)).invoke());
                } catch (Throwable e) {
                    throw new IllegalStateException("cannot be guarded: " + p[2], e);
                }
            } else if (p[0].equals("enum")) {
                try {
                    Object[] all = (Object[]) handle(p[1], "get", MethodType.methodType(Object.class)).invoke();
                    String[] names = p[2].split(" ");
                    for (int i = 0; i < names.length; i++) show.constant(names[i], all[i]);
                } catch (Throwable e) {
                    // each is a member of its own in the list and is asked there
                }
            } else if (p[0].equals("kind")) {
                MethodHandle is = handle(p[1], "is", MethodType.methodType(boolean.class, Object.class));
                MethodHandle get = handle(p[1], "get", MethodType.methodType(Object.class, int.class, Object.class));
                show.kind(p[2], p[3].isEmpty() ? new String[0] : p[3].split(" "), new Show.View() {
                    @Override
                    public boolean is(Object o) throws Throwable {
                        return (boolean) is.invoke(o);
                    }

                    @Override
                    public Object get(int getter, Object o) throws Throwable {
                        return get.invoke(getter, o);
                    }
                });
            }
        }
        if (args[0].equals("ours")) GUARDS.add(Ours.emptyStackForgets());
        index.removeIf(p -> !p[0].equals("case"));
        if (args.length > 6 && args[6].equals("backwards")) Collections.reverse(index);
        List<String> out = new ArrayList<>();
        ExecutorService runner = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(null, r, "call", 4 << 20);
            t.setDaemon(true);
            return t;
        });
        int late = 0;
        for (String[] p : index) {
            var work = runner.submit(() -> answer(show, p));
            String text;
            try {
                text = work.get(SECONDS, TimeUnit.SECONDS);
            } catch (TimeoutException e) {
                work.cancel(true);
                text = "no answer in time";
                if (++late > 40) throw new IllegalStateException("too many calls without an end");
            } catch (ExecutionException e) {
                text = "failed: " + e.getCause();
            }
            GUARDS.forEach(Runnable::run);
            if (text.length() > 20000) text = text.substring(0, 20000) + "... " + text.hashCode();
            out.add(p[1] + "\t" + p[2] + "\t" + whole(text));
        }
        Collections.sort(out);
        Files.write(Path.of(args[3]), out, StandardCharsets.UTF_8);
        Files.write(Path.of(args[3] + ".why"), WHY.stream().sorted().toList(), StandardCharsets.UTF_8);
        if (!args[5].equals("-")) Files.write(Path.of(args[5]), show.lacking);
        return out.size();
    }

    private static final List<Runnable> GUARDS = new ArrayList<>();

    /** After every call its fields are again what they were at the start. */
    private static void guard(Object o) throws ReflectiveOperationException {
        if (o.getClass().getSimpleName().equals("PatchedDataComponentMap")) o.getClass().getMethod("copy").invoke(o); // from here on a change goes into a new map
        for (Class<?> c = o.getClass(); c != Object.class; c = c.getSuperclass()) {
            for (var f : c.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                f.setAccessible(true);
                Object was = f.get(o);
                if (was != null && was.getClass().getSimpleName().equals("PatchedDataComponentMap")) guard(was);
                GUARDS.add(() -> {
                    try {
                        if (f.getType().isPrimitive() || f.get(o) != was) f.set(o, was);
                    } catch (IllegalAccessException e) {
                        throw new IllegalStateException(e);
                    }
                });
            }
        }
    }

    /** The answer in one line that a file can hold: half a pair of characters (a text cut in the middle, a random one) is written as its number. */
    private static String whole(String text) {
        var line = new StringBuilder(text.length());
        text.codePoints().forEach(c -> {
            if (c >= Character.MIN_SURROGATE && c <= Character.MAX_SURROGATE) line.append("\\u").append(Integer.toHexString(c));
            else if (c == '\t' || c == '\n' || c == '\r') line.append(' ');
            else line.appendCodePoint(c);
        });
        return line.toString();
    }

    private static MethodHandle handle(String type, String name, MethodType shape) throws ReflectiveOperationException {
        return MethodHandles.publicLookup().findStatic(Class.forName(type, true, Thread.currentThread().getContextClassLoader()), name, shape);
    }

    /** What the call gives back, and the object it was made on where the call changed it. */
    private static String answer(Show show, String[] p) {
        String[] before = new String[1];
        Object[] made = {null, (java.util.function.Consumer<Object[]>) m -> before[0] = show.text(m[0])};
        try {
            Object answer = handle(p[1], "c" + p[2], MethodType.methodType(Object.class, Object[].class)).invoke(made);
            String text = p[3].equals("void") ? "done" : show.text(answer);
            if (made[0] == null) return text;
            String after = show.text(made[0]);
            return after.equals(before[0]) ? text : text + " on " + after;
        } catch (Throwable t) {
            WHY.add(p[1] + "\t" + p[2] + "\t" + whole(Show.why(t)));
            return Show.thrown(t) + (t instanceof LinkageError || t instanceof UnsupportedOperationException ? " " + t.getMessage() : "");
        }
    }
}
