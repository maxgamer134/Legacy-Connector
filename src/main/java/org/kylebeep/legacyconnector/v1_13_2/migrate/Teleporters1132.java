package org.kylebeep.legacyconnector.v1_13_2.migrate;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.v1_15_2.migrate.Dims1152;
import org.kylebeep.legacyconnector.v1_15_2.migrate.LegacyDimensionType1152;

/**
 * Forge 25's teleporters (1.13.2): {@code placeEntity(world, entity, yaw)} answered nothing and only put the entity, which the game had moved already, at its
 * place in the new world. Forge 26 gave the method the shape {@code DimensionTravel1201} serves.
 */
public final class Teleporters1132 {
    private Teleporters1132() {}

    /** A mod's {@code ITeleporter} with the 1.13.2 method. */
    public interface Placer {
        void placeEntity(Level world, Entity entity, float yaw);
    }

    /** A mod's subclass of the game's {@code Teleporter}: {@code placeInPortal(entity, yaw)}. */
    public interface PortalPlacer {
        void func_180266_a(Entity entity, float yaw);
    }

    /** {@code entity.changeDimension(DimensionType, ITeleporter)}. */
    public static Entity changeDimension(Entity entity, LegacyDimensionType1152 type, legacyconnector.v1_20_1.net.minecraftforge.common.util.ITeleporter teleporter) {
        Object placer = teleporter;
        if (!(placer instanceof Placer) && !(placer instanceof PortalPlacer)) return Dims1152.changeDimension(entity, type, teleporter);
        if (type == null || !(entity.level() instanceof ServerLevel from)) return null;
        ServerLevel to = from.getServer().getLevel(type.key());
        if (to == null) return null;
        float yaw = entity.getYRot();
        double scale = DimensionType.getTeleportationScale(from.dimensionType(), to.dimensionType());
        // the End has an entrance, whatever the teleporter does then
        Vec3 at = org.kylebeep.legacyconnector.core.LegacyTravel.entersEnd(from, to) ? ServerLevel.END_SPAWN_POINT.getBottomCenter()
                : new Vec3(entity.getX() * scale, entity.getY(), entity.getZ() * scale);
        Entity moved = entity.changeDimension(new DimensionTransition(to, at,
                entity.getDeltaMovement(), yaw, entity.getXRot(), DimensionTransition.DO_NOTHING));
        if (moved == null) return null; // refused
        Vec3 before = moved.position();
        if (placer instanceof Placer p) p.placeEntity(to, moved, yaw);
        else ((PortalPlacer) placer).func_180266_a(moved, yaw);
        // the game sent the player's position after the teleporter; 1.21.1 has sent it before
        if (moved instanceof ServerPlayer player && player.level() == to && !before.equals(player.position())) {
            org.kylebeep.legacyconnector.core.LegacyTravel.tellPlace(player);
        }
        return moved;
    }

    /** {@code playerList.changePlayerDimension(player, DimensionType, ITeleporter)}. */
    public static void changePlayerDimension(net.minecraft.server.players.PlayerList list, ServerPlayer player, LegacyDimensionType1152 type,
            legacyconnector.v1_20_1.net.minecraftforge.common.util.ITeleporter teleporter) {
        changeDimension(player, type, teleporter);
    }
}
