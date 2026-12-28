package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.kylebeep.legacyconnector.v1_7_10.bridge.RawStorageWrites;

/**
 * Sections a mod puts into a chunk. {@code Chunk.getBlockStorageArray()} of 1.12.2 was the chunk's own array: a mod that stored a section in it
 * (a new one in an empty slot, or a changed copy, also by compare-and-swap from a thread of its own as large explosions do) had changed the world.
 * A loaded server chunk therefore keeps one array for as long as it is loaded. Whatever a mod stored in it is written into the modern chunk on the server
 * thread before old code can look: when a chunk is asked for or marked dirty, before a task handed to the server runs, and at the end of the
 * tick. The stored section then shows the chunk, so the mod may go on writing to it.
 */
public final class ChunkSections1122 {
    private static final VarHandle SLOT = MethodHandles.arrayElementVarHandle(ExtendedBlockStorage[].class);
    private static final Map<LevelChunk, ChunkSections1122> LOADED = new ConcurrentHashMap<>();
    private static boolean listening;

    /** Writes a slice of the chunk; {@code section} null: nothing but air. */
    interface Writer {
        void write(int bottom, ExtendedBlockStorage section);
    }

    private final Chunk chunk;
    private final Writer writer;
    /** What mods hold. Only slots this class put there itself equal {@link #known}. */
    final ExtendedBlockStorage[] array = new ExtendedBlockStorage[16];
    private final ExtendedBlockStorage[] known = new ExtendedBlockStorage[16];
    private final ExtendedBlockStorage[] views = new ExtendedBlockStorage[16];

    ChunkSections1122(Chunk chunk, Writer writer) {
        this.chunk = chunk;
        this.writer = writer;
    }

    /** The chunk's section array. Any thread. */
    public static ExtendedBlockStorage[] array(ServerLevel level, LevelChunk modern, Chunk view) {
        ChunkSections1122 held = LOADED.get(modern);
        if (held == null) {
            listen();
            held = LOADED.computeIfAbsent(modern, k -> new ChunkSections1122(view, (bottom, section) -> write(level, modern, bottom, section)));
        }
        if (level.getServer().isSameThread()) held.settle();
        held.fill();
        return held.array;
    }

    private static synchronized void listen() {
        if (listening) return;
        listening = true;
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            settleAll();
            // a mod that asked a chunk object for its array after the chunk was gone would keep it for good
            if (e.getServer().getTickCount() % 200 == 0) LOADED.keySet().removeIf(c -> c.getLevel() instanceof ServerLevel l
                    && l.getServer().isSameThread() && l.getChunkSource().getChunkNow(c.getPos().x(), c.getPos().z()) != c);
        });
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Unload e) -> {
            if (!(e.getChunk() instanceof LevelChunk c) || !(c.getLevel() instanceof ServerLevel)) return;
            ChunkSections1122 held = LOADED.remove(c); // the chunk is saved after this event
            if (held != null) held.settle();
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> LOADED.clear());
    }

    private static void write(ServerLevel level, LevelChunk modern, int bottom, ExtendedBlockStorage section) {
        BlockState air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        RawStorageWrites.writeSection(level, modern, bottom, i -> {
            if (section == null) return air;
            var legacy = section.get(i & 15, i >> 8, i >> 4 & 15);
            var there = modern.getBlockState(new net.minecraft.core.BlockPos(i & 15, bottom + (i >> 8), i >> 4 & 15));
            // a state the mod only carried along keeps what 1.12 cannot express
            return StatesBridge1122.toLegacy(there) == legacy ? there : StatesBridge1122.toModern(legacy);
        });
    }

    /** Takes over what mods stored in the chunk's array, if anything. Does nothing off the server thread. */
    public static void settle(ChunkAccess access) {
        if (LOADED.isEmpty() || !(access instanceof LevelChunk modern) || !(modern.getLevel() instanceof ServerLevel level)
                || !level.getServer().isSameThread()) return;
        ChunkSections1122 held = LOADED.get(modern);
        if (held != null) held.settle();
    }

    /** {@link #settle(ChunkAccess)} for every chunk. */
    public static void settleAll() {
        if (LOADED.isEmpty()) return;
        LOADED.forEach((modern, held) -> {
            if (modern.getLevel() instanceof ServerLevel level && level.getServer().isSameThread()) held.settle();
        });
    }

    /** An empty slot whose slice has blocks by now gets its section. A slot that has one keeps it, as in 1.12, also when its last block goes. */
    synchronized void fill() {
        for (int i = 0; i < 16; i++) {
            if (known[i] != null || SLOT.getVolatile(array, i) != null || chunk.isEmptyBetween(i << 4, (i << 4) + 15)) continue;
            if (views[i] == null) views[i] = new ExtendedBlockStorage(chunk, i << 4);
            if (SLOT.compareAndSet(array, i, (ExtendedBlockStorage) null, views[i])) known[i] = views[i];
        }
    }

    synchronized void settle() {
        for (int i = 0; i < 16; i++) {
            ExtendedBlockStorage stored = (ExtendedBlockStorage) SLOT.getVolatile(array, i);
            if (stored == known[i]) continue;
            int bottom = i << 4;
            if (stored == null) {
                known[i] = null;
                writer.write(bottom, null);
            } else if (stored.mcc$chunk() == null) {
                writer.write(bottom, stored);
                stored.mcc$bind(chunk, bottom);
                known[i] = views[i] = stored;
            } else if (stored == views[i]) {
                known[i] = stored;
            } else {
                // the section of another chunk or height: its blocks are copied, the section itself stays where it is
                writer.write(bottom, stored);
                if (views[i] == null) views[i] = new ExtendedBlockStorage(chunk, bottom);
                known[i] = SLOT.compareAndSet(array, i, stored, views[i]) ? views[i] : stored;
            }
        }
    }
}
