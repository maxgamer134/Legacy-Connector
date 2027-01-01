package org.kylebeep.legacyconnector.core;

import com.mojang.logging.LogUtils;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import org.kylebeep.legacyconnector.core.degraded.DegradedOwners;
import org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites;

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
    /** The chunk's tile entities are told that it goes; no event. */
    private static final int TILES = 3;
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
     * stays, and any event on another thread, is posted as it is. A world that is closed has no unload event, as in those games: they wrote its chunks and
     * dropped it. A mod that forgets a chunk's data at the event had nothing left to give to the saving event.
     */
    public static void during(LevelAccessor access, ChunkAccess chunk, boolean saved, Runnable post) {
        if (!saved && access instanceof net.minecraft.world.level.Level closed && Servers.closing(closed)) return;
        if (!(access instanceof ServerLevel level) || !(chunk instanceof LevelChunk going) || going.loaded || !level.getServer().isSameThread() || !LegacyConfig.unloadEventChunk()) {
            post.run();
            return;
        }
        during(level, going.getPos().toLong(), going, saved, post);
    }

    /**
     * Tells the tile entities of an unloaded chunk that they go, after its data was made. A hosted tile entity ({@link #leaving}) that looks at its own
     * place or its neighbours finds the chunk that goes. In 1.7.10 and 1.12.2 the chunk had left by then and was loaded again for the question; here it
     * would be unloaded again at once, ask again, and so on. A block it sets is kept ({@link #keeps}).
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
        within(ofLevel, at, unloading, TILES, () -> asking(false, run), run);
    }

    /** A hosted tile entity's own unload callback. */
    public static void leaving(Runnable callback) {
        if (!writing()) {
            callback.run();
            return;
        }
        asking(true, () -> {
            try {
                callback.run();
            } finally {
                keepTiles();
            }
            return null;
        });
    }

    /** Where the running callback put a tile entity on a block that is kept; null without any. */
    private static java.util.List<BlockPos> tilesSet;
    /** The blocks the going chunk was saved with, where its tile entities set others ({@link #keeps}); null without any. */
    private static java.util.Map<BlockPos, BlockState> replaced;

    /**
     * After a legacy mod put a tile entity into the world: one on a block of this chunk that waits for the next load ({@link #keeps}) waits with it. The mod
     * swapped the block under its machine (a furnace that goes out), and up to 1.12.2 the machine went on with what it held.
     */
    public static void tileSet(LevelAccessor ofLevel, BlockPos at) {
        if (!leavingTile() || level != ofLevel || pos != ChunkPos.asLong(at) || !(ofLevel instanceof ServerLevel server) || !DeferredGenWrites.waits(server, at)) return;
        if (tilesSet == null) tilesSet = new java.util.ArrayList<>(1);
        tilesSet.add(at.immutable());
    }

    /** Once the callback is done: what it changed after it put the tile entity back counts too. */
    private static void keepTiles() {
        var set = tilesSet;
        tilesSet = null;
        if (set == null || !(level instanceof ServerLevel server) || !(chunk instanceof LevelChunk going)) return;
        for (BlockPos at : set) {
            var tile = going.getBlockEntity(at);
            BlockState from = replaced == null ? null : replaced.get(at);
            if (tile != null && from != null) DeferredGenWrites.tileWhenLoadedAgain(server, at, from, tile.saveCustomOnly(server.registryAccess()));
        }
    }

    /** The position whose block gives way to one that takes over its tile entity, null while none does. Only the server thread changes it. */
    private static BlockPos swapped;

    /** Places a kept block whose tile entity goes on: the block that was there breaks without giving up what the tile entity holds. */
    public static boolean swapping(BlockPos at, java.util.function.BooleanSupplier place) {
        BlockPos old = swapped;
        swapped = at;
        try {
            return place.getAsBoolean();
        } finally {
            swapped = old;
        }
    }

    /**
     * Whether the block that goes at {@code at} keeps quiet: the mod swapped it with its own switch against dropping the contents on, which is off again when
     * the write is done.
     */
    public static boolean swaps(net.minecraft.world.level.Level ofLevel, BlockPos at) {
        return swapped != null && ofLevel instanceof ServerLevel server && server.getServer().isSameThread() && swapped.equals(at);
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
        var oldReplaced = replaced;
        replaced = null;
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
            replaced = oldReplaced;
            writer = oldWriter;
        }
    }

    /** Whether a mod's handler of one of the two events is running: blocks it sets tell no neighbours, whose chunks may be gone or go next. */
    public static boolean inEvent() {
        return writing() && asking && (event == EARLY || event == LATE);
    }

    /** Whether a hosted tile entity is being told that its chunk goes. */
    public static boolean leavingTile() {
        return writing() && asking && event == TILES;
    }

    /**
     * Keeps a block that a hosted tile entity sets in its own chunk while it is told that the chunk goes. The chunk's data is made already; up to 1.12.2 the
     * chunk was loaded again for the write, which kept it. Here the block waits for the next load of the chunk, over a save too, so nothing is loaded now.
     * What stands there meanwhile reads as written; the block that was there hears of it when the write is done. False when the write is no such one, or changes
     * nothing.
     */
    public static boolean keeps(LevelAccessor ofLevel, BlockPos at, BlockState state, int flags) {
        if (!leavingTile() || level != ofLevel || pos != ChunkPos.asLong(at) || !(ofLevel instanceof ServerLevel server) || !(chunk instanceof LevelChunk going)
                || server.isOutsideBuildHeight(at)) return false;
        if (going.getBlockState(at) == state) {
            // 1.12.2's furnace writes the same state twice: its onBlockAdded had turned it after the first write
            if (!DeferredGenWrites.waits(server, at)) return false;
            DeferredGenWrites.metadataWhenLoadedAgain(server, at, state);
            return true;
        }
        if (replaced == null) replaced = new java.util.HashMap<>(2);
        replaced.putIfAbsent(at.immutable(), going.getBlockState(at));
        going.getSection(going.getSectionIndex(at.getY())).setBlockState(at.getX() & 15, at.getY() & 15, at.getZ() & 15, state);
        DeferredGenWrites.whenLoadedAgain(server, at, state);
        if ((flags & Block.UPDATE_NEIGHBORS) != 0) tellLater(server, at, state);
        return true;
    }

    /**
     * The same for a metadata write of 1.7.10 to a block that waits already ({@link #keeps}). The old game had run the block's {@code onBlockAdded} at the
     * write of the block, where it took a direction of its own, and the metadata counted after it; here it runs when the block is placed, and the metadata
     * counts again after it. False when no block waits there: then it is a write like any other.
     */
    public static boolean keepsMetadata(LevelAccessor ofLevel, BlockPos at, BlockState state, int flags) {
        if (!leavingTile() || level != ofLevel || pos != ChunkPos.asLong(at) || !(ofLevel instanceof ServerLevel server) || !DeferredGenWrites.waits(server, at)) return false;
        keeps(ofLevel, at, state, flags);
        DeferredGenWrites.metadataWhenLoadedAgain(server, at, state);
        return true;
    }

    /** The blocks around a write hear of it once the chunk is gone, those in chunks that are not loaded when these are. */
    static void tellLater(ServerLevel level, BlockPos at, BlockState state) {
        for (Direction side : Direction.values()) {
            BlockPos beside = at.relative(side);
            if (!level.isOutsideBuildHeight(beside)) DeferredGenWrites.updateWhenLoaded(level, beside, state);
        }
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
