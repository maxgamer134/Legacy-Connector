package org.kylepitcock.legacyconnector.v1_12_2.bridge;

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
        org.kylepitcock.legacyconnector.v1_12_2.compat.StructureMarkers1122.register(bus);
        bus.addListener((LevelTickEvent.Post e) -> {
            if (!(e.getLevel() instanceof ServerLevel level) || (level.getGameTime() % 20L) != 0L) return;
            try {
                if (WorldBridge1122.wrap(level) instanceof WorldServer ws) ws.mcc$removeStalePortals(level.getGameTime());
            } catch (Throwable t) {
                if (failures++ < 3) LOG.warn("A teleporter's removeStalePortalLocations failed", t);
            }
        });
    }

    private static void onRespawnPosition(PlayerRespawnPositionEvent e) {
        try {
            if (!(e.getEntity() instanceof ServerPlayer sp) || e.isFromEndFight()) return;
            DimensionTransition original = e.getDimensionTransition();
            if (sp.getRespawnPosition() != null && !original.missingRespawnBlock()) return;
            ServerLevel died = sp.serverLevel();
            if (died.dimension() == Level.OVERWORLD || !(WorldBridge1122.wrap(died) instanceof WorldServer ws)) return;
            WorldProvider provider = World.mcc$get$provider(ws);
            if (provider == null) return;
            ServerLevel target = died;
            if (!provider.canRespawnHere()) {
                var player = EntityBridge1122.wrap(sp);
                int dim = player instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP mp ? provider.getRespawnDimension(mp) : 0;
                target = WorldBridge1122.levelOf(died.getServer(), dim);
                if (target == null) return;
            }
            if (target == original.newLevel()) return;
            var pos = target.getSharedSpawnPos();
            target.getChunk(pos);
            var spot = target.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, pos);
            e.setDimensionTransition(new DimensionTransition(target, Vec3.atBottomCenterOf(spot), Vec3.ZERO, target.getSharedSpawnAngle(), 0.0F,
                    original.missingRespawnBlock(), original.postDimensionTransition()));
        } catch (Throwable t) {
            if (failures++ < 3) LOG.warn("A world provider's respawn rules failed; the player respawns at the world spawn", t);
        }
    }
}
