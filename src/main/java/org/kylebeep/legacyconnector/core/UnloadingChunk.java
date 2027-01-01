package org.kylebeep.legacyconnector.core;

import com.mojang.logging.LogUtils;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import org.kylebeep.legacyconnector.core.degraded.DegradedOwners;

/**
 * The chunk the server is writing for its unload right now, for the hosted tile entity that is being written with it. Up to 1.12.2 a chunk was saved while it
 * was still one of the loaded ones; now it leaves them first. A tile entity that looks at its other half in its {@code writeToNBT} (a two block high display
 * stand) made the server read the same chunk from its file again, as it was before this save, and wait for that. It gets the chunk that is still there.
 *
 * <p>What it changes there is not lost: a chunk that was changed after its blocks were written is written once more before anything reaches the file or a
 * mod's saving event. Nobody else gets this answer, on no other thread, and not once the data is written: then the game loads the chunk as always.
 *
 * <p>The same for a handler of a 1.7.10 or 1.12.2 mod in the unload event, which comes before the write, and in the saving event, which comes after it
 * ({@link #during}, setting {@code legacy.unloadEventChunk}). A block it set there made the server read the chunk from its file as well, and that older copy,
 * with the mod's change in it, was later written over the good one. What it changes in the unload event is written with the chunk. What it changes in the
 * world in the saving event is not saved, as in those games: they had made the data by then too, and dropped the chunk. The log says so once for each mod;
 * what the mod puts into the event's data is saved.
 */
public final class UnloadingChunk {
    /** Writes a chunk gets when its own tile entities change it each time. */
    private static final int WRITES = 3;

    /** What the write has to know of a chunk. */
    public interface Marks {
        boolean unsaved();

        void unsaved(boolean unsaved);

        /** A copy of which tile entity is where. */
        Object tiles();
    }

    private static volatile Thread writer;
    private static Object level;
    private static long pos;
    private static Object chunk;
    private static boolean asking;
    private static boolean answered;
    /** A mod's handler of one of the two events has its turn; {@link #LATE}: the data is made already. */
    private static int event;
    private static final int EARLY = 1, LATE = 2;
    private static final Set<String> TOLD = ConcurrentHashMap.newKeySet();

    private UnloadingChunk() {}

    /** The data of a chunk that is unloaded, with everything its hosted tile entities did to it meanwhile. */
    public static <T> T write(Object ofLevel, long at, Object unloading, Marks marks, Supplier<T> data) {
        return within(ofLevel, at, unloading, 0, () -> {
            for (int i = 1; ; i++) {
                answered = false;
                Object before = marks.tiles();
                T written = data.get();
                if (!answered || i == WRITES || !marks.unsaved() && before.equals(marks.tiles())) return written;
                marks.unsaved(false);
            }
        }, data);
    }

    /**
     * Hands the unload event, or the saving event of an unloaded chunk ({@code saved}), to the mods of 1.7.10 or 1.12.2. The saving event of a chunk that
     * stays, and any event on another thread, is posted as it is.
     */
    public static void during(LevelAccessor access, ChunkAccess chunk, boolean saved, Runnable post) {
        if (!(access instanceof ServerLevel level) || !(chunk instanceof LevelChunk going) || going.loaded || !level.getServer().isSameThread() || !LegacyConfig.unloadEventChunk()) {
            post.run();
            return;
        }
        during(level, going.getPos().toLong(), going, saved, post);
    }

    /**
     * Tells the tile entities of an unloaded chunk that they go, after its data was made. Up to 1.12.2 the chunk was still one of the loaded ones then: a
     * hosted tile entity ({@link #leaving}) that looks at its neighbours finds it. Without that the server loaded it again for the question, which unloaded
     * it again, and so on.
     */
    public static void tiles(ServerLevel level, LevelChunk going, Runnable tell) {
        if (going.loaded || !level.getServer().isSameThread() || !LegacyConfig.unloadEventChunk()) tell.run();
        else tiles(level, going.getPos().toLong(), going, tell);
    }

    static void tiles(Object ofLevel, long at, Object unloading, Runnable tell) {
        Supplier<Void> run = () -> {
            tell.run();
            return null;
        };
        within(ofLevel, at, unloading, LATE, () -> asking(false, run), run);
    }

    /** A hosted tile entity's own unload callback. */
    public static void leaving(Runnable callback) {
        if (!writing()) {
            callback.run();
            return;
        }
        asking(true, () -> {
            callback.run();
            return null;
        });
    }

    static void during(Object ofLevel, long at, Object unloading, boolean saved, Runnable post) {
        Supplier<Void> run = () -> {
            post.run();
            return null;
        };
        within(ofLevel, at, unloading, saved ? LATE : EARLY, run, run);
    }

    /** Runs {@code what} with this chunk as the one that goes, or {@code busy} while another thread has one. */
    private static <T> T within(Object ofLevel, long at, Object unloading, int inEvent, Supplier<T> what, Supplier<T> busy) {
        Thread oldWriter = writer;
        if (oldWriter != null && oldWriter != Thread.currentThread()) return busy.get();
        Object oldLevel = level, oldChunk = chunk;
        long oldPos = pos;
        boolean oldAsking = asking, oldAnswered = answered;
        int oldEvent = event;
        level = ofLevel;
        pos = at;
        chunk = unloading;
        asking = inEvent != 0;
        event = inEvent;
        writer = Thread.currentThread();
        try {
            return what.get();
        } finally {
            level = oldLevel;
            pos = oldPos;
            chunk = oldChunk;
            asking = oldAsking;
            answered = oldAnswered;
            event = oldEvent;
            writer = oldWriter;
        }
    }

    /** Whether a mod's handler of one of the two events is running: blocks it sets tell no neighbours, whose chunks may be gone or go next. */
    public static boolean inEvent() {
        return writing() && asking && event != 0;
    }

    /** Before a legacy mod sets a block: one set in the chunk whose data is made already is lost, and the log names the mod once. */
    static void wrote(LevelAccessor ofLevel, BlockPos at) {
        if (!inEvent() || event != LATE || level != ofLevel || pos != ChunkPos.asLong(at)) return;
        String mod = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(frames -> frames.map(f -> DegradedOwners.ofMod(f.getDeclaringClass()))
                .filter(m -> m != null).findFirst().orElse("A legacy mod"));
        if (TOLD.add(mod)) {
            LogUtils.getLogger().warn("{} changed a block at {} in the saving event of a chunk that is being unloaded. As in its own game the change is not saved, "
                    + "because the chunk's data was made before the event (told once for each mod)", mod, at.toShortString());
        }
    }

    /** Whether this thread is writing a chunk that is unloaded: all that is asked in a running game. */
    public static boolean writing() {
        return writer != null && writer == Thread.currentThread();
    }

    /** Runs the write of one tile entity, or a wait of the server in which others get their turn ({@code hosted} false). */
    public static <T> T asking(boolean hosted, Supplier<T> what) {
        boolean old = asking;
        asking = hosted;
        try {
            return what.get();
        } finally {
            asking = old;
        }
    }

    /** The chunk at that place when a hosted tile entity asks for the one it is written with, else null. */
    public static Object at(Object ofLevel, long at) {
        if (!writing() || !asking || pos != at || level != ofLevel) return null;
        answered = true;
        return chunk;
    }
}
