package org.kylebeep.legacyconnector.core;

import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerRespawnPositionEvent;

/**
 * A respawn a mod asks for itself (1.7.10 {@code ServerConfigurationManager.respawnPlayer}, 1.12.2 {@code PlayerList.recreatePlayerEntity}): the player
 * is made anew in the dimension the mod names, and only a bed of that dimension counts. The game's own respawn makes the player; where it lands is
 * answered in NeoForge's {@link PlayerRespawnPositionEvent}, so it does not travel a second time.
 *
 * <p>The game's packet handler puts the new player into the connection after its own call. The old games' handler did the same, and a mod wrote
 * {@code playerEntity} of the old handler; that handler is a view here, so {@link #takeOver} does it: a connection that keeps the removed player answers its
 * packets, and moves by teleports, for a player who is in no world.
 */
public final class AskedRespawn {
    private record Asked(ServerPlayer player, ServerLevel level, BiFunction<ServerLevel, ServerPlayer, BlockPos> spot) {}

    private static final ThreadLocal<Asked> ASKED = new ThreadLocal<>();

    private AskedRespawn() {}

    /** @param spot where the old version's provider puts a player without a bed itself, or null for the level's spawn */
    public static ServerPlayer respawn(PlayerList list, ServerPlayer player, boolean conqueredEnd, ServerLevel level,
            BiFunction<ServerLevel, ServerPlayer, BlockPos> spot) {
        Asked outer = ASKED.get();
        ASKED.set(new Asked(player, level, spot));
        ServerPlayer now;
        try {
            now = list.respawn(player, conqueredEnd, conqueredEnd ? Entity.RemovalReason.CHANGED_DIMENSION : Entity.RemovalReason.KILLED);
        } finally {
            if (outer == null) ASKED.remove();
            else ASKED.set(outer);
        }
        takeOver(player, now);
        return now;
    }

    /** The new player takes the old one's place in the connection they share. */
    public static void takeOver(ServerPlayer before, ServerPlayer now) {
        if (now != null && now != before && now.connection != null && now.connection.player == before) now.connection.player = now;
    }

    /** Asked last: the mod named the dimension, so no rule of the dimension the player leaves decides. */
    public static void place(PlayerRespawnPositionEvent e) {
        Asked asked = ASKED.get();
        if (asked == null || e.getEntity() != asked.player || asked.level == null) return;
        var player = asked.player;
        if (SpawnPoints.place(e, asked.level, asked.spot)) return;
        DimensionTransition found = e.getOriginalDimensionTransition();
        boolean stored = player.getRespawnPosition() != null && player.getRespawnDimension() == asked.level.dimension();
        boolean bed = stored && !found.missingRespawnBlock();
        if (bed) {
            SpawnPoints.send(e, found);
            return;
        }
        BlockPos spot = asked.spot.apply(asked.level, player);
        if (spot == null) spot = player.adjustSpawnLocation(asked.level, asked.level.getSharedSpawnPos());
        SpawnPoints.send(e, new DimensionTransition(asked.level, Vec3.atBottomCenterOf(spot), Vec3.ZERO, asked.level.getSharedSpawnAngle(), 0.0F,
                stored && found.missingRespawnBlock(), found.postDimensionTransition()));
    }
}
