package legacyconnector.v1_12_2.net.minecraft.network.play;

import legacyconnector.v1_12_2.net.minecraft.network.INetHandler;

/** The client's handler of the server's packets. */
public interface INetHandlerPlayClient extends INetHandler {
    /** The server ends the connection with a reason. */
    default void handleDisconnect(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketDisconnect packet) {
    }

    // the packets a mod builds and hands to a handler; the packets the server sends are handled as modern ones and are not passed here

    default void handleTeams(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketTeams packet) {
    }

    default void handleOpenWindow(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketOpenWindow packet) {
    }

    default void handleConfirmTransaction(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketConfirmTransaction packet) {
    }

    default void handleEntityMetadata(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketEntityMetadata packet) {
    }

    default void handleWindowItems(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketWindowItems packet) {
    }

    default void handleDestroyEntities(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketDestroyEntities packet) {
    }

    default void handleScoreboardObjective(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketScoreboardObjective packet) {
    }

    default void handleDisplayObjective(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketDisplayObjective packet) {
    }

    default void handleMoveVehicle(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketMoveVehicle packet) {
    }

    default void handlePlayerListHeaderFooter(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketPlayerListHeaderFooter packet) {
    }

    default void handleUpdateBossInfo(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateBossInfo packet) {
    }

    default void handleUpdateScore(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateScore packet) {
    }

    default void handleAdvancementInfo(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketAdvancementInfo packet) {
    }

    default void handleAnimation(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketAnimation packet) {
    }

    default void handleBlockAction(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketBlockAction packet) {
    }

    default void handleBlockBreakAnim(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketBlockBreakAnim packet) {
    }

    default void handleServerDifficulty(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketServerDifficulty packet) {
    }

    default void handleBlockChange(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketBlockChange packet) {
    }

    default void handleCamera(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketCamera packet) {
    }

    default void handleChangeGameState(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketChangeGameState packet) {
    }

    default void handleChat(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketChat packet) {
    }

    default void handleChunkData(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketChunkData packet) {
    }

    default void handleCloseWindow(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketCloseWindow packet) {
    }

    default void handleCollectItem(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketCollectItem packet) {
    }

    default void handleCustomPayload(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketCustomPayload packet) {
    }

    default void handleCustomSound(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketCustomSound packet) {
    }

    default void handleEffect(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketEffect packet) {
    }

    default void handleEntityMovement(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketEntity packet) {
    }

    default void handleEntityAttach(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketEntityAttach packet) {
    }

    default void handleEntityEffect(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketEntityEffect packet) {
    }

    default void handleEntityEquipment(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketEntityEquipment packet) {
    }

    default void handleEntityHeadLook(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketEntityHeadLook packet) {
    }

    default void handleEntityProperties(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketEntityProperties packet) {
    }

    default void handleEntityStatus(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketEntityStatus packet) {
    }

    default void handleEntityTeleport(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketEntityTeleport packet) {
    }

    default void handleEntityVelocity(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketEntityVelocity packet) {
    }

    default void handleExplosion(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketExplosion packet) {
    }

    default void handleHeldItemChange(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketHeldItemChange packet) {
    }

    default void handleJoinGame(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketJoinGame packet) {
    }

    default void handleKeepAlive(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketKeepAlive packet) {
    }

    default void handleMaps(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketMaps packet) {
    }

    default void handleMultiBlockChange(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketMultiBlockChange packet) {
    }

    default void handleParticles(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketParticles packet) {
    }

    default void handlePlayerAbilities(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketPlayerAbilities packet) {
    }

    default void handlePlayerListItem(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketPlayerListItem packet) {
    }

    default void handlePlayerPosLook(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketPlayerPosLook packet) {
    }

    default void handleRecipeBook(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketRecipeBook packet) {
    }

    default void handleRemoveEntityEffect(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketRemoveEntityEffect packet) {
    }

    default void handleResourcePack(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketResourcePackSend packet) {
    }

    default void handleRespawn(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketRespawn packet) {
    }

    default void handleSelectAdvancementsTab(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketSelectAdvancementsTab packet) {
    }

    default void handleSetExperience(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketSetExperience packet) {
    }

    default void handleSetPassengers(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketSetPassengers packet) {
    }

    default void handleSetSlot(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketSetSlot packet) {
    }

    default void handleSoundEffect(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketSoundEffect packet) {
    }

    default void handleSpawnGlobalEntity(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketSpawnGlobalEntity packet) {
    }

    default void handleSpawnMob(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketSpawnMob packet) {
    }

    default void handleSpawnExperienceOrb(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketSpawnExperienceOrb packet) {
    }

    default void handleSpawnPainting(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketSpawnPainting packet) {
    }

    default void handleSpawnObject(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketSpawnObject packet) {
    }

    default void handleSpawnPlayer(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketSpawnPlayer packet) {
    }

    default void handleSpawnPosition(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketSpawnPosition packet) {
    }

    default void handleStatistics(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketStatistics packet) {
    }

    default void handleTabComplete(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketTabComplete packet) {
    }

    default void handleTimeUpdate(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketTimeUpdate packet) {
    }

    default void handleTitle(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketTitle packet) {
    }

    default void processChunkUnload(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUnloadChunk packet) {
    }

    default void handleUpdateHealth(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateHealth packet) {
    }

    default void handleUpdateTileEntity(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateTileEntity packet) {
    }

    default void handleUseBed(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUseBed packet) {
    }

    default void handleWorldBorder(legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketWorldBorder packet) {
    }
}
