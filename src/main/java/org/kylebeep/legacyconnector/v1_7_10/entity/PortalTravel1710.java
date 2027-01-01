package org.kylebeep.legacyconnector.v1_7_10.entity;

import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.portal.DimensionTransition;
import org.kylebeep.legacyconnector.core.degraded.LegacyCall;
import org.kylebeep.legacyconnector.core.entity.PortalJourney;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/** 1.7.10's portals sent an entity by its own {@code travelToDimension}: a mod's that declares it is asked ({@link PortalJourney}). */
public final class PortalTravel1710 {
    private PortalTravel1710() {}

    /** The portal would take {@code modern} away now. True when its mod's class was asked: the game does no more. */
    public static boolean asked(Object portal, ServerLevel from, net.minecraft.world.entity.Entity modern, Supplier<DimensionTransition> destination) {
        Entity legacy = EntityBridge.existing(modern);
        if (legacy == null || !LegacyHosts.overrides(legacy.getClass(), "travelToDimension", int.class)) return false;
        return PortalJourney.asked(portal, from, modern, destination, dimension -> {
            try {
                legacy.travelToDimension(dimension);
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("travelToDimension", legacy, e, null);
            }
        });
    }

    /** {@code Entity.travelToDimension} of the game itself: true when it was the portal's journey, which was made. */
    public static boolean onward(Entity legacy, int dimension) {
        return PortalJourney.onward(legacy.mcc$entity, dimension) != null;
    }
}
