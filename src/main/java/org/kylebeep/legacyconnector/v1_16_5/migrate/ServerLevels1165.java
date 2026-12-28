package org.kylebeep.legacyconnector.v1_16_5.migrate;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.io.File;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.nio.file.Path;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.feature.EndPlatformFeature;

/**
 * Forge 36 (1.16.5) members of the server, its levels and its players that 1.17-1.21 removed or reshaped (stage A1 rows in
 * {@code forward/1.16.5/mc-calls.tsv}, "server levels and players (round 10, fork B)"; the entity removal ones Forge kept until 1.19 are stage B
 * rows in {@code forward/1.18.2/mc-calls.tsv}). Each answers as 1.16 did, through the 1.21.1 member that does the
 * same work.
 */
public final class ServerLevels1165 {
    private ServerLevels1165() {}

    // ---- ServerLevel ---------------------------------------------------------------------------------------------------------------------------------

    /**
     * {@code removeEntity(entity)} (Forge 36-40): {@code removeEntity(entity, false)}. Forge 37-40 refused it while the level ticked its entities
     * (the entity list could not change then); 1.21.1 removes an entity at any time through its removal reason, so there is nothing to refuse.
     */
    public static void removeEntity(ServerLevel level, Entity entity) {
        removeEntity(level, entity, false);
    }

    /**
     * {@code removeEntity(entity, keepData)} / {@code removeEntityComplete(entity, keepData)} (stage B rows, Forge 36-40; Forge 43 removed them): Forge
     * 36's keepData kept the entity's capabilities for a dimension change (Forge 37-40 pass it on unread and discard the entity); 1.17 says why an
     * entity leaves with its removal reason.
     */
    public static void removeEntity(ServerLevel level, Entity entity, boolean keepData) {
        Entity.RemovalReason reason = keepData ? Entity.RemovalReason.CHANGED_DIMENSION : Entity.RemovalReason.DISCARDED;
        if (entity instanceof ServerPlayer player) level.removePlayerImmediately(player, reason);
        else entity.remove(reason);
    }

    /** {@code removePlayer(player, keepData)}. */
    public static void removePlayer(ServerLevel level, ServerPlayer player, boolean keepData) {
        level.removePlayerImmediately(player, keepData ? Entity.RemovalReason.CHANGED_DIMENSION : Entity.RemovalReason.DISCARDED);
    }

    /** {@code stopWeather()}: clear sky, rain and thunder timers reset (1.16 set rain time, raining, thunder time and thundering to 0 / false). */
    public static void stopWeather(ServerLevel level) {
        level.setWeatherParameters(0, 0, false, false);
    }

    /** {@code isHumidAt(pos)}: the biome's downfall above 0.85 (1.16's {@code Biome.isHumid}). */
    public static boolean isHumidAt(ServerLevel level, BlockPos pos) {
        return level.getBiome(pos).value().getModifiedClimateSettings().downfall() > 0.85F;
    }

    /** The same of a common level: it was on {@code Level} up to 1.19.2. */
    public static boolean isHumidAt(net.minecraft.world.level.Level level, BlockPos pos) {
        return level.getBiome(pos).value().getModifiedClimateSettings().downfall() > 0.85F;
    }

    /** {@code makeObsidianPlatform(level)}: the End's arrival platform below its spawn point (1.17+ build it with the end platform feature). */
    public static void makeObsidianPlatform(ServerLevel level) {
        EndPlatformFeature.createEndPlatform(level, ServerLevel.END_SPAWN_POINT.below(), true);
    }

    /** Forge 36's {@code getWorldServer()} (the level itself, for code typed with the level accessor interface). */
    public static ServerLevel getWorldServer(ServerLevel level) {
        return level;
    }

    /**
     * The field {@code entitiesById}: 1.17 keeps entities in the level's entity manager. A map of the level's entities by network id (a snapshot; 1.16
     * mods read it to look entities up or iterate them).
     */
    public static Int2ObjectMap<Entity> entitiesById(ServerLevel level) {
        Int2ObjectMap<Entity> out = new Int2ObjectOpenHashMap<>();
        for (Entity e : level.getAllEntities()) out.put(e.getId(), e);
        return out;
    }

    /**
     * The field {@code tickingEntities}: 1.16 queued entities added while it ticked them (a mod cleared it to add an entity at once while teleporting).
     * 1.17's entity tick list takes additions during the tick, so nothing is queued: false, and a write changes nothing.
     */
    public static boolean tickingEntities(ServerLevel level) {
        return false;
    }

    public static void setTickingEntities(ServerLevel level, boolean ticking) {
    }

    // ---- MinecraftServer -----------------------------------------------------------------------------------------------------------------------------

    /** {@code getMaxBuildHeight()}: the overworld's build limit (1.16: the server property, 256). */
    public static int getMaxBuildHeight(MinecraftServer server) {
        return (server.overworld().getMaxY() + 1);
    }

    /** {@code USERID_CACHE_FILE}: the user cache file of the server folder. */
    public static File userIdCacheFile() {
        return new File("usercache.json");
    }

    private static final VarHandle NEXT_TICK_TIME_NANOS;

    static {
        VarHandle h = null;
        try {
            h = MethodHandles.privateLookupIn(MinecraftServer.class, MethodHandles.lookup()).findVarHandle(MinecraftServer.class, "nextTickTimeNanos", long.class);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // read through getNextTickTime; writes are dropped
        }
        NEXT_TICK_TIME_NANOS = h;
    }

    /** The field {@code nextTickTime}: 1.16 kept the time of the next tick in milliseconds ({@code Util.getMillis}), 1.20.3+ in nanoseconds. */
    public static long nextTickTime(MinecraftServer server) {
        return server.getNextTickTime() / 1_000_000L;
    }

    public static void setNextTickTime(MinecraftServer server, long millis) {
        if (NEXT_TICK_TIME_NANOS != null) NEXT_TICK_TIME_NANOS.set(server, millis * 1_000_000L);
    }

    // ---- chunks --------------------------------------------------------------------------------------------------------------------------------------

    /** {@code ChunkHolder.getFullChunkStatus(level)}: 1.20 moved the ticket level to status mapping to {@code ChunkLevel}. */
    public static net.minecraft.server.level.FullChunkStatus fullChunkStatus(int level) {
        return net.minecraft.server.level.ChunkLevel.fullStatus(level);
    }

    /** {@code ServerChunkCache.tick(hasTimeLeft)}: 1.16 always ticked the chunks; 1.17+ say so with a flag. */
    public static void tickChunkCache(ServerChunkCache cache, BooleanSupplier hasTimeLeft) {
        cache.tick(hasTimeLeft, true);
    }

    // ---- players -------------------------------------------------------------------------------------------------------------------------------------

    /** {@code PlayerList.respawn(player, keepEverything)}: keepEverything was the return from the End, every other respawn a death. */
    public static ServerPlayer respawn(PlayerList list, ServerPlayer player, boolean keepEverything) {
        return list.respawn(player, keepEverything, keepEverything ? Entity.RemovalReason.CHANGED_DIMENSION : Entity.RemovalReason.KILLED);
    }

    /** {@code new PlayerAdvancements(..., file, player)}: 1.20 takes the advancement file as a path. */
    public static Path path(File file) {
        return file == null ? null : file.toPath();
    }
}
