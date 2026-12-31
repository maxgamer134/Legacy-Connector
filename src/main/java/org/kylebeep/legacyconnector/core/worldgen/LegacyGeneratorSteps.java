package org.kylebeep.legacyconnector.core.worldgen;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.kylebeep.legacyconnector.core.ServerWork;
import org.kylebeep.legacyconnector.core.problems.LegacyProblems;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The never-throw guard around the steps of chunk generation ({@code ChunkStatusTasksLegacyGuardMixin}): structure starts and references, biomes,
 * noise, surface, carvers, features and the first mobs. An exception that escapes a step leaves the chunk's future unfinished, and 1.21.1 then waits
 * for that chunk for ever: the server freezes on the teleport or the walk that needs it, with every worker idle. When a hosted legacy mod is to blame
 * ({@link #legacyMod}) the step ends with what it produced and the chunk goes on (logged with its stack the first time per generator and step, then
 * counted). An error of a mod's object can show none of the mod's code (a lambda built for another signature, a value the game trips over later): while
 * legacy mods are hosted such an unnamed one is passed over too, but only in the steps that add to a finished terrain ({@link #ADDING}). In the others
 * it stays as the game has it: a modern mod's fault there must not be saved as a half made chunk without anyone noticing.
 */
public final class LegacyGeneratorSteps {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/GeneratorGuard");
    private static final Map<String, AtomicLong> FAILURES = new ConcurrentHashMap<>();

    private LegacyGeneratorSteps() {}

    /** What the log says when nothing of the failure names a mod. */
    static final String UNNAMED = "(unnamed: no legacy mod's code in the stack)";

    /**
     * The hosted legacy mod a failure of {@code generator}'s step belongs to: the generator's own mod, else the mod whose code threw, else the mod
     * of a class the message names, else {@link #UNNAMED}; null when no legacy mod is hosted (the failure is not the layer's to catch).
     */
    static String legacyMod(Object generator, Throwable error) {
        if (LegacyFeatureGuard.isLegacy(generator)) return generator.getClass().getModule().getName();
        String mod = LegacyFeatureGuard.legacyModIn(error);
        if (mod != null) return mod;
        java.util.Set<String> hosted;
        try {
            hosted = org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.modIds();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
        if (hosted.isEmpty()) return null;
        mod = namedInMessage(error, LegacyGeneratorSteps::moduleOf, hosted::contains);
        return mod != null ? mod : UNNAMED;
    }

    /** A dotted class name, as the JVM's linkage messages spell one (a lambda's class is cut at its {@code $$Lambda}). */
    private static final Pattern CLASS_NAME = Pattern.compile("(?:[a-z_][\\w]*\\.)+[A-Z][\\w]*(?:\\$[\\w]+)*");

    /** The hosted mod of the first class the messages of {@code error} and its causes name, or null. */
    static String namedInMessage(Throwable error, Function<String, String> moduleOfClass, Predicate<String> hosted) {
        java.util.Set<Throwable> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (Throwable t = error; t != null && seen.add(t); t = t.getCause()) {
            if (t.getMessage() == null) continue;
            Matcher m = CLASS_NAME.matcher(t.getMessage());
            while (m.find()) {
                String name = m.group();
                int lambda = name.indexOf("$$");
                String mod = moduleOfClass.apply(lambda < 0 ? name : name.substring(0, lambda));
                if (mod != null && hosted.test(mod)) return mod;
            }
        }
        return null;
    }

    private static String moduleOf(String className) {
        try {
            return Class.forName(className, false, LegacyGeneratorSteps.class.getClassLoader()).getModule().getName();
        } catch (ClassNotFoundException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** The errors no step may swallow: the VM's own, except a recursion that ran out of stack (that one is over once it has unwound). */
    private static boolean fatal(Throwable error) {
        return error instanceof VirtualMachineError && !(error instanceof StackOverflowError);
    }

    /** The steps a chunk is whole without: what they leave out is a few features or animals. */
    private static final java.util.Set<String> ADDING = java.util.Set.of("applyBiomeDecoration", "spawnOriginalMobs");

    /** The mod to log when the step's failure is passed over; null when it is to escape. */
    static String contained(String step, String mod) {
        return UNNAMED.equals(mod) && !ADDING.contains(step) ? null : mod;
    }

    /** Runs a step that changes the chunk in place. It is the server's work ({@link ServerWork#step}), on whichever thread the generator is called. */
    public static void run(Object generator, String step, Runnable call) {
        run(generator, step, call, e -> contained(step, legacyMod(generator, e)));
    }

    static void run(Object generator, String step, Runnable call, Function<Throwable, String> mods) {
        try {
            ServerWork.step(() -> {
                call.run();
                return null;
            });
        } catch (RuntimeException | Error e) {
            if (fatal(e)) throw e;
            String mod = mods.apply(e);
            if (mod == null) throw e;
            failed(mod, generator, step, e);
        }
    }

    /** Runs a step that answers a future of the chunk: a throw, or a future that fails, ends with {@code chunk}. */
    public static <T> CompletableFuture<T> future(Object generator, String step, T chunk, Supplier<CompletableFuture<T>> call) {
        return future(generator, step, chunk, call, e -> contained(step, legacyMod(generator, e)));
    }

    static <T> CompletableFuture<T> future(Object generator, String step, T chunk, Supplier<CompletableFuture<T>> call, Function<Throwable, String> mods) {
        CompletableFuture<T> started;
        try {
            started = ServerWork.step(call);
        } catch (RuntimeException | Error e) {
            if (fatal(e)) throw e;
            String mod = mods.apply(e);
            if (mod == null) throw e;
            failed(mod, generator, step, e);
            return CompletableFuture.completedFuture(chunk);
        }
        if (started == null) return CompletableFuture.completedFuture(chunk);
        return started.handle((done, error) -> {
            if (error == null) return done;
            Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
            String mod = fatal(cause) ? null : mods.apply(cause);
            if (mod == null) throw error instanceof CompletionException c ? c : new CompletionException(cause);
            failed(mod, generator, step, cause);
            return chunk;
        });
    }

    private static void failed(String mod, Object generator, String step, Throwable error) {
        String type = generator == null ? "?" : generator.getClass().getName();
        long n = FAILURES.computeIfAbsent(type + " " + step, k -> new AtomicLong()).incrementAndGet();
        if (n == 1) {
            LOG.error("Legacy mod {}: the chunk step {} of generator {} threw; the chunk keeps what the step produced and generation goes on "
                    + "(logged once, counted after)", mod, step, type, error);
            try {
                LegacyProblems.record(LegacyProblems.Kind.RUNTIME_ERROR, mod, "chunk step " + step + " of " + type, String.valueOf(error));
            } catch (RuntimeException | LinkageError e) {
                // the report is best effort
            }
        } else if (Long.bitCount(n) == 1) {
            LOG.warn("Legacy mod {}: the chunk step {} of generator {} has thrown {} times ({})", mod, step, type, n, error);
        }
    }
}
