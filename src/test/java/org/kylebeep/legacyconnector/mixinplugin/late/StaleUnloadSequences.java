package org.kylebeep.legacyconnector.mixinplugin.late;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;

/**
 * Every order in which one chunk can be wanted, let go, held by world generation, given back, written and unloaded, up to a number of steps, played on the game's
 * own {@link ChunkMap}; after each the server stops as {@code MinecraftServer.stopServer} does. The chunk has to leave the map exactly once, and through the
 * {@code pendingUnloads.remove(pos, holder)} that stands in front of the save.
 */
final class StaleUnloadSequences {
    private static final long POS = 42;
    private static final int LOADED = 33, AWAY = 46, ROUNDS = 50, STEPS = 7;

    private final Method process = method("processUnloads", BooleanSupplier.class), saveAll = method("saveAllChunks", boolean.class),
            schedule = method("updateChunkScheduling", long.class, int.class, ChunkHolder.class, int.class);
    private final Unloads pending = new Unloads();
    private final Field saveSync;
    private final ChunkMap map;
    private final ChunkHolder holder;
    private final Long2ObjectLinkedOpenHashMap<ChunkHolder> updating;
    private int claims;
    private CompletableFuture<Object> writing;

    /** Counts the removes an unload order makes with success: the save is the next thing the order does. */
    private static final class Unloads extends Long2ObjectLinkedOpenHashMap<ChunkHolder> {
        int saved;

        @Override
        public boolean remove(long key, Object value) {
            boolean removed = super.remove(key, value);
            if (removed) this.saved++;
            return removed;
        }
    }

    @SuppressWarnings("unchecked")
    private StaleUnloadSequences() throws Exception {
        this.map = StaleUnloadRun.map(false, false, 0);
        ((Queue<?>) StaleUnloadRun.get(this.map, "unloadQueue")).clear();
        StaleUnloadRun.set(ChunkMap.class, this.map, "pendingUnloads", this.pending);
        this.holder = new ChunkHolder(ChunkPos.unpack(POS), LOADED, LevelHeightAccessor.create(0, 16), null, null, null);
        this.updating = (Long2ObjectLinkedOpenHashMap<ChunkHolder>) StaleUnloadRun.get(this.map, "updatingChunkMap");
        this.updating.put(POS, this.holder);
        this.saveSync = ChunkHolder.class.getDeclaredField("saveSync");
        this.saveSync.setAccessible(true);
    }

    /** @param flushes whether {@code /save-all flush} is one of the steps (the game alone hangs in it) */
    static String run(int length, boolean flushes) throws Exception {
        int played = 0, stuck = 0, lost = 0, twice = 0, count = (int) Math.pow(STEPS, length);
        for (int n = 0; n < count; n++) {
            var one = new StaleUnloadSequences();
            boolean possible = true;
            for (int i = 0, rest = n; i < length && possible; i++, rest /= STEPS) possible = one.step(rest % STEPS, flushes);
            if (!possible) continue; // the same as a shorter one or one that cannot happen
            played++;
            boolean ended = one.stop();
            if (!ended) stuck++;
            if (one.pending.saved > 1) twice++;
            if (ended && one.pending.saved != 1) lost++;
        }
        return "played " + (played > 1000) + " stuck " + (stuck > 0) + " lost " + lost + " twice " + twice;
    }

    /** Whether the step can happen now. */
    private boolean step(int step, boolean flushes) throws Exception {
        boolean known = this.updating.containsKey(POS) || this.pending.containsKey(POS);
        switch (step) {
            case 0 -> { // wanted; a chunk that is gone would be a new holder
                if (!known || level() <= LOADED && this.updating.containsKey(POS)) return false;
                level(LOADED);
            }
            case 1 -> { // let go
                if (!this.updating.containsKey(POS) || level() > LOADED) return false;
                level(AWAY);
            }
            case 2 -> { // a generation task takes it
                if (!this.updating.containsKey(POS) || this.claims > 0) return false;
                this.map.acquireGeneration(POS);
                this.claims++;
            }
            case 3 -> {
                if (this.claims == 0) return false;
                release();
            }
            case 4 -> { // a step of world generation that a save has to wait for, begun or done
                if (this.writing == null) this.saveSync.set(this.holder, this.writing = new CompletableFuture<>());
                else written();
            }
            case 5 -> tick();
            default -> {
                if (!flushes) return false;
                try {
                    this.saveAll.invoke(this.map, true);
                } catch (InvocationTargetException e) {
                    if (!(e.getCause() instanceof NullPointerException)) throw e; // the storage worker this map does not have, asked for after the queue
                }
            }
        }
        return true;
    }

    private void tick() throws Exception {
        int[] asked = {0};
        this.process.invoke(this.map, (BooleanSupplier) () -> ++asked[0] <= ROUNDS);
        this.outOfTime = asked[0] > ROUNDS;
    }

    private boolean outOfTime;

    /** The loop of {@code stopServer}: nothing is wanted, the map ticks with time without end, then the tasks get their turn. False if a tick never ends. */
    private boolean stop() throws Exception {
        StaleUnloadRun.set(MinecraftServer.class, ((ServerLevel) StaleUnloadRun.get(this.map, "level")).getServer(), "stopped", true);
        for (int round = 0; round < 10; round++) {
            if (this.updating.isEmpty() && this.pending.isEmpty() && ((Collection<?>) StaleUnloadRun.get(this.map, "toDrop")).isEmpty()
                    && ((Queue<?>) StaleUnloadRun.get(this.map, "unloadQueue")).isEmpty()) return true;
            if (this.updating.containsKey(POS) && level() <= LOADED) level(AWAY);
            tick();
            if (this.outOfTime) return false;
            if (this.claims > 0) release();
            else if (this.writing != null) written();
        }
        return false;
    }

    private int level() {
        return this.updating.containsKey(POS) ? this.holder.getTicketLevel() : AWAY;
    }

    /** As {@code DistanceManager.ChunkTicketTracker.setLevel} does. */
    private void level(int level) throws Exception {
        ChunkHolder known = this.updating.get(POS);
        this.schedule.invoke(this.map, POS, level, known, known == null ? AWAY : known.getTicketLevel());
    }

    private void release() {
        this.map.releaseGeneration(this.holder);
        this.claims--;
    }

    private void written() {
        var done = this.writing;
        this.writing = null;
        done.complete(null);
    }

    private static Method method(String name, Class<?>... types) {
        try {
            Method m = ChunkMap.class.getDeclaredMethod(name, types);
            m.setAccessible(true);
            return m;
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
    }
}
