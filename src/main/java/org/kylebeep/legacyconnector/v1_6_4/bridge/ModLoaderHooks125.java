package org.kylebeep.legacyconnector.v1_6_4.bridge;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Predicate;

/**
 * The pure rules of ModLoader 1.2.5's tick hooks and chunk population, free of game types so they can be unit-tested.
 *
 * <p>{@code ModLoader.onTick} kept two ordered maps (mod to {@code useClock}) for {@code setInGameHook} / {@code setInGUIHook}. Per game render tick it
 * read the world time as the clock; a hook ran when the clock had moved since the last tick or when it was registered without {@code useClock}; a hook
 * whose callback returned false was removed (so a mod that never overrides {@code onTickInGame} ran once). {@code populateChunk} seeded one random
 * from the world seed and the chunk position and handed it to each mod's {@code generateSurface}/{@code generateNether}.
 */
public final class ModLoaderHooks125 {
    private ModLoaderHooks125() {}

    /** One ordered hook list (mod to useClock). */
    public static final class Hooks<M> {
        private static final System.Logger LOG = System.getLogger("LegacyConnector/ModLoader");
        private final Map<M, Boolean> hooks = new LinkedHashMap<>();
        private final java.util.Set<Class<?>> failed = java.util.concurrent.ConcurrentHashMap.newKeySet();

        /** Registers (or re-registers with the new flag, keeping the position) a hook. */
        public synchronized void add(M mod, boolean useClock) {
            hooks.put(mod, useClock);
        }

        public synchronized void remove(M mod) {
            hooks.remove(mod);
        }

        public synchronized boolean contains(M mod) {
            return hooks.containsKey(mod);
        }

        public synchronized int size() {
            return hooks.size();
        }

        public synchronized boolean isEmpty() {
            return hooks.isEmpty();
        }

        /**
         * One hook: a failure is that mod's alone (logged once per hook list), the other mods' hooks still run. The hook stays, unless a class it uses can
         * never be initialized: then every tick would throw the same.
         */
        private boolean call(M mod, Predicate<M> call) {
            try {
                return call.test(mod);
            } catch (RuntimeException | LinkageError e) {
                String broken = org.kylebeep.legacyconnector.core.event.DeadClass.of(e);
                if (broken != null) {
                    remove(mod);
                    LOG.log(System.Logger.Level.ERROR, "The ModLoader tick hook of " + mod.getClass().getName() + " is not called any more: the class " + broken
                            + " cannot be initialized (first cause: " + org.kylebeep.legacyconnector.core.event.DeadClass.reason(e) + ")", e);
                } else if (failed.add(mod.getClass())) {
                    LOG.log(System.Logger.Level.WARNING, "The ModLoader tick hook of " + mod.getClass().getName() + " failed (logged once)", e);
                }
                return true;
            }
        }

        /** Calls each hook {@code filter} takes once and drops the ones that answer false (FML's world-load tick, {@code ClientWorldLoadTick164}). */
        public void runEach(Predicate<M> filter, Predicate<M> call) {
            List<M> snapshot;
            synchronized (this) {
                if (hooks.isEmpty()) return;
                snapshot = new ArrayList<>(hooks.keySet());
            }
            for (M mod : snapshot) if (filter.test(mod) && !call(mod, call)) remove(mod);
        }

        /**
         * One server tick: every hook, each in its mod's turn (not while the mod generates a chunk on a worker), and drops the ones whose callback
         * answered false. A hook may run on a later tick.
         */
        public void runInTurns(Predicate<M> call) {
            List<M> snapshot;
            synchronized (this) {
                if (hooks.isEmpty()) return;
                snapshot = new ArrayList<>(hooks.keySet());
            }
            boolean exact = Mc125Host.active();
            for (M mod : snapshot) {
                org.kylebeep.legacyconnector.core.LegacyTickTurns.run(mod.getClass(), () -> {
                    if (contains(mod) && !call(mod, call) && exact) remove(mod);
                });
            }
        }

        /**
         * One tick: calls the hooks that are due and drops the ones whose callback answered false.
         *
         * @param clockChanged the world time differs from the one of the last tick (always true for a server tick)
         * @param call the mod's {@code onTickInGame}/{@code onTickInGUI}; true keeps the hook
         */
        public void run(boolean clockChanged, Predicate<M> call) {
            run(m -> true, m -> clockChanged, call);
        }

        /**
         * One frame of the client, for ModLoader's own hooks and FML's (1.3 to 1.6.4, {@code BaseModTicker}): both called a hook that uses the clock only
         * once per tick and any other in every frame, and dropped one that answered false. They differ in what a tick is and in what they ask for.
         *
         * @param asked whether this frame has what the mod's hook needs; otherwise it is not called and stays
         * @param ticked whether there was a tick for a hook that uses the clock since the last frame
         */
        public void run(Predicate<M> asked, Predicate<M> ticked, Predicate<M> call) {
            List<Map.Entry<M, Boolean>> snapshot;
            synchronized (this) {
                if (hooks.isEmpty()) return;
                snapshot = new ArrayList<>(hooks.entrySet());
            }
            for (Map.Entry<M, Boolean> e : snapshot) {
                if (!asked.test(e.getKey()) || e.getValue() && !ticked.test(e.getKey())) continue;
                if (!call(e.getKey(), call)) remove(e.getKey());
            }
        }
    }

    /** The random ModLoader's {@code populateChunk} gave the mods of a chunk: seeded from the world seed and the chunk position. */
    public static Random chunkRandom(long worldSeed, int chunkX, int chunkZ) {
        Random random = new Random(worldSeed);
        long a = random.nextLong() / 2L * 2L + 1L;
        long b = random.nextLong() / 2L * 2L + 1L;
        random.setSeed((long) chunkX * a + (long) chunkZ * b ^ worldSeed);
        return random;
    }
}
