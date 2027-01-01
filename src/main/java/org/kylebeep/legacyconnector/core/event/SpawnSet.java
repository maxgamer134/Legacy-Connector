package org.kylebeep.legacyconnector.core.event;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent;

/**
 * Since 1.21 the game copies a dead player's spawn point to the new player at every respawn, also when there is none, and the event that a spawn point is
 * set comes with no place. Up to 1.20.1 a respawn without a bed posted nothing: a mod that reads the place failed there, and with it the whole
 * respawn (#742).
 */
public final class SpawnSet {
    private SpawnSet() {}

    /** Whether the event takes away a spawn point the player does not have: nothing an older version told its mods. */
    public static boolean changesNothing(PlayerSetSpawnEvent event) {
        return org.kylebeep.legacyconnector.core.SpawnPoints.moves(event)
                || event.getEntity() instanceof ServerPlayer player && changesNothing(event.getNewSpawn(), player.getRespawnPosition());
    }

    static boolean changesNothing(BlockPos set, BlockPos has) {
        return set == null && has == null;
    }
}
