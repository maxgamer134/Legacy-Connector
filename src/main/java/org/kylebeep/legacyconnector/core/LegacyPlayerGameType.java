package org.kylebeep.legacyconnector.core;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;

/**
 * The game mode in a player's NBT when a legacy mod loads it into a live player ({@code player.readFromNBT(tag)}: Sync puts the player into
 * a stored shell's body that way). 1.7.10's and 1.12.2's {@code EntityPlayerMP.readEntityFromNBT} applied {@code playerGameType} (the
 * server's forced game mode instead, when it had one) through {@code interactionManager.setGameType}, which also reset the player's
 * abilities to that mode's. 1.21.1's {@code readAdditionalSaveData} reads the abilities but not the mode (only {@code loadGameTypes} at login
 * does), so the player kept the old mode with the stored mode's abilities: in Survival, yet invulnerable and flying.
 */
public final class LegacyPlayerGameType {
    private LegacyPlayerGameType() {}

    /** Applies {@code playerGameType} of {@code tag} to {@code entity} when it is a server player and the tag has one. */
    public static void apply(Entity entity, CompoundTag tag) {
        if (!(entity instanceof ServerPlayer player) || tag == null || !org.kylebeep.legacyconnector.core.OldNbt.contains(tag, "playerGameType", Tag.org.kylebeep.legacyconnector.core.OldNbt.ANY_NUMBER)) return;
        GameType forced = player.server == null ? null : player.server.getForcedGameType();
        GameType type = forced != null ? forced : GameType.byId(tag.getIntOr("playerGameType", 0));
        if (!player.setGameMode(type)) {
            // the same mode (or a refused change): setGameType still reset the abilities to the mode's own
            player.gameMode.getGameModeForPlayer().updatePlayerAbilities(player.getAbilities());
            player.onUpdateAbilities();
        }
    }
}
