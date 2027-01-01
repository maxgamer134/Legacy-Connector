package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.WorldProvider;
import legacyconnector.v1_7_10.net.minecraft.world.WorldServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerRespawnPositionEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Hooks of a mod's world provider and teleporters that 1.7.10's server called and NeoForge does not:
 * <ul>
 *   <li>{@code WorldProvider.canRespawnHere} / {@code getRespawnDimension}: {@code ServerConfigurationManager.respawnPlayer} respawned a player who
 *       had no valid bed in the dimension they died in when that provider said so (else in {@code getRespawnDimension}, the overworld). Here it is
 *       NeoForge's {@link PlayerRespawnPositionEvent}, which only decides when the player has no usable respawn block. Beds in a dimension that cannot
 *       be respawned in explode: the dimension type's {@code bed_works} is the provider's answer (see {@code LegacyDimensions}).</li>
 *   <li>{@code Teleporter.removeStalePortalLocations}: {@code WorldServer.tick} called it on the world's teleporter and on every teleporter a
 *       mod passed to a transfer (Forge's {@code customTeleporters}).</li>
 * </ul>
 */
public final class DimensionHooks1710 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Dimensions");
    private static volatile int failures;
    private static int diag;

    private DimensionHooks1710() {}

    public static void register(IEventBus gameBus) {
        gameBus.addListener(DimensionHooks1710::onRespawnPosition);
        org.kylebeep.legacyconnector.core.SpawnPoints.register(gameBus, location -> org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.idOf(location) != null);
        gameBus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, org.kylebeep.legacyconnector.core.AskedRespawn::place);
        gameBus.addListener((LevelTickEvent.Post e) -> {
            // 1.7.10 asked the teleporters on every tick; their own work is a modulo 100 check, so every 20th tick is plenty
            if (!(e.getLevel() instanceof ServerLevel level) || !org.kylebeep.legacyconnector.core.WorldRuns.now(level)) return;
            unloadQueue(level);
            villages(level);
            if ((level.getGameTime() % 20L) == 0L) staleTeleporters(level);
        });
    }

    /** 1.7.10 worked off a hundred of the chunks to unload in each tick. */
    private static void unloadQueue(ServerLevel level) {
        if (!(((org.kylebeep.legacyconnector.core.perf.LegacySlot) level).legacyconnector$slot1710() instanceof WorldServer ws)) return;
        try {
            if (ws.getChunkProvider() instanceof legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderServer p) {
                if (!p.chunksToUnload.isEmpty()) p.unloadQueuedChunks();
                p.mcc$lastChunkGone(level);
            }
        } catch (Throwable t) {
            if (failures++ < 3) LOG.warn("The chunks that mods want unloaded in {} were not worked off", level.dimension().location(), t);
        }
    }

    private static void villages(ServerLevel level) {
        if (!(((org.kylebeep.legacyconnector.core.perf.LegacySlot) level).legacyconnector$slot1710() instanceof WorldServer ws)) return;
        try {
            ws.mcc$tickVillages();
        } catch (Throwable t) {
            if (failures++ < 3) LOG.warn("The villages of {} failed to tick", level.dimension().location(), t);
        }
    }

    private static void staleTeleporters(ServerLevel level) {
        if (!(((org.kylebeep.legacyconnector.core.perf.LegacySlot) level).legacyconnector$slot1710() instanceof WorldServer ws)) return;
        try {
            ws.mcc$removeStalePortals(level.getGameTime());
        } catch (Throwable t) {
            if (failures++ < 3) LOG.warn("A teleporter's removeStalePortalLocations failed", t);
        }
    }

    /**
     * The dimension a mod's {@code respawnPlayer(player, dimension, conqueredEnd)} makes the player anew in: the one it names; without such a world
     * the overworld; where nobody respawns, the one its provider answers. (Read from 1.7.10's bytecode.)
     */
    static int respawnDimension(int asked, java.util.function.IntFunction<WorldProvider> providers, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP player) {
        WorldProvider provider = providers.apply(asked);
        if (provider == null) return 0;
        return provider.canRespawnHere() ? asked : provider.getRespawnDimension(player);
    }

    public static ServerPlayer respawn(net.minecraft.server.MinecraftServer server, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP player, int dimension, boolean conqueredEnd) {
        int id = respawnDimension(dimension, dim -> {
            ServerLevel level = DimensionBridge.level(server, dim);
            return level == null ? null : World.mcc$get$provider(World.mcc$wrap(level));
        }, player);
        ServerLevel level = DimensionBridge.level(server, id);
        return org.kylebeep.legacyconnector.core.AskedRespawn.respawn(server.getPlayerList(), player.mcc$serverPlayer(), conqueredEnd,
                level != null ? level : server.overworld(), LegacySpawn1710::playerSpot);
    }

    /** Where the game found no valid bed, anchor or other point: the old game made a player who died in a mod's dimension anew where its provider says; true for such a dimension ({@link org.kylebeep.legacyconnector.core.SpawnPoints}). */
    static boolean ownPoint(PlayerRespawnPositionEvent e, ServerPlayer sp) {
        ServerLevel died = sp.serverLevel();
        if (org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.idOf(died.dimension().location()) == null || !(World.mcc$wrap(died) instanceof WorldServer ws)) return false;
        WorldProvider provider = World.mcc$get$provider(ws);
        if (provider == null) return false;
        ServerLevel target = died;
        if (!provider.canRespawnHere()) {
            int dim = EntityBridge.wrap(sp) instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP mp ? provider.getRespawnDimension(mp) : 0;
            target = DimensionBridge.level(died.getServer(), dim);
        }
        // no such world: the overworld
        org.kylebeep.legacyconnector.core.SpawnPoints.bringTo(e, target != null ? target : died.getServer().overworld(), LegacySpawn1710::playerSpot);
        return true;
    }

    static void onRespawnPosition(PlayerRespawnPositionEvent e) {
        try {
            if (!(e.getEntity() instanceof ServerPlayer sp) || e.isFromEndFight()) return;
            DimensionTransition original = e.getDimensionTransition();
            if (diag++ < 12) {
                LOG.info("respawn position event: died in {}, vanilla transition to {} (missing respawn block: {}, stored respawn {} in {}, forced {})",
                        sp.serverLevel().dimension().location(), original.newLevel().dimension().location(), original.missingRespawnBlock(), sp.getRespawnPosition(),
                        sp.getRespawnDimension().location(), sp.isRespawnForced());
            }
            // a valid bed (or anchor) decides, wherever it is; 1.7.10 asked only the bed of the dimension (without a stored one the transition is not marked as missing)
            if (sp.getRespawnPosition() != null && !original.missingRespawnBlock()) return;
            if (ownPoint(e, sp)) return;
            ServerLevel died = sp.serverLevel();
            if (died.dimension() == Level.OVERWORLD || !(World.mcc$wrap(died) instanceof WorldServer ws)) return;
            WorldProvider provider = World.mcc$get$provider(ws);
            if (provider == null) return;
            // another version's or a modern mod's dimension: the plain provider standing in for it has no say
            if (org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.idOf(died.dimension().location()) == null && provider.getClass().getName().startsWith("legacyconnector.")) return;
            ServerLevel target = died;
            if (!provider.canRespawnHere()) {
                var player = EntityBridge.wrap(sp);
                int dim = player instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP mp ? provider.getRespawnDimension(mp) : 0;
                target = DimensionBridge.level(died.getServer(), dim);
                if (target == null) return;
            }
            // the layer already lands a death without a bed in the dimension it happened in; only a different answer needs a transition
            if (target == original.newLevel()) return;
            net.minecraft.core.BlockPos spot = LegacySpawn1710.playerSpot(target, sp);
            if (spot == null) spot = EntityBridge.safeSpot(target, target.getSharedSpawnPos());
            e.setDimensionTransition(new DimensionTransition(target, Vec3.atBottomCenterOf(spot), Vec3.ZERO, target.getSharedSpawnAngle(), 0.0F,
                    original.missingRespawnBlock(), original.postDimensionTransition()));
        } catch (Throwable t) {
            if (failures++ < 3) LOG.warn("A world provider's respawn rules failed; the player respawns at the world spawn", t);
        }
    }
}
