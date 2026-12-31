package org.kylebeep.legacyconnector.v1_12_2.entity;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/**
 * Forge's {@code Entity.updateBlocked}: the level counted a blocked entity's age and moved it with its vehicle, but did not call its update. A hosted
 * entity asks for itself; the game's entities are asked about only once a mod has blocked one of them.
 */
public final class BlockedUpdates1122 {
    private static boolean listening;

    private BlockedUpdates1122() {}

    public static synchronized void listen(IEventBus game) {
        if (listening) return;
        listening = true;
        game.addListener(BlockedUpdates1122::ticks);
    }

    static void ticks(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof Host1122) && blocks(event.getEntity(), EntityBridge1122.existing(event.getEntity()))) event.setCanceled(true);
    }

    /** Whether the level leaves out this update of the entity. */
    static boolean blocks(net.minecraft.world.entity.Entity modern, Entity legacy) {
        return legacy != null && Entity.mcc$get$updateBlocked(legacy) && !modern.isPassenger();
    }
}
