package org.kylebeep.legacyconnector.core.input;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * A key of the game that an old mod put a binding of its own in place of ({@code gameSettings.keyBindSneak = new ToggledKey(...)}). The old game read the field
 * each tick and asked what stood there; the game asks its own mapping, which is given the answers of the mod's binding before the tick reads it, and what the
 * player's hand says once the mod gives the key back. Client, render thread.
 */
public final class ReplacedKeys {
    private ReplacedKeys() {}

    /** How often the game asks {@code isPressed} in a tick: never (keys that are held), once, or until it says no. */
    public enum Presses { NONE, ONCE, ALL }

    /** The mappings that last answered for a mod's binding, and which version's options the binding stands in: each version looks at its own every tick. */
    private static final Map<KeyMapping, Class<?>> TAKEN = new WeakHashMap<>();

    /** {@code own} takes over what a mod's binding answers. {@code version}: who asks, a class of its own for each version of the game. */
    public static void ask(Class<?> version, BooleanSupplier held, BooleanSupplier pressed, KeyMapping own, Presses presses, boolean playing) {
        TAKEN.put(own, version);
        hold(own, held.getAsBoolean());
        if (presses == Presses.NONE) return;
        int count = 0;
        // a binding that always says yes would have hung the old game
        if (playing) while (count < (presses == Presses.ONCE ? 1 : 100) && pressed.getAsBoolean()) count++;
        KeyRepeats.set(own, count);
    }

    /**
     * The game's own binding stands in the field: a mapping that answered for a mod's of this version until now is as the player holds it, any other stays as
     * it is.
     */
    public static void own(Class<?> version, KeyMapping own, boolean playing) {
        own(version, own, playing, ReplacedKeys::byHand);
    }

    static void own(Class<?> version, KeyMapping own, boolean playing, Predicate<KeyMapping> byHand) {
        // while a screen is open the game's keys answer no whatever they hold, so they are given back after it
        if (!playing || !TAKEN.remove(own, version)) return;
        own.setDown(false);
        hold(own, byHand.test(own));
    }

    private static void hold(KeyMapping own, boolean down) {
        if (own.isDown() == down) return;
        own.setDown(down);
        if (own.isDown() != down) own.setDown(true); // sneaking and sprinting set to toggle: a press turns it over
    }

    private static boolean byHand(KeyMapping own) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getWindow() == null) return false;
        long window = mc.getWindow().getWindow();
        InputConstants.Key key = own.getKey();
        return switch (key.getType()) {
            case MOUSE -> MouseButtons.down(window, key.getValue());
            case KEYSYM -> key.getValue() != InputConstants.UNKNOWN.getValue() && InputConstants.isKeyDown(window, key.getValue());
            default -> false;
        };
    }
}
