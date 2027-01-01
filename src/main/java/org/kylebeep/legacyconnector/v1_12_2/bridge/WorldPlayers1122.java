package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.WorldProvider;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.slf4j.LoggerFactory;

/**
 * {@code WorldProvider.onPlayerAdded} and {@code onPlayerRemoved}: 1.9 to 1.12.2 told a world's provider of the players who came into it and left it
 * (the End's own adds them to its dragon fight). A mod's provider overrides them for its boss bars and what it keeps per visitor.
 */
public final class WorldPlayers1122 {
    private WorldPlayers1122() {}

    static void register(IEventBus bus) {
        bus.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer player) tell(player.serverLevel(), player, true);
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer player) tell(player.serverLevel(), player, false);
        });
        bus.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer player)) return;
            tell(player.server.getLevel(e.getFrom()), player, false);
            tell(player.server.getLevel(e.getTo()), player, true);
        });
        // a death that ends in another dimension posts no dimension change
        bus.addListener((PlayerEvent.Clone e) -> {
            if (!(e.getEntity() instanceof ServerPlayer player) || !(e.getOriginal() instanceof ServerPlayer before)
                    || before.serverLevel() == player.serverLevel()) return;
            tell(before.serverLevel(), before, false);
            tell(player.serverLevel(), player, true);
        });
    }

    private static void tell(ServerLevel level, ServerPlayer player, boolean added) {
        if (level == null || !(EntityBridge1122.wrap(player) instanceof EntityPlayerMP legacy)) return;
        tell(World.mcc$get$provider(WorldBridge1122.wrap(level)), legacy, added);
    }

    static void tell(WorldProvider provider, EntityPlayerMP player, boolean added) {
        if (provider == null) return;
        try {
            if (added) provider.onPlayerAdded(player);
            else provider.onPlayerRemoved(player);
        } catch (RuntimeException | LinkageError e) {
            LoggerFactory.getLogger("LegacyConnector/WorldNotes").error("The world provider {} failed on a player coming or going", provider.getClass().getName(), e);
        }
    }
}
