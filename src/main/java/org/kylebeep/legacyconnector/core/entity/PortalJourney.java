package org.kylebeep.legacyconnector.core.entity;

import java.util.function.IntConsumer;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.DimensionTransition;

/**
 * Up to 1.12.2 the portals of the nether and the End sent an entity by its own method ({@code travelToDimension}, later {@code changeDimension}). A mod's
 * entity that refuses there, or goes its own way, is asked; what it hands on to {@code super} is the game's own journey, which the present game works out
 * only then, so nothing is built for one who stays.
 */
public final class PortalJourney {
    private PortalJourney() {}

    private record Journey(Entity entity, int dimension, Supplier<Entity> game) {}

    /** What came of the journey: the entity there, null when it stayed. */
    public record Arrived(Entity entity) {}

    private static final ThreadLocal<Journey> NOW = new ThreadLocal<>();

    /**
     * The portal would take {@code modern}, whose mod's class has the method, away now: {@code ask} calls it with the number of the old dimension. False when
     * nobody was asked and the game goes on by itself.
     */
    public static boolean asked(Object portal, ServerLevel from, Entity modern, Supplier<DimensionTransition> destination, IntConsumer ask) {
        boolean end = portal == Blocks.END_PORTAL;
        if (!end && portal != Blocks.NETHER_PORTAL) return false; // a portal of another mod leads where it says
        var server = from.getServer();
        if (!end) {
            var target = server.getLevel(from.dimension() == Level.NETHER ? Level.OVERWORLD : Level.NETHER);
            if (target == null || !server.isLevelEnabled(target)) return false; // allow-nether=false: nobody was asked
        }
        int dimension = end ? 1 : from.dimension() == Level.NETHER ? 0 : -1;
        Journey outer = NOW.get();
        NOW.set(new Journey(modern, dimension, () -> {
            DimensionTransition to = destination.get();
            if (to == null || !server.isLevelEnabled(to.newLevel())) return null;
            boolean within = to.newLevel().dimension() == from.dimension();
            return within || modern.canChangeDimensions(from, to.newLevel()) ? EndPortalAsks.move(modern, within, () -> modern.changeDimension(to)) : null;
        }));
        try {
            ask.accept(dimension);
        } finally {
            set(outer);
        }
        // the portal of the End knew no pause: who stayed was asked again in the next tick
        if (end && !modern.isRemoved() && modern.level() == from) modern.setPortalCooldown(0);
        return true;
    }

    /** The old game's own method: what came of it when it was the portal's journey, which is made here; null when it was none. */
    public static Arrived onward(Entity modern, int dimension) {
        Journey now = NOW.get();
        if (now == null || now.entity != modern || now.dimension != dimension) return null;
        set(null); // what the journey itself asks for is another one
        try {
            return new Arrived(now.game.get());
        } finally {
            set(now);
        }
    }

    private static void set(Journey journey) {
        if (journey == null) NOW.remove();
        else NOW.set(journey);
    }
}
