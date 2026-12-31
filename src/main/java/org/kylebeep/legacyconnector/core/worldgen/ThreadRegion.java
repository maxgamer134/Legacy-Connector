package org.kylebeep.legacyconnector.core.worldgen;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import org.kylebeep.legacyconnector.core.LevelReleases;
import org.kylebeep.legacyconnector.core.WorldStateReset;

/**
 * The generation region each thread works in, with its legacy view: the view holds the region weakly ({@link RegionRef}), so the thread has to hold it. A worker
 * keeps its last region until it generates again. Workers outlive a world (C2ME's are one pool for the whole game), and a region leads to its level and the whole
 * server, so after leaving a singleplayer world all of it stayed in memory. A thread's own variable cannot be cleared from outside; here every thread has a
 * place that can be emptied, and all that belong to a server are emptied once it has stopped. Not earlier: a worker that still generates while a level unloads needs
 * its region.
 */
public final class ThreadRegion<W> {
    private record Held(LevelAccessor region, Object view) {}

    /** The places of the threads that live. */
    private static final Set<AtomicReference<Held>> PLACES = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private static volatile long generation;

    static {
        LevelReleases.onServerStopped(ThreadRegion::release);
        WorldStateReset.onServerStopped(() -> {
            if (!LevelReleases.enabled()) release(null);
        });
    }

    private final ThreadLocal<AtomicReference<Held>> place = ThreadLocal.withInitial(() -> {
        var own = new AtomicReference<Held>();
        PLACES.add(own);
        return own;
    });

    /** This thread's view of the region, made when it works in another one. */
    @SuppressWarnings("unchecked")
    public W view(LevelAccessor region, Function<LevelAccessor, W> make) {
        long started = generation;
        var own = place.get();
        Held held = own.get();
        if (held != null && held.region == region) return (W) held.view;
        W view = make.apply(region);
        // Only this worker reads its slot. Recheck after publishing so a stop that scanned
        // the slot during construction cannot leave the finished view on an idle worker.
        Held made = new Held(region, view);
        own.set(made);
        if (started != generation || region instanceof WorldGenLevel gen && gen.getLevel() != null
                && LevelReleases.isDead(gen.getLevel().getServer())) own.compareAndSet(made, null);
        return view;
    }

    /** The region this thread's view stands for, or null. */
    public LevelAccessor region() {
        Held held = place.get().get();
        return held == null ? null : held.region;
    }

    /** Lets this thread's region go. */
    public void remove() {
        place.get().set(null);
    }

    /** Lets every thread's region of a stopped server go. */
    static void release(MinecraftServer server) {
        synchronized (PLACES) {
            generation++;
            for (var place : PLACES) {
                Held held = place.get();
                if (held == null) continue;
                if (server == null || !(held.region instanceof WorldGenLevel region) || region.getLevel() == null
                        || region.getLevel().getServer() == server) place.compareAndSet(held, null);
            }
        }
    }
}
