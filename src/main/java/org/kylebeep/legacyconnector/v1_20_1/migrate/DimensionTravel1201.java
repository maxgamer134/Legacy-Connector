package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.function.Function;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.ITeleporter;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.DimensionTransition;

/**
 * Forge's {@code entity.changeDimension(level, teleporter)} (1.14.4 to 1.20.1) on 1.21.1's {@code changeDimension(DimensionTransition)}.
 *
 * <p>Forge asked {@code teleporter.placeEntity(entity, from, to, yaw, reposition)} in the middle of the move: the respawn packet was sent and the player had
 * left the old level before the call, the old entity was removed after it. A teleporter that calls {@code reposition} gets the whole 1.21.1 move there. One
 * that does not (the usual shape of generated mods) places the traveller itself: {@code player.setLevel(to)}, {@code to.addDuringPortalTeleport(player)}. The
 * client was then never told of the new level and the player stayed in both. For such a player the add ({@link #addDuringTeleport}) makes the 1.21.1 move to
 * where the teleporter has put the player; for another entity the original is removed once its copy stands in the new level. The decisions are in
 * {@link TeleporterTravel1201}.</p>
 */
public final class DimensionTravel1201 {
    private DimensionTravel1201() {}

    private static final TeleporterTravel1201<Entity, ServerLevel> TRAVEL = new TeleporterTravel1201<>(new Server());
    private static final TravelEvents1201 EVENTS = new TravelEvents1201();

    public static Entity changeDimension(Entity entity, ServerLevel level, ITeleporter teleporter) {
        // a mod override's super call while a portal moves it: the move the portal had decided
        if ((Object) teleporter instanceof PortalOverride1201.Arrival arrival && arrival.transition.newLevel() == level) {
            return entity.changeDimension(arrival.transition);
        }
        // the game's own PortalForcer, an ITeleporter to Forge and none here (a mod's subclass is one, ForcerTeleporter1201Pass): the vanilla move
        if (!((Object) teleporter instanceof ITeleporter)) return changeDimension(entity, level);
        if (!(entity.level() instanceof ServerLevel from)) return null;
        LegacyPortalInfo asked = teleporter.getPortalInfo(entity, level, destination -> entryPoint(entity, from, destination));
        if (asked == null) return null; // Forge: "return null to abort teleporting"
        return travel(entity, from, level, teleporter, spawnPortal -> transition(level, asked), true);
    }

    /** {@code entity.changeDimension(level)}: the journey through the game's own teleporter; null when it knows no place there for the entity. */
    public static Entity changeDimension(Entity entity, ServerLevel level) {
        if (!(entity.level() instanceof ServerLevel from)) return null;
        DimensionTransition vanilla = MixinTargetCompat.entryPoint(entity, from, level, true);
        if (vanilla.newLevel() == level) return entity.changeDimension(vanilla);
        // the credits: the player has left the level already
        return entity instanceof ServerPlayer player && player.wonGame ? player : null;
    }

    /** The game's own entry point, which a teleporter's {@code getPortalInfo} is handed as a function; null when there is none. */
    private static LegacyPortalInfo entryPoint(Entity entity, ServerLevel from, ServerLevel to) {
        DimensionTransition t = MixinTargetCompat.entryPoint(entity, from, to, false);
        return t.newLevel() == to ? new LegacyPortalInfo(t.pos(), t.speed(), t.yRot(), t.xRot()) : null;
    }

    /**
     * A journey a mod's teleporter places.
     *
     * @param arrival where {@code repositionEntity.apply(spawnPortal)} puts the traveller, null when it stays; asked once, and only when the teleporter calls it
     */
    public static Entity travel(Entity entity, ServerLevel from, ServerLevel level, ITeleporter teleporter, Function<Boolean, DimensionTransition> arrival) {
        return travel(entity, from, level, teleporter, arrival, false);
    }

    /** {@code asksSound}: the teleporter decides about the portal's sound; before Forge 36 it was not asked, and the arrival plays it. */
    private static Entity travel(Entity entity, ServerLevel from, ServerLevel level, ITeleporter teleporter, Function<Boolean, DimensionTransition> arrival, boolean asksSound) {
        java.util.List<Runnable> events;
        Entity placed;
        boolean[] portal = new boolean[1];
        EVENTS.begin(entity);
        try {
            placed = TRAVEL.travel(entity, level, () -> {
                DimensionTransition transition = arrival.apply(portal[0]);
                return transition == null ? null : entity.changeDimension(transition);
            }, reposition -> teleporter.placeEntity(entity, from, level, entity.getYRot(), spawnPortal -> {
                portal[0] = Boolean.TRUE.equals(spawnPortal);
                return reposition.get();
            }));
        } finally {
            events = EVENTS.end();
        }
        // between the placing and the event, as Forge's ServerPlayer.changeDimension did
        if (asksSound && placed instanceof ServerPlayer player && teleporter.playTeleportSound(player, from, level)) {
            player.connection.send(new ClientboundLevelEventPacket(1032, BlockPos.ZERO, 0, false));
        }
        events.forEach(Runnable::run);
        return placed;
    }

    /** Whether the "player changed dimension" event waits for the teleporter that is placing this player ({@link TravelEvents1201}). */
    public static boolean holdChangedEvent(Entity player, Runnable event) {
        return EVENTS.hold(player, event);
    }

    /** {@code level.addDuringPortalTeleport(player)} and {@code addDuringCommandTeleport(player)}. */
    public static void addDuringTeleport(ServerLevel level, ServerPlayer player) {
        TRAVEL.add(level, player);
    }

    private static LegacyPortalInfo here(Entity entity) {
        return new LegacyPortalInfo(entity.position(), entity.getDeltaMovement(), entity.getYRot(), entity.getXRot());
    }

    private static DimensionTransition transition(ServerLevel level, LegacyPortalInfo info) {
        return new DimensionTransition(level, info.pos, info.speed, info.yRot, info.xRot, DimensionTransition.DO_NOTHING);
    }

    private static final class Server implements TeleporterTravel1201.Game<Entity, ServerLevel> {
        @Override
        public boolean isPlayer(Entity entity) {
            return entity instanceof ServerPlayer;
        }

        @Override
        public ServerLevel level(Entity entity) {
            return entity.level() instanceof ServerLevel level ? level : null;
        }

        @Override
        public void setLevel(Entity entity, ServerLevel level) {
            ((ServerPlayer) entity).setServerLevel(level);
        }

        @Override
        public boolean holds(ServerLevel level, Entity entity) {
            return entity instanceof ServerPlayer player ? level.players().contains(player) : level.getEntity(entity.getId()) == entity;
        }

        @Override
        public Entity move(Entity player, ServerLevel to) {
            return player.changeDimension(transition(to, here(player)));
        }

        @Override
        public Runnable putBack(Entity entity) {
            if (!(entity instanceof ServerPlayer player)) return () -> {};
            net.minecraft.world.phys.Vec3 at = player.position();
            float yRot = player.getYRot(), xRot = player.getXRot();
            return () -> {
                if (!at.equals(player.position())) player.connection.teleport(at.x, at.y, at.z, yRot, xRot);
            };
        }

        @Override
        public void add(ServerLevel level, Entity player) {
            level.addDuringTeleport(player);
        }

        @Override
        public boolean allowed(Entity entity, ServerLevel to) {
            return net.neoforged.neoforge.common.CommonHooks.onTravelToDimension(entity, to.dimension());
        }

        @Override
        public void leave(Entity original) {
            original.setRemoved(Entity.RemovalReason.CHANGED_DIMENSION);
        }

        @Override
        public void discard(Entity copy) {
            copy.discard();
        }

        @Override
        public boolean isRemoved(Entity entity) {
            return entity.isRemoved();
        }
    }
}
