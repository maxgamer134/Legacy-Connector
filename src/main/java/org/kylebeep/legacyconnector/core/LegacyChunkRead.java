package org.kylebeep.legacyconnector.core;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import org.kylebeep.legacyconnector.core.degraded.DegradedOwners;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The chunk a legacy read on the server thread waits for. */
public final class LegacyChunkRead {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/ChunkRead");
    private static final StackWalker STACK = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);
    /** When a class was named last; there are as many as mods have classes that read. */
    private static final Map<String, Long> NAMED = new ConcurrentHashMap<>();

    private LegacyChunkRead() {}

    /** Whether the chunk of the column is there, after waiting for it. False where that wait could not end ({@link LegacyModLocks#waitForRead}, {@link ArrivingChunks}). */
    public static boolean ready(ServerLevel level, int x, int z) {
        int cx = x >> 4, cz = z >> 4;
        if (ReadyChunks.ready(level, cx, cz)) return true;
        return !ArrivingChunks.never(level, cx, cz) && waited(level, x, z, () -> level.getChunk(cx, cz));
    }

    /**
     * What {@code question} says, which the level answers from the blocks around {@code at} and which may reach into a chunk that is still being made: the
     * redstone power on a block, the wall a torch hangs on, the other half of a chest. The old games loaded a neighbour for it, and so it is waited for.
     * {@code none} where that wait could not end, as in {@link #ready}.
     */
    public static <T> T asked(Object level, BlockPos at, Supplier<T> question, T none) {
        if (!(level instanceof ServerLevel server) || server.getServer() == null || !server.getServer().isSameThread()) return question.get();
        var said = new AtomicReference<T>(none);
        waited(server, at.getX(), at.getZ(), () -> said.set(question.get()));
        return said.get();
    }

    /**
     * The biome its chunk has for a cell, or null where none has one yet, or where the wait for the chunk could not end: the generator then tells the biome.
     * The caller asks it, which may remember what it said.
     */
    public static Holder<Biome> biome(ServerLevel level, int x, int y, int z) {
        if (ReadyChunks.ready(level, x >> 2, z >> 2)) return level.getNoiseBiome(x, y, z);
        var found = new AtomicReference<Holder<Biome>>();
        LegacyModLocks.waitForRead(() -> {
            var made = level.getChunkSource().getChunk(x >> 2, z >> 2, net.minecraft.world.level.chunk.status.ChunkStatus.BIOMES, false);
            if (made != null) found.set(made.getNoiseBiome(x, y, z));
        });
        return found.get();
    }

    /** A read that finds nothing for this reason is named, so that what a mod makes of it can be traced. */
    private static boolean waited(ServerLevel level, int x, int z, Runnable load) {
        if (LegacyModLocks.waitForRead(load)) return true;
        String reader = STACK.walk(frames -> frames.filter(f -> DegradedOwners.ofMod(f.getDeclaringClass()) != null).findFirst()
                .map(f -> f.getClassName() + "." + f.getMethodName())).orElse("legacy code");
        long now = System.nanoTime();
        Long last = NAMED.get(reader);
        if (last != null && now - last < TimeUnit.MINUTES.toNanos(1)) return false;
        NAMED.put(reader, now);
        LOG.warn("{} read x {}, z {} in {} and found nothing: the chunk there or beside it is still being made, and the making waits for a lock this mod holds while it reads", reader, x, z,
                level.dimension().location());
        return false;
    }
}
