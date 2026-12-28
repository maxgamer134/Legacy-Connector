package org.kylebeep.legacyconnector.v1_15_2.migrate;

import legacyconnector.v1_20_1.net.minecraftforge.common.util.ITeleporter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.EndPlatformFeature;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.level.portal.PortalForcer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import org.kylebeep.legacyconnector.v1_20_1.migrate.DimensionTravel1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.Round6Compat;

/**
 * Where a journey of 1.14 and 1.15 ends (Forge 26 to 31: {@code entity.changeDimension(DimensionType[, ITeleporter])}). A teleporter had one method, and the
 * {@code repositionEntity} function it was handed did the game's own placing, for every pair of dimensions: the coordinates times the movement factors
 * (Nether 8, a mod's dimension its own), kept inside the world border; the End's entrance; the world's spawn for an entity that leaves the End; and with
 * {@code true} a nether portal near that place. 1.16 moved all of this into {@code getPortalInfo}, which {@link DimensionTravel1201} serves.
 */
public final class Travel1152 {
    private Travel1152() {}

    /** The journey; {@code teleporter} is null, or the game's own (no {@code ITeleporter} here), for {@code changeDimension(type)}. */
    public static Entity changeDimension(Entity entity, ServerLevel to, ITeleporter teleporter) {
        if (!(entity.level() instanceof ServerLevel from) || entity.isRemoved()) return null;
        if ((Object) teleporter instanceof ITeleporter) {
            return DimensionTravel1201.travel(entity, from, to, teleporter, portal -> arrival(entity, from, to, portal));
        }
        if (entity instanceof ServerPlayer player && from.dimension() == Level.END && to.dimension() == Level.OVERWORLD) {
            if (!CommonHooks.onTravelToDimension(player, Level.OVERWORLD)) return null;
            player.showEndCredits(); // only the game's own teleporter did this
            return player;
        }
        DimensionTransition arrival = arrival(entity, from, to, true);
        return arrival == null ? null : entity.changeDimension(arrival);
    }

    /** What decides the place. */
    enum Place { END_ENTRANCE, WORLD_SPAWN, SCALED }

    /** A player was put on the End's entrance only when coming from the overworld, and on the world's spawn never (that is what the credits do). */
    static Place place(ResourceKey<Level> from, ResourceKey<Level> to, boolean player) {
        if (to == Level.END && (!player || from == Level.OVERWORLD)) return Place.END_ENTRANCE;
        return !player && from == Level.END && to == Level.OVERWORLD ? Place.WORLD_SPAWN : Place.SCALED;
    }

    /** One coordinate in the other dimension: scaled, at least 16 blocks inside its world border. */
    static double scaled(double at, double scale, double borderMin, double borderMax) {
        return Mth.clamp(at * scale, Math.max(-29999872.0, borderMin + 16.0), Math.min(29999872.0, borderMax - 16.0));
    }

    /** {@code repositionEntity.apply(spawnPortal)}: null when the entity stays, because there is no portal for it. */
    static DimensionTransition arrival(Entity entity, ServerLevel from, ServerLevel to, boolean spawnPortal) {
        boolean player = entity instanceof ServerPlayer;
        Vec3 speed = entity.getDeltaMovement();
        float yaw = entity.getYRot(), pitch = entity.getXRot();
        Vec3 at = switch (place(from.dimension(), to.dimension(), player)) {
            case END_ENTRANCE -> ServerLevel.END_SPAWN_POINT.getBottomCenter();
            case WORLD_SPAWN -> to.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, to.getRespawnData().pos()).getBottomCenter();
            case SCALED -> {
                double scale = DimensionType.getTeleportationScale(from.dimensionType(), to.dimensionType());
                WorldBorder border = to.getWorldBorder();
                yield new Vec3(scaled(entity.getX(), scale, border.getMinX(), border.getMaxX()), entity.getY(),
                        scaled(entity.getZ(), scale, border.getMinZ(), border.getMaxZ()));
            }
        };
        if (to.dimension() == Level.END) {
            if (!player) return new DimensionTransition(to, at, speed, yaw, pitch, DimensionTransition.DO_NOTHING);
            // a player stands on a platform made for it, one block lower
            BlockPos feet = BlockPos.containing(at).below();
            EndPlatformFeature.createEndPlatform(to, feet, false);
            return new DimensionTransition(to, feet.getBottomCenter(), Vec3.ZERO, from.dimension() == Level.OVERWORLD ? 90.0F : yaw, 0.0F,
                    DimensionTransition.PLAY_PORTAL_SOUND);
        }
        boolean toSpawn = place(from.dimension(), to.dimension(), player) == Place.WORLD_SPAWN;
        // the game failed with an exception for a traveller that had come through no portal; it arrives without one
        if (spawnPortal && !toSpawn && Round6Compat.portalEntrancePos(entity) != null) {
            LegacyPatternPortalInfo1152 exit = exit(to.getPortalForcer(), entity, BlockPos.containing(at), speed, player);
            if (exit == null) return null;
            at = exit.pos;
            speed = exit.speed;
            yaw += exit.angle;
        }
        return new DimensionTransition(to, at, speed, yaw, pitch, DimensionTransition.PLAY_PORTAL_SOUND);
    }

    /** The place in the portal closest to {@code near}; a player gets a new portal where there is none. */
    private static LegacyPatternPortalInfo1152 exit(PortalForcer forcer, Entity entity, BlockPos near, Vec3 speed, boolean player) {
        Vec3 offset = Portals1152.entranceOffset(entity);
        Direction entered = Portals1152.entranceForwards(entity);
        LegacyPatternPortalInfo1152 exit = Portals1152.findPortal(forcer, near, speed, entered, offset.x, offset.y, player);
        if (exit != null || !player) return exit;
        Direction.Axis along = entity.level().getBlockState(Round6Compat.portalEntrancePos(entity)).getOptionalValue(BlockStateProperties.HORIZONTAL_AXIS)
                .orElse(Direction.Axis.X);
        forcer.createPortal(near, along);
        return Portals1152.findPortal(forcer, near, speed, entered, offset.x, offset.y, true);
    }
}
