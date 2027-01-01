package org.kylebeep.legacyconnector.v1_7_10.entity;

import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.DimensionTransition;
import org.kylebeep.legacyconnector.core.degraded.LegacyCall;
import org.kylebeep.legacyconnector.core.entity.EndPortalAsks;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/**
 * 1.7.10's portals of the nether and the End sent an entity by its own {@code travelToDimension}. A mod's entity that refuses there, or goes its own way, is
 * asked; what it hands on to {@code super} is the game's own journey, which the present game works out only then, so nothing is built for one who stays.
 */
public final class PortalTravel1710 {
    private PortalTravel1710() {}

    private record Journey(net.minecraft.world.entity.Entity entity, int dimension, Runnable game) {}

    private static final ThreadLocal<Journey> NOW = new ThreadLocal<>();

    /** The portal would take {@code modern} away now. True when its mod's class was asked: the game does no more. */
    public static boolean asked(Object portal, ServerLevel from, net.minecraft.world.entity.Entity modern, Supplier<DimensionTransition> destination) {
        boolean end = portal == Blocks.END_PORTAL;
        if (!end && portal != Blocks.NETHER_PORTAL) return false; // a portal of another mod leads where it says
        Entity legacy = EntityBridge.existing(modern);
        if (legacy == null || !LegacyHosts.overrides(legacy.getClass(), "travelToDimension", int.class)) return false;
        var server = from.getServer();
        if (!end) {
            var target = server.getLevel(from.dimension() == Level.NETHER ? Level.OVERWORLD : Level.NETHER);
            if (target == null || !server.isLevelEnabled(target)) return false; // allow-nether=false: nobody was asked
        }
        int dimension = end ? 1 : from.dimension() == Level.NETHER ? 0 : -1;
        go(legacy, modern, dimension, () -> {
            DimensionTransition to = destination.get();
            if (to == null || !server.isLevelEnabled(to.newLevel())) return;
            boolean within = to.newLevel().dimension() == from.dimension();
            if (within || modern.canChangeDimensions(from, to.newLevel())) EndPortalAsks.move(modern, within, () -> modern.changeDimension(to));
        });
        // the portal of the End knew no pause: who stayed was asked again in the next tick
        if (end && !modern.isRemoved() && modern.level() == from) modern.setPortalCooldown(0);
        return true;
    }

    static void go(Entity legacy, net.minecraft.world.entity.Entity modern, int dimension, Runnable game) {
        Journey outer = NOW.get();
        NOW.set(new Journey(modern, dimension, game));
        try {
            legacy.travelToDimension(dimension);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("travelToDimension", legacy, e, null);
        } finally {
            set(outer);
        }
    }

    /** {@code Entity.travelToDimension} of the game itself: true when it was the portal's journey, which was made. */
    public static boolean onward(Entity legacy, int dimension) {
        Journey now = NOW.get();
        if (now == null || now.entity != legacy.mcc$entity || now.dimension != dimension) return false;
        set(null); // what the journey itself asks for is another one
        try {
            now.game.run();
        } finally {
            set(now);
        }
        return true;
    }

    private static void set(Journey journey) {
        if (journey == null) NOW.remove();
        else NOW.set(journey);
    }
}
