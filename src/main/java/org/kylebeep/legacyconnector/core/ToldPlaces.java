package org.kylebeep.legacyconnector.core;

import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.world.entity.Entity;

/** Where the server last said an entity is. Client. */
public final class ToldPlaces {
    private ToldPlaces() {}

    /**
     * The place a packet that only turns an entity moves it to. Old clients always took the server's last place. 1.21.1 asks the entity for the end of
     * its way ({@code own}), which an old entity with a {@code setPositionAndRotationDirect} of its own keeps in its own fields: the answer was where it
     * is drawn now, and it stopped there, short of the server's place.
     */
    public static double told(Entity entity, Direction.Axis axis, double own) {
        return entity instanceof SolidBoxes.Owner ? entity.getPositionCodec().getBase().get(axis) : own;
    }

    /** A packet about an entity the player here steers moves nothing, but the next one counts from the place it tells, as old clients counted. */
    public static void whileSteered(Entity entity, ClientboundMoveEntityPacket packet) {
        if (entity instanceof SolidBoxes.Owner && packet.hasPosition()) {
            var told = entity.getPositionCodec();
            told.setBase(told.decode(packet.getXa(), packet.getYa(), packet.getZa()));
        }
    }
}
