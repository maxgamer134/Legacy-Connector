package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.client.entity.EntityClientPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Cow;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** A vehicle of a mod asks {@code movementInput.sneak} in its own tick, after the game took the key from the rider's input (#787). */
class RidersSneakTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static LocalPlayer player(boolean rides) throws ReflectiveOperationException {
        LocalPlayer player = Allocated.of(LocalPlayer.class);
        player.input = new Input();
        if (rides) Allocated.set(player, Entity.class, "vehicle", Allocated.of(Cow.class));
        return player;
    }

    /** The player's tick: the keys are read, and {@code LocalPlayer.rideTick} takes the sneak key at its end. */
    private static void tick(LocalPlayer player, boolean sneak) {
        player.input.shiftKeyDown = sneak;
        RidersSneak.onInput(new MovementInputUpdateEvent(player, player.input));
        if (player.isPassenger()) player.input.shiftKeyDown = false;
    }

    private static boolean of1710(LocalPlayer player) throws ReflectiveOperationException {
        EntityClientPlayerMP legacy = Allocated.of(EntityClientPlayerMP.class);
        Allocated.set(legacy, legacyconnector.v1_7_10.net.minecraft.entity.Entity.class, "mcc$entity", player);
        Allocated.set(legacy, EntityPlayerSP.class, "movementInput", new legacyconnector.v1_7_10.net.minecraft.util.MovementInput());
        legacy.mcc$syncInput();
        return legacy.movementInput.sneak;
    }

    private static boolean of1122(LocalPlayer player) {
        return legacyconnector.v1_12_2.net.minecraft.util.MovementInput.mcc$get$sneak(
                legacyconnector.v1_12_2.net.minecraft.util.MovementInput.mcc$of(player.input));
    }

    @Test
    void aRidersKeyIsSeenWhileItIsDown() throws ReflectiveOperationException {
        LocalPlayer rider = player(true);
        for (boolean down : new boolean[] {true, false, true, true, false}) {
            tick(rider, down);
            assertEquals(down, of1710(rider));
            assertEquals(down, of1122(rider));
            assertFalse(rider.input.shiftKeyDown, "the game's own is left as it is");
        }
    }

    @Test
    void onFootTheGamesOwnCounts() throws ReflectiveOperationException {
        LocalPlayer walker = player(false);
        tick(walker, true);
        assertTrue(of1710(walker));
        walker.input.shiftKeyDown = false;
        assertFalse(of1710(walker));
        assertFalse(of1122(walker));
    }

    @Test
    void anotherPlayersInputIsNotMeantAndAModMayTakeTheKey() throws ReflectiveOperationException {
        LocalPlayer rider = player(true);
        tick(rider, true);
        assertFalse(of1122(player(true)));
        legacyconnector.v1_12_2.net.minecraft.util.MovementInput.mcc$set$sneak(
                legacyconnector.v1_12_2.net.minecraft.util.MovementInput.mcc$of(rider.input), false);
        assertFalse(of1122(rider));
    }

    /** The same through 1.7.10's own input object, which goes back into the game's as a whole. */
    @Test
    void aModMayTakeTheKey1710() throws ReflectiveOperationException {
        LocalPlayer rider = player(true);
        tick(rider, true);
        var from = new legacyconnector.v1_7_10.net.minecraft.util.MovementInput();
        var write = Class.forName(EntityPlayerSP.class.getName() + "$GameInput")
                .getDeclaredMethod("write", legacyconnector.v1_7_10.net.minecraft.util.MovementInput.class, LocalPlayer.class);
        write.setAccessible(true);
        from.sneak = true;
        write.invoke(null, from, rider);
        assertTrue(rider.input.shiftKeyDown);
        from.sneak = false;
        write.invoke(null, from, rider);
        assertFalse(of1710(rider));
        assertFalse(of1122(rider));
    }
}
