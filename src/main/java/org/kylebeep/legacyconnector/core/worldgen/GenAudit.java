package org.kylebeep.legacyconnector.core.worldgen;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.kylebeep.legacyconnector.core.degraded.Degraded;
import org.kylebeep.legacyconnector.core.degraded.Degraded.Category;
import org.kylebeep.legacyconnector.core.degraded.Ledgers;

/**
 * The world generation audit (ledger {@code worldgen}): while a legacy generator runs for a chunk ({@link #begin}/{@link #end}, one pair
 * per generator run), the legacy world shims report each write, tile entity and spawned entity through {@link #write}. The counts of one
 * run are kept in a per-thread array (an increment per call, no allocation) and added to the ledger once at the end, per generator class
 * and dimension and outcome. Writes outside a generator run are not counted.
 *
 * <p>The ledger then answers "did the generator run at all", "how many writes were applied, deferred past the region, or dropped and
 * why": a generator that ran with 0 applied writes, or with all of them dropped outside the region, is the defect.
 */
public final class GenAudit {
    /** The outcomes; the part before the first space of {@link #label} is the ledger heading it is filed under. */
    public enum Outcome {
        APPLIED("block applied", Category.GEN_WRITE),
        APPLIED_AIR("air applied", Category.GEN_WRITE),
        DEFERRED("block deferred until its chunk loads (past the region)", Category.GEN_WRITE),
        DROPPED_OUTSIDE_REGION("block dropped: outside the region", Category.GEN_WRITE),
        DROPPED_DEEP_BAND("block dropped: outside the deep pass band", Category.GEN_WRITE),
        DROPPED_ORE_SPLIT("block dropped: ore split between normal and deep pass", Category.GEN_WRITE),
        DROPPED_STRUCTURE_GUARD("block dropped: into a modern structure", Category.GEN_WRITE),
        DROPPED_BUILD_HEIGHT("block dropped: outside the build height", Category.GEN_WRITE),
        DROPPED_UNCHANGED("write refused: block already there or region refused it", Category.GEN_WRITE),
        TILE_ATTACHED("tile entity attached", Category.GEN_TILE),
        TILE_DEFERRED("tile entity deferred (stand-in past the region)", Category.GEN_TILE),
        TILE_LOST("tile entity lost (outside the world or region)", Category.GEN_TILE),
        ENTITY_SPAWNED("entity spawned during generation", Category.GEN_ENTITY),
        ENTITY_REJECTED("entity spawn refused during generation", Category.GEN_ENTITY);

        final String label;
        final Category category;

        Outcome(String label, Category category) {
            this.label = label;
            this.category = category;
        }
    }

    /** The counts of one generator run on one thread. */
    public static final class Run {
        final long[] n = new long[Outcome.values().length];
        final String owner;
        final String generator;
        final String dimension;
        final Run previous;

        Run(String owner, String generator, String dimension, Run previous) {
            this.owner = owner;
            this.generator = generator;
            this.dimension = dimension;
            this.previous = previous;
        }
    }

    private static final ThreadLocal<Run> CURRENT = new ThreadLocal<>();
    private static final Set<String> REGISTERED = ConcurrentHashMap.newKeySet();
    private static final Set<String> RAN = ConcurrentHashMap.newKeySet();
    private static volatile boolean hooked;

    private GenAudit() {}

    /** The dimension id of a level, for the audit's keys. */
    public static String dimensionOf(net.minecraft.world.level.LevelAccessor level) {
        try {
            if (level instanceof net.minecraft.world.level.Level l) return l.dimension().identifier().toString();
            if (level instanceof net.minecraft.server.level.WorldGenRegion r) return r.getLevel().dimension().identifier().toString();
            return "?";
        } catch (RuntimeException e) {
            return "?";
        }
    }

    /** Starts counting for a generator run on this thread; pass the result to {@link #end}. Never throws. */
    public static Run begin(String modId, Object generator, String dimension) {
        try {
            String cls = generator == null ? "?" : OwnedGenerator.classOf(generator).getName();
            String owner = modId != null ? modId : org.kylebeep.legacyconnector.core.degraded.DegradedOwners.ofInstance(generator);
            Run r = new Run(owner, cls, dimension == null ? "?" : dimension, CURRENT.get());
            CURRENT.set(r);
            RAN.add(owner + "|" + cls);
            return r;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Stops counting and adds the run to the ledger. */
    public static void end(Run r) {
        try {
            if (r == null) return;
            CURRENT.set(r.previous);
            String prefix = r.generator + " [" + r.dimension + "] ";
            Ledgers.count(Category.GEN_FEATURE, r.owner, prefix + "ran", 1);
            Outcome[] all = Outcome.values();
            for (int i = 0; i < all.length; i++) {
                if (r.n[i] > 0) Ledgers.count(all[i].category, r.owner, prefix + all[i].label, r.n[i]);
            }
        } catch (RuntimeException ignored) {
            // the audit never breaks generation
        }
    }

    /** One outcome in the current generator run (nothing when no generator runs on this thread). */
    public static void write(Outcome o) {
        Run r = CURRENT.get();
        if (r != null) r.n[o.ordinal()]++;
    }

    /** True while a legacy generator runs on this thread. */
    public static boolean active() {
        return CURRENT.get() != null;
    }

    /** A generator the layer registered as a feature (so the report can list those that never ran). */
    public static void registered(String modId, Object generator) {
        try {
            if (generator == null) return;
            String owner = modId == null ? Degraded.OTHER : modId;
            if (!REGISTERED.add(owner + "|" + OwnedGenerator.classOf(generator).getName())) return;
            Ledgers.count(Category.GEN_FEATURE, owner, OwnedGenerator.classOf(generator).getName() + " registered", 1);
            if (!hooked) {
                hooked = true;
                Degraded.addFlushHook(GenAudit::listNeverRan);
            }
        } catch (RuntimeException ignored) {
            // never breaks registration
        }
    }

    private static void listNeverRan() {
        for (String k : REGISTERED) {
            int bar = k.indexOf('|');
            Degraded.set(Category.GEN_FEATURE, k.substring(0, bar), k.substring(bar + 1) + " registered but NEVER RAN this session", RAN.contains(k) ? 0 : 1, () -> "");
        }
    }

    /** Forgets everything (tests). */
    static void reset() {
        REGISTERED.clear();
        RAN.clear();
        CURRENT.remove();
    }
}
