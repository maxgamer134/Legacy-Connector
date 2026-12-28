package org.kylebeep.legacyconnector.core;

import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.feature.EndPlatformFeature;

/**
 * A dimension change of the shims (Minecraft 1.12.2 and older): the traveller moves first, then the mod's teleporter places it. The modern game asks an event
 * that may refuse the move, and says so to nobody when it moves a player; a teleporter that ran all the same put the player at the target's coordinates in the
 * level it had never left.
 */
public final class LegacyTravel {
    private LegacyTravel() {}

    /**
     * Moves the traveller and has it placed.
     *
     * @param level the level an entity is in
     * @param move the one move; answers the traveller there (a copy, unless it is a player), or null
     * @param place the teleporter, null for none; not called when the traveller did not arrive
     * @param sync tells the client where the traveller is, also when the teleporter failed
     * @return the traveller in the target level, null when it is not there
     */
    public static <E, L> E go(L target, Function<E, L> level, Supplier<E> move, Consumer<E> place, Consumer<E> sync) {
        E arrived = move.get();
        if (arrived == null || level.apply(arrived) != target) return null;
        if (place != null) {
            try {
                place.accept(arrived);
            } finally {
                sync.accept(arrived);
            }
        }
        return arrived;
    }

    /** When a journey ("who -> where") was last reported. */
    private static final java.util.Map<String, Long> REPORTED = new java.util.concurrent.ConcurrentHashMap<>();
    private static final long REPORT_EVERY = 60_000L;

    /** Whether a journey that failed is due for a line in the log: a mod's portal tries again every tick. */
    static boolean report(String journey, long now) {
        Long last = REPORTED.get(journey);
        if (last != null && now - last < REPORT_EVERY) return false;
        if (REPORTED.size() > 256) REPORTED.clear();
        REPORTED.put(journey, now);
        return true;
    }

    /** Says in the log that a traveller did not leave its dimension; the old API tells the mod nothing the player could see. */
    public static void failed(Entity traveller, Object target, String why) {
        if (!report(traveller.getStringUUID() + " -> " + target, System.currentTimeMillis())) return;
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Travel").warn("{} did not travel from {} to dimension {}: {}", traveller.getName().getString(),
                traveller.level().dimension().identifier(), target, why);
    }

    /** Another entity than a player, which arrives as a copy; null when the travel was refused. */
    public static Entity arrived(Entity traveller, ServerLevel target, Entity copy) {
        if (copy == null) failed(traveller, target.dimension().identifier(), REFUSED);
        return copy;
    }

    private static final String REFUSED = "the game or a mod's event handler refused it";

    /**
     * Whether a traveller goes to the End from elsewhere: the old game did not keep the coordinates then but took the place the End's world provider names
     * (100, 50, 0). Kept ones put a traveller over the void between the islands.
     */
    public static boolean entersEnd(Level from, Level target) {
        return target != from && target.dimension() == Level.END;
    }

    /** What the game's own teleporter did in the End: a floor of obsidian under the entrance, and the traveller on it. Not for one that is elsewhere. */
    public static void onEndPlatform(ServerLevel end, Entity traveller, BlockPos entrance) {
        if (traveller.level() != end || !traveller.blockPosition().equals(entrance)) return;
        EndPlatformFeature.createEndPlatform(end, entrance.below(), true);
        traveller.snapTo(entrance.getX() + 0.5D, entrance.getY() - 1.0D, entrance.getZ() + 0.5D, 90.0F, 0.0F);
        tellPlace(traveller);
    }

    /**
     * Tells a player's client where a teleporter put it, as the old transfers ended with {@code setPlayerLocation}; a teleporter only moves the player on
     * the server. That place is also the one the server goes on from, as after the game's own dimension change: a portal is touched in the player's tick,
     * and that tick ends by putting the player back where it last stood by the server's count. It was the arrival before the teleporter ran, at the
     * height of the portal left behind, until the client answered; a world closed before that saved the player in the air.
     */
    public static void tellPlace(Entity traveller) {
        if (!(traveller instanceof ServerPlayer player) || player.connection == null) return;
        player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
        player.connection.resetPosition();
    }

    /**
     * Where a traveller arrives by the two world providers' {@code getMovementFactor} (the nether's is 8): the old game multiplied x and z before the
     * teleporter ran. Not to or from the End, whose entrance is its own.
     */
    public static net.minecraft.world.phys.Vec3 scaled(Level from, Level target, net.minecraft.world.phys.Vec3 at, double fromFactor, double targetFactor) {
        double factor = fromFactor / targetFactor;
        if (from == target || from.dimension() == Level.END || target.dimension() == Level.END) return at;
        return scaled(at, factor);
    }

    /** 1.12.2 kept every such arrival, scaled or not, 16 blocks inside the target world's border (1.7.10 had no border). */
    public static net.minecraft.world.phys.Vec3 inside(net.minecraft.world.level.border.WorldBorder border, net.minecraft.world.phys.Vec3 at) {
        double x = old(at.x, border.getMinX() + 16.0D, border.getMaxX() - 16.0D), z = old(at.z, border.getMinZ() + 16.0D, border.getMaxZ() - 16.0D);
        return x == at.x && z == at.z ? at : new net.minecraft.world.phys.Vec3(x, at.y, z);
    }

    /** The old clamp: the lower bound wins in a border narrower than the margin. */
    private static double old(double value, double min, double max) {
        return value < min ? min : value > max ? max : value;
    }

    static net.minecraft.world.phys.Vec3 scaled(net.minecraft.world.phys.Vec3 at, double factor) {
        if (factor == 1.0D || !(factor > 0.0D) || Double.isInfinite(factor)) return at;
        return new net.minecraft.world.phys.Vec3(net.minecraft.util.Mth.clamp(at.x * factor, -29999872.0D, 29999872.0D), at.y,
                net.minecraft.util.Mth.clamp(at.z * factor, -29999872.0D, 29999872.0D));
    }

    /** The move of a player; one that is refused leaves the player on what it rides. */
    public static ServerPlayer move(ServerPlayer player, ServerLevel target, double x, double y, double z) {
        var vehicle = player.getVehicle();
        player.teleportTo(target, x, y, z, player.getYRot(), player.getXRot());
        if (player.level() == target) return player;
        if (vehicle != null && !vehicle.isRemoved() && !player.isPassenger()) player.startRiding(vehicle, true);
        failed(player, target.dimension().identifier(), REFUSED);
        return null;
    }
}
