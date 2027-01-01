package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * The build range behind a position check of a mod for Minecraft 1.17.1 or older, which hard-codes 0..255 ({@code pos.getY() >= 0}); the loader's
 * {@code PosHeightChecks} asks here with what the calling method holds (a level, use context, entity, block entity). A running level answers its
 * own range (-64 to 319 in the overworld); world generation keeps the old range, and so does a caller that holds no level.
 */
public final class BuildHeight1165 {
    private BuildHeight1165() {}

    /** The lowest y (0 up to 1.17.1). */
    public static int bottom(Object context) {
        LevelHeightAccessor h = running(context);
        if (h == null) return 0;
        try {
            return h.getMinBuildHeight();
        } catch (AbstractMethodError e) {
            return 0; // a mod's own block getter that never declared the 1.17 height methods
        }
    }

    /** A void threshold an entity compares its own height with ({@code posY < 0}), counted from the bottom of the level it is in. */
    public static double shiftBottom(Object entity, double threshold) {
        return threshold + bottom(entity);
    }

    /** One above the highest y (256 up to 1.17.1). */
    public static int top(Object context) {
        LevelHeightAccessor h = running(context);
        if (h == null) return 256;
        try {
            return h.getMaxBuildHeight();
        } catch (AbstractMethodError e) {
            return 256;
        }
    }

    /** The highest y (255 up to 1.17.1). */
    public static int lastY(Object context) {
        return top(context) - 1;
    }

    /** The lowest y for code that names no level ({@link #current}). */
    public static int bottom() {
        return bottom(current());
    }

    /** A height counted from the old lowest y, 0, for code that names no level. */
    public static int fromBottom(int y) {
        return bottom() + y;
    }

    /** One above the highest y for code that names no level. */
    public static int top() {
        return top(current());
    }

    /** The highest y for code that names no level. */
    public static int lastY() {
        return top() - 1;
    }

    /** The level the calling code runs for: on the client's own thread the one the player is in, else the running server's overworld. */
    private static Level current() {
        boolean client = net.neoforged.fml.loading.FMLEnvironment.dist.isClient();
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return current(client && OnClient.itsThread(), client ? OnClient::level : () -> null, server == null ? () -> null : server::overworld);
    }

    /** On another thread of a client that plays on a far server there is no server to ask: the player's level again. */
    static Level current(boolean clientThread, java.util.function.Supplier<Level> client, java.util.function.Supplier<Level> server) {
        Level first = clientThread ? client.get() : server.get();
        return first != null ? first : clientThread ? server.get() : client.get();
    }

    /** Loaded on a client only. */
    private static final class OnClient {
        static boolean itsThread() {
            var mc = net.minecraft.client.Minecraft.getInstance();
            return mc != null && mc.isSameThread();
        }

        static Level level() {
            var mc = net.minecraft.client.Minecraft.getInstance();
            return mc == null ? null : mc.level;
        }
    }

    /** The height of the context's level unless it is a world generation view (a region, a chunk being generated); null without one. */
    private static LevelHeightAccessor running(Object context) {
        LevelHeightAccessor h = Misc1165.heightOf(context);
        if (h instanceof LevelAccessor && !(h instanceof Level)) return null;
        if (h instanceof ChunkAccess && !(h instanceof LevelChunk)) return null;
        return h instanceof BlockGetter || h instanceof Level ? h : null;
    }
}
