package org.kylebeep.legacyconnector.v1_12_2.entity;

import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraftforge.common.util.ITeleporter;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.portal.DimensionTransition;
import org.kylebeep.legacyconnector.core.degraded.LegacyCall;
import org.kylebeep.legacyconnector.core.entity.PortalJourney;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/** 1.12.2's portals sent an entity by its own {@code changeDimension}, which calls Forge's form with a teleporter: a mod's that declares one is asked ({@link PortalJourney}). */
public final class PortalTravel1122 {
    private PortalTravel1122() {}

    /** The portal would take {@code modern} away now. True when its mod's class was asked: the game does no more. */
    public static boolean asked(Object portal, ServerLevel from, net.minecraft.world.entity.Entity modern, Supplier<DimensionTransition> destination) {
        Entity legacy = EntityBridge1122.existing(modern);
        if (legacy == null || !Hosts1122.overrides(legacy.getClass(), "changeDimension", int.class)
                && !Hosts1122.overrides(legacy.getClass(), "changeDimension", int.class, ITeleporter.class)) return false;
        return PortalJourney.asked(portal, from, modern, destination, dimension -> {
            try {
                legacy.changeDimension(dimension);
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("changeDimension", legacy, e, null);
            }
        });
    }

    /** {@code Entity.changeDimension} of the game itself: what came of it when it was the portal's journey. With a mod's teleporter it is one of the mod's own. */
    public static PortalJourney.Arrived onward(Entity legacy, int dimension, ITeleporter teleporter) {
        return teleporter == null || teleporter.isVanilla() ? PortalJourney.onward(legacy.mcc$entity, dimension) : null;
    }
}
