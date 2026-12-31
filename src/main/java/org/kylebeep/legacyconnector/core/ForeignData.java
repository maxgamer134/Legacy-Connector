package org.kylebeep.legacyconnector.core;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.kylebeep.legacyconnector.core.network.LegacyPayload;

/**
 * Values old mods add to the data watcher of an entity that is not their own (a player, a boat of the game). The old game's tracker sent each change to
 * the players who see the entity and to the player itself, and every value to a player who begins to see it; the modern one knows nothing of them.
 */
public final class ForeignData {
    /** The values one legacy version keeps on its views. */
    public interface Kind {
        /** What changed since the last call; null when nothing did. */
        LegacyPayload changed(Entity entity);

        /** Everything a client that sees the entity anew needs; null when there is nothing. */
        LegacyPayload all(Entity entity);
    }

    private static final List<Kind> KINDS = new CopyOnWriteArrayList<>();
    /** By identity: entities compare by their number, which client and server share. */
    private static final Set<Entity> CHANGED = Collections.newSetFromMap(new com.google.common.collect.MapMaker().weakKeys().makeMap());

    private ForeignData() {}

    public static void add(Kind kind) {
        KINDS.add(kind);
    }

    public static void register(IEventBus game) {
        game.addListener((ServerTickEvent.Post e) -> send());
        game.addListener((PlayerEvent.StartTracking e) -> {
            if (!(e.getEntity() instanceof ServerPlayer player)) return;
            for (Kind kind : KINDS) {
                var all = kind.all(e.getTarget());
                if (all != null) PacketDistributor.sendToPlayer(player, all);
            }
        });
    }

    /** A value on the view of {@code entity} changed; clients keep their changes to themselves. */
    public static void changed(Entity entity) {
        if (entity.level() != null && !entity.level().isClientSide()) CHANGED.add(entity);
    }

    static boolean waits(Entity entity) {
        return CHANGED.contains(entity);
    }

    private static void send() {
        if (CHANGED.isEmpty()) return;
        for (Entity entity : List.copyOf(CHANGED)) {
            if (!entity.isRemoved() && !entity.isAddedToLevel()) continue; // still on its way into the world: nobody knows it yet
            CHANGED.remove(entity);
            if (entity.isRemoved()) continue;
            for (Kind kind : KINDS) {
                var news = kind.changed(entity);
                if (news != null) PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, news);
            }
        }
    }
}
