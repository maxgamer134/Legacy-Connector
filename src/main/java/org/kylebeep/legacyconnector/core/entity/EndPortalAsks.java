package org.kylebeep.legacyconnector.core.entity;

import java.util.EnumSet;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EndPortalBlock;
import net.neoforged.neoforge.common.CommonHooks;
import org.kylebeep.legacyconnector.core.LegacyMods;

/**
 * An end portal asks an entity that an old mod held back again in the next tick.
 *
 * <p>Up to 1.20.1 the end portal block called {@code changeDimension} in every tick an entity touched it, without a portal cooldown. 1.21.1 starts the cooldown
 * before the one call, and standing in the portal renews it: a mod that lets the player go only after a cutscene or once a condition is met was never asked
 * again. The cooldown is dropped only when an old mod kept the entity; what a 1.21.1 mod refuses, and nether portals (which had the cooldown before, too), are
 * left as they are.</p>
 *
 * <p>1.21.1 also looks the destination up before anybody is asked, and that lookup changes the world: it rebuilds the End platform, and the way out of the
 * End takes a charge from the player's respawn anchor. 1.20.1 did both only once the event had let the entity go. During an end portal's journey they wait
 * for that ({@link #later}); a journey an old mod refuses changes nothing, however often it is asked. Then the destination is looked up once more and that
 * lookup changes the world: the calls themselves cannot be kept, a hook's operation and what other hooks on it take from the method end with the lookup.</p>
 */
public final class EndPortalAsks {
    private EndPortalAsks() {}

    /** What a lookup changes in the world. */
    public enum Change { PLATFORM, CHARGE }

    private static final class Journey {
        final Entity entity;
        final Level from;
        final Journey outer;
        /** The lookup once more. */
        final Runnable again;
        /** What the lookups before the event left out; however many there were, one more makes up for them. */
        final Set<Change> waiting = EnumSet.noneOf(Change.class);
        /** What waited has happened: a later lookup of the same journey changes the world itself. */
        boolean settled;
        /** An old mod's handler of {@code changeDimension} ran; its listener refused. */
        boolean oldAsked, oldRefused;
        /** The event let the entity go; somebody who is no old mod refused. */
        boolean allowed, otherRefused;
        boolean withinLevel;
        /** The event that asks about this journey: the first one for the entity. A journey a listener starts meanwhile has an event of its own. */
        Object event;

        Journey(Entity entity, Journey outer, Runnable again) {
            this.again = again;
            this.entity = entity;
            this.from = entity.level();
            this.outer = outer;
        }

        boolean keptByOldMod() {
            if (entity.isRemoved() || entity.level() != from) return false;
            return oldRefused || oldAsked && !otherRefused && !(allowed && withinLevel);
        }

        void settle() {
            if (settled) return;
            settled = true;
            if (!waiting.isEmpty()) again.run();
        }
    }

    private static final ThreadLocal<Journey> CURRENT = new ThreadLocal<>();

    private static Journey of(Entity entity) {
        Journey journey = CURRENT.get();
        return journey != null && journey.entity == entity ? journey : null;
    }

    private static void leave(Journey journey) {
        if (journey.outer == null) CURRENT.remove();
        else CURRENT.set(journey.outer);
    }

    /** The game's {@code getPortalDestination} call: an end portal's journey starts here. {@code portal} is the game's portal object; {@code again} makes the call anew. */
    public static <T> T destination(Object portal, Entity entity, Supplier<T> game, Runnable again) {
        if (!(portal instanceof EndPortalBlock)) return game.get();
        CURRENT.set(new Journey(entity, CURRENT.get(), again));
        return guarded(entity, game);
    }

    /** The game's {@code changeDimension} call. {@code withinLevel}: the destination is in the entity's own level. */
    public static <T> T move(Entity entity, boolean withinLevel, Supplier<T> game) {
        Journey journey = of(entity);
        if (journey == null) return game.get();
        journey.withinLevel = withinLevel;
        return guarded(entity, game);
    }

    private static <T> T guarded(Entity entity, Supplier<T> game) {
        try {
            return game.get();
        } catch (RuntimeException | Error e) {
            Journey journey = of(entity);
            if (journey != null) leave(journey);
            throw e;
        }
    }

    /** Whether what the lookup would change in the world now is left out: true when it waits until the entity is let go, false when no end portal's journey is under way or its entity has been let go. */
    public static boolean later(Entity entity, Change kind) {
        Journey journey = of(entity);
        if (journey == null || journey.settled) return false;
        journey.waiting.add(kind);
        return true;
    }

    /**
     * The way out of the End. {@code game} looks the respawn place up; its argument is whether a respawn anchor keeps its charge. With an anchor it is asked
     * without taking the charge, and the lookup that takes it waits.
     */
    public static <T> T wayOut(Entity player, boolean keepsCharge, boolean anchor, Function<Boolean, T> game) {
        if (keepsCharge || !anchor || !later(player, Change.CHARGE)) return game.apply(keepsCharge);
        return game.apply(true);
    }

    /** The answer of the event that asks whether the entity may go. */
    public static void answered(Entity entity, boolean allowed) {
        Journey journey = of(entity);
        if (journey == null) return;
        journey.allowed = allowed;
        journey.otherRefused = !allowed && !journey.oldRefused;
        if (!journey.oldRefused || allowed) journey.settle();
    }

    /** The end of the game's portal handling for this entity. */
    public static void finish(Entity entity) {
        Journey journey = of(entity);
        if (journey == null) return;
        try {
            if (journey.keptByOldMod()) entity.setPortalCooldown(0);
            // nobody was asked at all (the level is closed, or a 1.21.1 mod's own way): as in 1.21.1
            if (!journey.oldAsked && !journey.oldRefused) journey.settle();
        } finally {
            leave(journey);
        }
    }

    /** An old mod's handler of {@code changeDimension} is asked about the journey under way; does nothing outside of an end portal's. */
    public static void oldModAsked() {
        Journey journey = CURRENT.get();
        if (journey != null) journey.oldAsked = true;
    }

    /** A player in the End who is about to see the credits, while the event asks. */
    private static final class Leaving {
        final Entity player;
        boolean refused;
        Object event;

        Leaving(Entity player) {
            this.player = player;
        }
    }

    private static final ThreadLocal<Leaving> LEAVING = new ThreadLocal<>();

    /**
     * Whether the player may leave the End through the credits. Forge asked its event about that journey like about any other; 1.21.1 shows the credits without
     * asking anybody. Only an old mod's refusal counts, and the event is posted only where old mods can hear it: 1.21.1 mods never decided this.
     */
    public static boolean mayLeaveEnd(ServerPlayer player) {
        return mayLeaveEnd(player, oldModsListen(), () -> CommonHooks.onTravelToDimension(player, Level.OVERWORLD));
    }

    static boolean mayLeaveEnd(Entity player, boolean oldModsListen, BooleanSupplier event) {
        if (!oldModsListen) return true;
        Leaving outer = LEAVING.get();
        Leaving leaving = new Leaving(player);
        LEAVING.set(leaving);
        try {
            return event.getAsBoolean() || !leaving.refused;
        } finally {
            if (outer == null) LEAVING.remove();
            else LEAVING.set(outer);
        }
    }

    /** Whether the event under way is the one {@link #mayLeaveEnd(ServerPlayer)} posts for this entity. */
    public static boolean leavesEnd(Entity entity) {
        Leaving leaving = LEAVING.get();
        return leaving != null && leaving.player == entity;
    }

    /** Whether the event asks about a journey through an end portal, the way out of the End through the credits included. */
    public static boolean throughEndPortal(Entity entity, Object event) {
        if (leavesEnd(entity)) {
            Leaving leaving = LEAVING.get();
            if (leaving.event == null) leaving.event = event;
            return leaving.event == event;
        }
        Journey journey = of(entity);
        if (journey == null) return false;
        if (journey.event == null) journey.event = event;
        return journey.event == event;
    }

    /**
     * {@code EntityTravelToDimensionEvent.getDimension()} for a mod of 1.13.2 to 1.20.1: the end portal in the End led to the overworld then, and the respawn
     * place was looked for afterwards. 1.21.1 names the level of the respawn place at once (the Nether for a player with a respawn anchor).
     */
    public static net.minecraft.resources.ResourceKey<Level> dimensionAsked(net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent event) {
        return event.getEntity().level().dimension() == Level.END && throughEndPortal(event.getEntity(), event) ? Level.OVERWORLD : event.getDimension();
    }

    /** Mods of 1.13.2 to 1.20.1 listen to the game's event itself, those of 1.12.2 through the layer's; 1.7.10 had no such event. */
    private static boolean oldModsListen() {
        if (!org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.modIds().isEmpty()) return true;
        for (var mod : LegacyMods.all()) if ("1.12.2".equals(LegacyMods.family(mod.version))) return true;
        return false;
    }

    /** An old mod's listener refused this entity's journey. */
    public static void oldModRefused(Entity entity) {
        if (leavesEnd(entity)) LEAVING.get().refused = true;
        Journey journey = of(entity);
        if (journey != null) journey.oldRefused = true;
    }
}
