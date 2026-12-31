package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.WorldProvider;
import legacyconnector.v1_12_2.net.minecraft.world.WorldServer;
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

/** 1.12.2 counterpart of the 1.7.10 DimensionHooks1710: provider respawn rules and stale teleporter portals. */
public final class DimensionHooks1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Dimensions");
    private static volatile int failures;

    private DimensionHooks1122() {}

    public static void register(IEventBus bus) {
        bus.addListener(DimensionHooks1122::onRespawnPosition);
        org.kylebeep.legacyconnector.core.SpawnPoints.register(bus, location -> org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122.idOf(location) != null);
        bus.addListener(LegacySpawn1122::onCreateSpawn);
        org.kylebeep.legacyconnector.v1_12_2.compat.StructureMarkers1122.register(bus);
        bus.addListener((LevelTickEvent.Post e) -> {
            if (!(e.getLevel() instanceof ServerLevel level) || !org.kylebeep.legacyconnector.core.WorldRuns.now(level)) return;
            villages(level);
            if ((level.getGameTime() % 20L) != 0L) return;
            try {
                if (WorldBridge1122.wrap(level) instanceof WorldServer ws) ws.mcc$removeStalePortals(level.getGameTime());
            } catch (Throwable t) {
                if (failures++ < 3) LOG.warn("A teleporter's removeStalePortalLocations failed", t);
            }
        });
    }

    private static void villages(ServerLevel level) {
        if (!(WorldBridge1122.wrap(level) instanceof WorldServer world)) return;
        try {
            world.mcc$tickVillages();
        } catch (Throwable t) {
            if (failures++ < 3) LOG.warn("The villages of {} failed to tick", level.dimension().location(), t);
        }
    }

    /**
     * The dimension a mod's {@code recreatePlayerEntity(player, dimension, conqueredEnd)} makes the player anew in: the one it names; without such a world
     * the player's own respawn dimension; where nobody respawns, the one its provider answers. (Read from 1.12.2's bytecode.)
     */
    static int respawnDimension(int asked, java.util.function.IntFunction<WorldProvider> providers, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP player) {
        WorldProvider provider = providers.apply(asked);
        if (provider == null) return player.getSpawnDimension();
        return provider.canRespawnHere() ? asked : provider.getRespawnDimension(player);
    }

    public static ServerPlayer respawn(net.minecraft.server.MinecraftServer server, legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP player, int dimension, boolean conqueredEnd) {
        int id = respawnDimension(dimension, dim -> {
            ServerLevel level = WorldBridge1122.levelOf(server, dim);
            return level == null ? null : World.mcc$get$provider(WorldBridge1122.wrap(level));
        }, player);
        ServerLevel level = WorldBridge1122.levelOf(server, id);
        return org.kylebeep.legacyconnector.core.AskedRespawn.respawn(server.getPlayerList(), player.mcc$serverPlayer(), conqueredEnd,
                level != null ? level : server.overworld(), LegacySpawn1122::playerSpot);
    }

    /** Where the game found no valid bed, anchor or other point: the old game made a player who died in a mod's dimension anew where its provider says; true for such a dimension ({@link org.kylebeep.legacyconnector.core.SpawnPoints}). */
    static boolean ownPoint(PlayerRespawnPositionEvent e, ServerPlayer sp) {
        ServerLevel died = sp.serverLevel();
        if (org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122.idOf(died.dimension().location()) == null || !(WorldBridge1122.wrap(died) instanceof WorldServer ws)) return false;
        WorldProvider provider = World.mcc$get$provider(ws);
        if (provider == null) return false;
        ServerLevel target = died;
        if (!provider.canRespawnHere()) {
            int dim = EntityBridge1122.wrap(sp) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP mp ? provider.getRespawnDimension(mp) : 0;
            target = WorldBridge1122.levelOf(died.getServer(), dim);
        }
        // no such world: the overworld
        org.kylebeep.legacyconnector.core.SpawnPoints.bringTo(e, target != null ? target : died.getServer().overworld(), LegacySpawn1122::playerSpot);
        return true;
    }

    /** The number 1.12.2 mods know a dimension by. */
    public static int number(net.minecraft.server.MinecraftServer server, net.minecraft.resources.ResourceKey<Level> dimension) {
        if (Level.OVERWORLD.equals(dimension)) return 0;
        ServerLevel level = server == null ? null : server.getLevel(dimension);
        if (level != null) return EntityBridge1122.dimensionId(level);
        Integer id = org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122.idOf(dimension.location());
        return id == null ? Integer.MIN_VALUE : id;
    }

    static void onRespawnPosition(PlayerRespawnPositionEvent e) {
        try {
            if (!(e.getEntity() instanceof ServerPlayer sp) || e.isFromEndFight()) return;
            DimensionTransition original = e.getDimensionTransition();
            if (sp.getRespawnPosition() != null && !original.missingRespawnBlock()) return;
            if (ownPoint(e, sp)) return;
            ServerLevel died = sp.serverLevel();
            if (died.dimension() == Level.OVERWORLD || !(WorldBridge1122.wrap(died) instanceof WorldServer ws)) return;
            WorldProvider provider = World.mcc$get$provider(ws);
            if (provider == null) return;
            // another version's or a modern mod's dimension: the plain provider standing in for it has no say
            if (org.kylebeep.legacyconnector.v1_12_2.dimension.Dimensions1122.idOf(died.dimension().location()) == null && provider.getClass().getName().startsWith("legacyconnector.")) return;
            ServerLevel target = died;
            if (!provider.canRespawnHere()) {
                var player = EntityBridge1122.wrap(sp);
                int dim = player instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP mp ? provider.getRespawnDimension(mp) : 0;
                target = WorldBridge1122.levelOf(died.getServer(), dim);
                if (target == null) return;
            }
            if (target == original.newLevel()) return;
            var spot = LegacySpawn1122.playerSpot(target, sp);
            if (spot == null) {
                var pos = target.getSharedSpawnPos();
                target.getChunk(pos);
                spot = target.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, pos);
            }
            e.setDimensionTransition(new DimensionTransition(target, Vec3.atBottomCenterOf(spot), Vec3.ZERO, target.getSharedSpawnAngle(), 0.0F,
                    original.missingRespawnBlock(), original.postDimensionTransition()));
        } catch (Throwable t) {
            if (failures++ < 3) LOG.warn("A world provider's respawn rules failed; the player respawns at the world spawn", t);
        }
    }
}
