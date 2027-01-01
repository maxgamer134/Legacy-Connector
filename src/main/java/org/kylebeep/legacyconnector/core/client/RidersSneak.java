package org.kylebeep.legacyconnector.core.client;

import java.lang.ref.WeakReference;
import net.minecraft.client.player.Input;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;

/**
 * The sneak key of a riding player. The game clears {@code shiftKeyDown} at the end of the rider's tick ({@code LocalPlayer.rideTick}); 1.7.10 and 1.12.2
 * left {@code movementInput.sneak} as the key was until it was read again, so a mod's vehicle that asked in its own tick saw it held.
 */
public final class RidersSneak {
    private RidersSneak() {}

    /** The input whose sneak key was down when a riding player's keys were last read. */
    private static WeakReference<Input> down;

    public static void register(IEventBus bus) {
        bus.addListener(EventPriority.LOWEST, RidersSneak::onInput);
    }

    /** The keys were read just now, once a tick. */
    public static void onInput(MovementInputUpdateEvent e) {
        down = e.getInput().shiftKeyDown && e.getEntity().isPassenger() ? new WeakReference<>(e.getInput()) : null;
    }

    /** What the old {@code movementInput.sneak} was. */
    public static boolean held(Input input) {
        return input.shiftKeyDown || down != null && down.refersTo(input);
    }

    /** Old code writes {@code movementInput.sneak}. */
    public static void set(Input input, boolean sneak) {
        input.shiftKeyDown = sneak;
        if (!sneak && down != null && down.refersTo(input)) down = null;
    }
}
