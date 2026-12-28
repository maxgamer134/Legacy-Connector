package org.kylebeep.legacyconnector.core.worldgen;

import java.util.function.Supplier;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;

/**
 * The server level whose generator state this thread is making ({@code ChunkMap}'s constructor, {@code ChunkMapGeneratorLevelMixin}). A legacy
 * dimension's generator was made from its level; 1.21.1 hands the generator the seed alone, while the server does not list the level yet.
 */
public final class LevelUnderConstruction {
    private static final ThreadLocal<ServerLevel> LEVEL = new ThreadLocal<>();

    private LevelUnderConstruction() {}

    public static <T> T with(ServerLevel level, Supplier<T> body) {
        ServerLevel was = LEVEL.get();
        LEVEL.set(level);
        try {
            return body.get();
        } finally {
            if (was == null) LEVEL.remove(); else LEVEL.set(was);
        }
    }

    /** The level {@code id}: the one being made on this thread, else the running server's, else null. */
    static ServerLevel find(Identifier id) {
        ServerLevel level = LEVEL.get();
        if (level != null && level.dimension().identifier().equals(id)) return level;
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server == null ? null : server.getLevel(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, id));
    }
}
