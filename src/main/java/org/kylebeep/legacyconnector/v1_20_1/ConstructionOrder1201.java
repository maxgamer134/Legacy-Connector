package org.kylebeep.legacyconnector.v1_20_1;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.neoforged.fml.loading.LoadingModList;
import net.neoforged.neoforgespi.language.IModInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Mods of a pack built for 1.16 to 1.19 that are constructed before a mod they require has finished its own constructor. FML constructs mods in parallel
 * and waits only for dependencies declared with an ordering; addon mods of those versions declared none and read their base mod's state from their static
 * initialisers (an addon's packet channel asks the base mod's instance for its version, which the base mod's constructor sets near its end). On Forge the
 * base mod's constructor won that race; translated, it is slower and lost it, and the addon failed to construct. Each generated entry
 * ({@code ModConstructors1201}) waits here, before it constructs its mod, for the translated mods it requires to finish theirs ({@link #constructed}),
 * at most {@link #TIMEOUT_MS} each. Not for a mod that starts only after the waiting one ({@link #withoutCycles}), one that is loaded as its native build
 * (it never reports here), nor for a dependency NeoForge already orders.
 */
public final class ConstructionOrder1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Forge1201");
    static final long TIMEOUT_MS = org.kylebeep.legacyconnector.core.flags.Flags.CONSTRUCTION_WAIT_MS.getInt(30_000);
    /** The name ending of the generated entry classes ({@code ModConstructors1201}). */
    private static final String ENTRY = "_LcModEntry";
    private static final Map<String, CompletableFuture<Void>> DONE = new ConcurrentHashMap<>();
    /** Answers per mod id, asked again for every edge of the graph by every waiting mod: the mod list and FML's order are fixed before the first mod is constructed. */
    private static final Map<String, Collection<String>> CANDIDATES = new ConcurrentHashMap<>();
    private static final Map<String, Collection<String>> STARTED_BEFORE = new ConcurrentHashMap<>();

    private ConstructionOrder1201() {
    }

    private static CompletableFuture<Void> future(String modId) {
        return DONE.computeIfAbsent(modId, k -> new CompletableFuture<>());
    }

    /** The mod's entry constructor has constructed it (or contained its failure) and registered its subscribers. */
    public static void constructed(String modId) {
        future(modId).complete(null);
    }

    /** Before a translated mod of 1.16 to 1.19 is constructed: wait for the translated mods it requires. */
    public static void awaitDependencies(String modId) {
        try {
            MainThreadInit1165.await(modId);
            if ("1.20.1".equals(Forge1201Runtime.sourceVersion(modId))) return;
            List<String> deps = requiredTranslatedDependencies(modId);
            if (!deps.isEmpty()) await(modId, deps, TIMEOUT_MS);
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("Could not order the construction of {}: {}", modId, e.toString());
        }
    }

    /** Waits for each of {@code deps} to be constructed, at most {@code timeoutMs} each; a dependency that never answers is logged and passed over. */
    static void await(String modId, Collection<String> deps, long timeoutMs) {
        for (String dep : deps) {
            CompletableFuture<Void> constructed = future(dep);
            if (constructed.isDone()) continue;
            try {
                if (!join(constructed, timeoutMs)) return;
            } catch (TimeoutException e) {
                LOG.warn("Mod {} is constructed without waiting for {}, which it requires: {} was not constructed within {} ms", modId, dep, dep, timeoutMs);
            }
        }
    }

    /** Waits on a loading worker, with another worker in its place meanwhile; false when the thread was interrupted. */
    static boolean join(CompletableFuture<Void> done, long timeoutMs) throws TimeoutException {
        ForkJoinPool pool = ForkJoinTask.getPool();
        boolean replaced = pool != null && changeWorkers(pool, 1);
        try {
            done.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (java.util.concurrent.ExecutionException e) {
            // never completed exceptionally
        } finally {
            if (replaced) changeWorkers(pool, -1);
        }
        return true;
    }

    /**
     * One worker more in FML's loading pool while one of its workers waits here, and one less afterwards. The pool's own answer to a blocked worker (a
     * managed block, which {@code CompletableFuture.get} is) only keeps one worker running, however many wait: in a large pack that one soon waited too,
     * nothing constructed the mods they waited for, and every wait ran into its time limit. False for a pool whose size is fixed (the common pool).
     */
    private static boolean changeWorkers(ForkJoinPool pool, int by) {
        try {
            synchronized (ConstructionOrder1201.class) {
                pool.setParallelism(pool.getParallelism() + by);
            }
            if (by > 0) pool.execute(() -> { });   // the pool looks at its size when a task arrives
            return true;
        } catch (RuntimeException fixedSize) {
            return false;
        }
    }

    /** The translated mods {@code modId} waits for: those it requires, unless FML or another wait lets them start only after it. */
    private static List<String> requiredTranslatedDependencies(String modId) {
        return withoutCycles(modId, id -> CANDIDATES.computeIfAbsent(id, ConstructionOrder1201::candidates),
                id -> STARTED_BEFORE.computeIfAbsent(id, ConstructionOrder1201::startedBefore));
    }

    /**
     * {@code candidates(modId)} without every mod that itself, however indirectly, starts after {@code modId}: through FML's order ({@code ordered}: an
     * addon that asks to be loaded {@code BEFORE} the mod it requires, as Forge did) or through another wait. Such a wait can only end at its time limit,
     * and everything ordered behind the two stands still with them.
     */
    static List<String> withoutCycles(String modId, java.util.function.Function<String, Collection<String>> candidates,
            java.util.function.Function<String, Collection<String>> ordered) {
        List<String> out = new ArrayList<>();
        for (String target : candidates.apply(modId)) {
            java.util.Set<String> seen = new java.util.HashSet<>(List.of(target));
            java.util.ArrayDeque<String> open = new java.util.ArrayDeque<>(seen);
            while (!open.isEmpty() && !seen.contains(modId)) {
                String next = open.poll();
                for (String before : ordered.apply(next)) if (seen.add(before)) open.add(before);
                for (String before : candidates.apply(next)) if (seen.add(before)) open.add(before);
            }
            if (!seen.contains(modId)) out.add(target);
        }
        return out;
    }

    /** The mods of 1.16 to 1.19's required dependencies that report their construction here, without those NeoForge orders already. */
    private static Collection<String> candidates(String modId) {
        List<String> out = new ArrayList<>();
        IModInfo info = info(modId);
        if (info == null || !Forge1201Runtime.modIds().contains(modId) || "1.20.1".equals(Forge1201Runtime.sourceVersion(modId))) return out;
        for (IModInfo.ModVersion dep : info.getDependencies()) {
            String target = dep.getModId();
            if (dep.getType() != IModInfo.DependencyType.REQUIRED || target.equals(modId)) continue;
            if (dep.getOrdering() == IModInfo.Ordering.AFTER || !Forge1201Runtime.modIds().contains(target)) continue;
            if (reports(info(target))) out.add(target);
        }
        return out;
    }

    /** Whether the loaded mod has the generated entry that says when it is constructed: the native build of a translated library, loaded in its place, has none. */
    private static boolean reports(IModInfo info) {
        if (info == null) return false;
        for (var a : info.getOwningFile().getFile().getScanResult().getAnnotations()) {
            if (a.annotationType().getClassName().equals("net.neoforged.fml.common.Mod") && a.clazz().getClassName().endsWith(ENTRY)
                    && info.getModId().equals(a.annotationData().get("value"))) return true;
        }
        return false;
    }

    /** The mods FML constructs before it starts {@code modId}. */
    private static Collection<String> startedBefore(String modId) {
        List<String> out = new ArrayList<>();
        IModInfo info = info(modId);
        if (info != null) for (IModInfo before : LoadingModList.get().getDependencies(info)) out.add(before.getModId());
        return out;
    }

    private static IModInfo info(String modId) {
        return Infos.BY_ID.get(modId);
    }

    /** The loaded mods by id, made at the first question. */
    private static final class Infos {
        static final Map<String, IModInfo> BY_ID = byId();

        private static Map<String, IModInfo> byId() {
            Map<String, IModInfo> out = new java.util.HashMap<>();
            for (IModInfo m : LoadingModList.get().getMods()) out.putIfAbsent(m.getModId(), m);
            return out;
        }
    }

    /** Tests: forgets every mod's state. */
    static void reset() {
        DONE.clear();
    }
}
