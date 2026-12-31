package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.invoke.MethodHandle;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.ITeleporter;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.DimensionTransition;

/**
 * Forge 1.20.1's portals moved an entity through {@code changeDimension(level, teleporter)}, so a mod's override decided what happened (a pet that stays
 * with its owner answers null). 1.21.1 calls {@code changeDimension(DimensionTransition)}: an entity with such an override is asked first, with a teleporter
 * that holds the portal's transition for its super call.
 */
public final class PortalOverride1201 {
    private PortalOverride1201() {}

    private static final ClassValue<Optional<MethodHandle>> OWN =
            OwnMethods1201.own("changeDimension", Entity.class, ServerLevel.class, ITeleporter.class);

    /** The portal's journey as a teleporter. */
    static final class Arrival implements ITeleporter {
        final DimensionTransition transition;

        Arrival(DimensionTransition transition) {
            this.transition = transition;
        }

        @Override
        public LegacyPortalInfo getPortalInfo(Entity entity, ServerLevel destWorld, Function<ServerLevel, LegacyPortalInfo> defaultPortalInfo) {
            return new LegacyPortalInfo(transition.pos(), transition.speed(), transition.yRot(), transition.xRot());
        }

        @Override
        public boolean isVanilla() {
            return true;
        }
    }

    /** {@code vanilla} unless the entity's own override has to be asked about a journey to another level. */
    public static Entity travel(Entity entity, DimensionTransition transition, Supplier<Entity> vanilla) {
        if (transition.newLevel() == entity.level()) return vanilla.get();
        return (Entity) ask(entity, transition.newLevel(), () -> new Arrival(transition), vanilla);
    }

    /** The answer of the traveller's own override (null: it stays), or {@code vanilla}'s when it has none. */
    static Object ask(Object traveller, Object level, Supplier<Object> teleporter, Supplier<?> vanilla) {
        Optional<MethodHandle> own = OWN.get(traveller.getClass());
        return own.isEmpty() ? vanilla.get() : OwnMethods1201.invoke(own.get(), traveller, level, teleporter.get());
    }
}
