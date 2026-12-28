package org.kylebeep.legacyconnector.v1_13_2.migrate;

import net.minecraft.core.SectionPos;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_15_2.migrate.LegacyDimensionType1152;
import org.kylebeep.legacyconnector.v1_15_2.migrate.LegacyLevelType1152;

/** The steps 1.13.2 mods take an entity to another level with: out of the old one, into the new one, the player's chunks and packets. */
public final class Travel1132 {
    private Travel1132() {}

    /** {@code world.removeEntity(entity)}: riders and vehicle are left first. */
    public static void removeEntity(Level level, Entity entity) {
        if (entity.isVehicle()) entity.ejectPassengers();
        if (entity.isPassenger()) entity.stopRiding();
        remove(level, entity, Entity.RemovalReason.DISCARDED);
    }

    /** {@code world.removeEntityDangerously(entity)}: taken out at once and usually put into another level next. */
    public static void removeEntityDangerously(Level level, Entity entity) {
        remove(level, entity, Entity.RemovalReason.CHANGED_DIMENSION);
    }

    private static void remove(Level level, Entity entity, Entity.RemovalReason reason) {
        if (entity instanceof ServerPlayer player && level instanceof ServerLevel server) server.removePlayerImmediately(player, reason);
        else entity.remove(reason);
    }

    /**
     * {@code world.updateEntityWithOptionalForce(entity, force)}: the entity stands still where it is now, and with {@code force} lives one tick. The
     * chunk it is kept in follows its position by itself since 1.17.
     */
    public static void updateEntity(Level level, Entity entity, boolean force) {
        entity.xOld = entity.getX();
        entity.yOld = entity.getY();
        entity.zOld = entity.getZ();
        entity.yRotO = entity.getYRot();
        entity.xRotO = entity.getXRot();
        if (!force || !entity.isAddedToLevel()) return;
        ++entity.tickCount;
        if (entity.isPassenger()) entity.rideTick();
        else entity.tick();
    }

    /**
     * {@code playerList.preparePlayer(player, oldWorld)}: the new level sends the player its chunks since the player was added to it; what is left is
     * the chunk under the player and the advancements for changing the dimension.
     */
    public static void preparePlayer(PlayerList players, ServerPlayer player, ServerLevel oldLevel) {
        player.level().getChunk(SectionPos.blockToSectionCoord(player.getBlockX()), SectionPos.blockToSectionCoord(player.getBlockZ()));
        if (oldLevel != null) player.triggerDimensionChangeTriggers(oldLevel);
    }

    /** 1.13's respawn packet carried the difficulty, which has a packet of its own since 1.14. */
    public static ClientboundRespawnPacket respawnPacket(LegacyDimensionType1152 type, Difficulty difficulty, LegacyLevelType1152 levelType, GameType gameType) {
        return org.kylebeep.legacyconnector.v1_14_4.migrate.Misc1144.respawnPacket(type, levelType, gameType);
    }

    /** {@code DimensionManager.getRegistry()}, typed as the plain registry in Forge 25. */
    public static net.minecraft.core.Registry<LegacyDimensionType1152> dimensionTypes() {
        return org.kylebeep.legacyconnector.v1_15_2.migrate.LegacyDimensionManager1152.getRegistry();
    }
}
