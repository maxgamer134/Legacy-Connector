package org.kylebeep.legacyconnector.v1_6_4.bridge;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import legacyconnector.v1_7_10.net.minecraftforge.common.ForgeChunkManager;
import net.minecraft.server.level.ServerLevel;
import org.kylebeep.legacyconnector.core.LegacyChunkLoading;

/**
 * Forge 3.x's {@code IChunkLoadHandler}: {@code addActiveChunks} named the chunks that get block ticks without a player each tick (Railcraft's anchors),
 * {@code canUnloadChunk} those that only stay loaded. The first are held as the later Forge's tickets are ({@link LegacyChunkLoading}: crops grow, it rains),
 * the second in the world's own list of forced chunks, which gives no such ticks.
 */
public final class ChunkAnchors125 {
    /** One owner for all handlers: a chunk is let go when none of them names it. */
    private static final UUID OWNER = UUID.nameUUIDFromBytes("legacyconnector:chunk_load_handlers".getBytes(StandardCharsets.UTF_8));

    private ChunkAnchors125() {}

    /** What the handlers want in this tick (server thread): {@code active} with block ticks, {@code loaded} only kept; the sets before them are what is held so far. */
    public static void hold(ServerLevel level, Set<Long> heldActive, Collection<Long> active, Set<Long> heldLoaded, Collection<Long> loaded) {
        reconcile(heldLoaded, loaded, k -> ForgeChunkManager.mcc$setForced(level, x(k), z(k), true), k -> ForgeChunkManager.mcc$setForced(level, x(k), z(k), false));
        reconcile(heldActive, active, k -> LegacyChunkLoading.force(level, OWNER, x(k), z(k), true), k -> {
            LegacyChunkLoading.force(level, OWNER, x(k), z(k), false);
            // an older layer put these in the world's list, which is saved
            if (!heldLoaded.contains(k)) ForgeChunkManager.mcc$setForced(level, x(k), z(k), false);
        });
    }

    public static long key(int chunkX, int chunkZ) {
        return ((long) chunkX << 32) | (chunkZ & 0xFFFFFFFFL);
    }

    public static int x(long key) {
        return (int) (key >> 32);
    }

    public static int z(long key) {
        return (int) key;
    }

    /** Brings {@code held} to {@code wanted}: {@code force} for each key added, {@code release} for each key dropped. */
    public static <K> void reconcile(Set<K> held, Collection<K> wanted, Consumer<K> force, Consumer<K> release) {
        Set<K> want = new HashSet<>(wanted);
        for (K k : want) if (held.add(k)) force.accept(k);
        for (Iterator<K> it = held.iterator(); it.hasNext();) {
            K k = it.next();
            if (!want.contains(k)) {
                it.remove();
                release.accept(k);
            }
        }
    }
}
