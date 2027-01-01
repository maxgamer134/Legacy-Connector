package org.kylebeep.legacyconnector.core.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MixinTargetCompat;

/** Old end portals had no cooldown: an entity an old mod held back is asked again in the next tick. */
class EndPortalAsksTest {
    private static final int WAIT = 300;
    private ArmorStand stand;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    @BeforeEach
    void inThePortal() throws ReflectiveOperationException {
        stand = new ArmorStand(EntityType.ARMOR_STAND, BlocksLevel.of(Map.of()));
        stand.setPortalCooldown(WAIT);
    }

    private int waitAfter(Object portal, Supplier<Entity> move) {
        handlePortal(portal, stand, () -> null, false, move);
        return stand.getPortalCooldown();
    }

    /** The game's {@code Entity.handlePortal} with the layer's three hooks in it. */
    private static Entity handlePortal(Object portal, Entity entity, Supplier<Object> lookup, boolean withinLevel, Supplier<Entity> move) {
        EndPortalAsks.destination(portal, entity, lookup, lookup::get);
        Entity out = EndPortalAsks.move(entity, withinLevel, move);
        EndPortalAsks.finish(entity);
        return out;
    }

    /** An anchor with four charges, a player asked for 20 ticks, and the game's lookup, which takes a charge unless it is told to keep it. */
    private int chargesAfter20Ticks(boolean anchor, Supplier<Entity> move) {
        int[] charges = {4};
        for (int tick = 0; tick < 20; tick++) {
            stand.setPortalCooldown(WAIT);
            handlePortal(Blocks.END_PORTAL, stand, () -> EndPortalAsks.wayOut(stand, false, anchor, keep -> {
                if (!keep) charges[0]--;
                return null;
            }), false, move);
        }
        return charges[0];
    }

    private Entity event(boolean allowed) {
        EndPortalAsks.answered(stand, allowed);
        return null;
    }

    @Test
    void aRefusedWayOutTakesNoChargeHoweverOftenItIsAsked() {
        assertEquals(4, chargesAfter20Ticks(true, () -> {
            EndPortalAsks.oldModRefused(stand);
            return event(false);
        }));
        assertEquals(4, chargesAfter20Ticks(true, () -> {
            EndPortalAsks.oldModAsked(); // a handler that cancels before the event
            return null;
        }));
    }

    @Test
    void aJourneyThatHappensTakesOneChargeEach() {
        assertEquals(-16, chargesAfter20Ticks(true, () -> event(true)));
        assertEquals(-16, chargesAfter20Ticks(true, () -> event(false)), "a 1.21.1 mod's refusal: as in 1.21.1");
        assertEquals(-16, chargesAfter20Ticks(true, () -> null), "nobody was asked: as in 1.21.1");
        assertEquals(-16, chargesAfter20Ticks(false, () -> event(true)), "a bed: the game's own call, once");
    }

    @Test
    void whatWaitsHappensBeforeTheEntityMoves() {
        var order = new java.util.ArrayList<String>();
        handlePortal(Blocks.END_PORTAL, stand, () -> {
            if (!EndPortalAsks.later(stand, EndPortalAsks.Change.PLATFORM)) order.add("platform");
            return null;
        }, false, () -> {
            order.add("asked");
            event(true);
            order.add("moved");
            return null;
        });
        assertEquals(java.util.List.of("asked", "platform", "moved"), order);
        assertEquals(false, EndPortalAsks.later(stand, EndPortalAsks.Change.PLATFORM), "no journey is under way");
    }

    @Test
    void aDestinationLookedUpTwiceBeforeTheEventTakesOneCharge() {
        int[] charges = {4};
        Supplier<Object> lookup = () -> EndPortalAsks.wayOut(stand, false, true, keep -> {
            if (!keep) charges[0]--;
            return null;
        });
        handlePortal(Blocks.END_PORTAL, stand, lookup, false, () -> {
            lookup.get();
            return event(true);
        });
        assertEquals(3, charges[0]);
    }

    @Test
    void aLookupAfterTheEntityWasLetGoChangesTheWorldItself() {
        var order = new java.util.ArrayList<String>();
        handlePortal(Blocks.END_PORTAL, stand, () -> null, false, () -> {
            event(true);
            order.add(EndPortalAsks.later(stand, EndPortalAsks.Change.PLATFORM) ? "waits" : "at once");
            return null;
        });
        assertEquals(java.util.List.of("at once"), order);
    }

    @Test
    void anotherModsRefusalKeepsTheCooldownThoughAnOldHandlerLookedOn() {
        assertEquals(WAIT, waitAfter(Blocks.END_PORTAL, () -> {
            EndPortalAsks.oldModAsked();
            return event(false);
        }));
        assertEquals(0, waitAfter(Blocks.END_PORTAL, () -> {
            EndPortalAsks.oldModAsked();
            EndPortalAsks.oldModRefused(stand);
            return event(false);
        }));
    }

    @Test
    void aJourneyWithinTheLevelKeepsTheCooldown() {
        handlePortal(Blocks.END_PORTAL, stand, () -> null, true, () -> {
            EndPortalAsks.oldModAsked();
            event(true);
            return stand;
        });
        assertEquals(WAIT, stand.getPortalCooldown());
    }

    @Test
    void aFailureEndsTheJourney() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> handlePortal(Blocks.END_PORTAL, stand, () -> null, false, () -> {
            throw new IllegalStateException();
        }));
        assertEquals(false, EndPortalAsks.later(stand, EndPortalAsks.Change.PLATFORM));
    }

    @Test
    void anOldHandlerThatKeepsTheEntityIsAskedAgain() {
        var transition = new DimensionTransition(null, Vec3.ZERO, Vec3.ZERO, 0, 0, DimensionTransition.DO_NOTHING);
        assertEquals(0, waitAfter(Blocks.END_PORTAL, () -> {
            MixinTargetCompat.destinationLevel(transition);
            return stand;
        }));
    }

    @Test
    void anOldListenerThatRefusesIsAskedAgain() {
        assertEquals(0, waitAfter(Blocks.END_PORTAL, () -> {
            legacyconnector.v1_20_1.ForgeApi1201.eventSetCanceled(new EntityTravelToDimensionEvent(stand, Level.END), true);
            return null;
        }));
    }

    @Test
    void whatNoOldModRefusedKeepsTheCooldown() {
        assertEquals(WAIT, waitAfter(Blocks.END_PORTAL, () -> null));
        assertEquals(WAIT, waitAfter(Blocks.END_PORTAL, () -> {
            new EntityTravelToDimensionEvent(stand, Level.END).setCanceled(true);
            return null;
        }));
    }

    @Test
    void aNetherPortalKeepsItsCooldown() {
        assertEquals(WAIT, waitAfter(Blocks.NETHER_PORTAL, () -> {
            EndPortalAsks.oldModAsked();
            return null;
        }));
        assertEquals(WAIT, waitAfter(null, () -> {
            EndPortalAsks.oldModAsked();
            return null;
        }));
    }

    @Test
    void whoTravelledKeepsTheCooldown() {
        assertEquals(WAIT, waitAfter(Blocks.END_PORTAL, () -> {
            EndPortalAsks.oldModAsked();
            stand.setRemoved(Entity.RemovalReason.CHANGED_DIMENSION);
            return null;
        }));
    }

    @Test
    void anotherEntitysRefusalDoesNotCountAndTheAnswerIsHandedOn() throws ReflectiveOperationException {
        var other = new ArmorStand(EntityType.ARMOR_STAND, BlocksLevel.of(Map.of()));
        assertEquals(WAIT, waitAfter(Blocks.END_PORTAL, () -> {
            EndPortalAsks.oldModRefused(other);
            return null;
        }));
        assertSame(other, handlePortal(Blocks.END_PORTAL, stand, () -> null, false, () -> other));
        EndPortalAsks.oldModAsked(); // no journey under way: nothing happens
        assertEquals(WAIT, stand.getPortalCooldown());
    }

    /** An old mod is told where the end portal led in its version: 1 for 1.12.2 on both sides, the overworld from the End for the later ones. */
    @Test
    void theWayOutOfTheEndNamesTheOldDimension() throws ReflectiveOperationException {
        var inTheEnd = new ArmorStand(EntityType.ARMOR_STAND, BlocksLevel.of(Map.of()));
        org.kylebeep.legacyconnector.Allocated.set(inTheEnd.level(), Level.class, "dimension", Level.END);
        var events = new java.util.ArrayList<EntityTravelToDimensionEvent>();
        handlePortal(Blocks.END_PORTAL, inTheEnd, () -> null, false, () -> {
            var event = new EntityTravelToDimensionEvent(inTheEnd, Level.NETHER);
            var inner = new EntityTravelToDimensionEvent(inTheEnd, Level.NETHER); // a listener sends the entity somewhere else meanwhile
            events.add(event);
            assertEquals(Level.OVERWORLD, asked(event));
            assertEquals(true, EndPortalAsks.throughEndPortal(inTheEnd, event));
            assertEquals(Level.NETHER, asked(inner));
            assertEquals(false, EndPortalAsks.throughEndPortal(inTheEnd, inner));
            return null;
        });
        assertEquals(Level.NETHER, asked(events.getFirst()), "the journey is over");
        EndPortalAsks.mayLeaveEnd(inTheEnd, true, () -> {
            assertEquals(Level.OVERWORLD, asked(new EntityTravelToDimensionEvent(inTheEnd, Level.NETHER)));
            return true;
        });
        // into the End, and a nether portal
        handlePortal(Blocks.END_PORTAL, stand, () -> null, false, () -> {
            assertEquals(Level.END, asked(new EntityTravelToDimensionEvent(stand, Level.END)));
            return null;
        });
        handlePortal(Blocks.NETHER_PORTAL, inTheEnd, () -> null, false, () -> {
            assertEquals(Level.NETHER, asked(new EntityTravelToDimensionEvent(inTheEnd, Level.NETHER)));
            return null;
        });
    }

    /** {@code event.getDimension()} as a 1.16.5 mod's translated code calls it. */
    private static Object asked(EntityTravelToDimensionEvent event) {
        return org.kylebeep.legacyconnector.loader.transform.OneCall1201.forge("1.16.5", "net/neoforged/neoforge/event/entity/EntityTravelToDimensionEvent", "getDimension",
                "()Lnet/minecraft/resources/ResourceKey;", event);
    }

    /** What happens to a player who leaves the End: {@code answer} is what the event does, true in the result when the credits are shown. */
    private boolean credits(boolean oldModsListen, java.util.function.BooleanSupplier answer) {
        return EndPortalAsks.mayLeaveEnd(stand, oldModsListen, answer);
    }

    @Test
    void anOldModKeepsAPlayerInTheEnd() {
        assertEquals(false, credits(true, () -> {
            assertEquals(true, EndPortalAsks.leavesEnd(stand));
            EndPortalAsks.oldModRefused(stand);
            return false;
        }));
        assertEquals(false, EndPortalAsks.leavesEnd(stand));
        // refused and taken back by a later listener
        assertEquals(true, credits(true, () -> {
            EndPortalAsks.oldModRefused(stand);
            return true;
        }));
        assertEquals(true, credits(true, () -> true));
    }

    @Test
    void whatAModernModRefusesDoesNotKeepThePlayer() {
        assertEquals(true, credits(true, () -> false));
    }

    @Test
    void withoutOldModsNobodyIsAsked() {
        assertEquals(true, credits(false, () -> {
            throw new AssertionError("the event was posted");
        }));
    }

    /** The refusal comes through the event of a 1.13.2 to 1.20.1 mod. */
    @Test
    void theCanceledEventOfAnOldModCounts() {
        assertEquals(false, credits(true, () -> {
            var event = new EntityTravelToDimensionEvent(stand, Level.OVERWORLD);
            legacyconnector.v1_20_1.ForgeApi1201.eventSetCanceled(event, true);
            return !event.isCanceled();
        }));
    }
}
