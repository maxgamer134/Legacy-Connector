package org.kylebeep.legacyconnector.core.input;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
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

    /** What the bindings of mods say that stand in the place of one key of the game: each version looks at its own options in every tick, one after the other. */
    private static final class Taken {
        /** The last answer of each version whose options hold a mod's binding. */
        final Map<Class<?>, Boolean> held = new HashMap<>();
        /** Who was asked in this round; the round ends when one is asked again. */
        final Set<Class<?>> asked = new HashSet<>();
        /** The presses the player made, and those the game is given. */
        int made, given;

        /**
         * A binding that only repeats the player's hand undoes nobody's answer: one that says something else counts. Two that do say the same, there are
         * only yes and no.
         */
        boolean answer(boolean hand) {
            return held.containsValue(!hand) != hand;
        }
    }

    private static final Map<KeyMapping, Taken> TAKEN = new WeakHashMap<>();

    /** {@code own} takes over what a mod's binding answers. {@code version}: who asks, a class of its own for each version of the game. */
    public static void ask(Class<?> version, BooleanSupplier held, BooleanSupplier pressed, KeyMapping own, Presses presses, boolean playing) {
        ask(version, held, pressed, own, presses, playing, ReplacedKeys::byHand);
    }

    static void ask(Class<?> version, BooleanSupplier held, BooleanSupplier pressed, KeyMapping own, Presses presses, boolean playing, Predicate<KeyMapping> byHand) {
        Taken taken = TAKEN.computeIfAbsent(own, k -> new Taken());
        if (taken.asked.isEmpty() || taken.asked.contains(version)) {
            taken.asked.clear();
            taken.made = taken.given = presses == Presses.NONE ? 0 : KeyRepeats.presses(own);
        }
        taken.asked.add(version);
        boolean hand = playing && byHand.test(own);
        // a binding may ask the game's own one: that says what the player does, not what a mod answered before
        hold(own, hand);
        taken.held.put(version, held.getAsBoolean());
        hold(own, taken.answer(hand));
        if (presses == Presses.NONE) return;
        KeyRepeats.set(own, taken.made);
        int count = 0;
        // a binding that always says yes would have hung the old game
        if (playing) while (count < (presses == Presses.ONCE ? 1 : 100) && pressed.getAsBoolean()) count++;
        if (count != taken.made) taken.given = count;
        KeyRepeats.set(own, taken.given);
    }

    /**
     * The game's own binding stands in the field: a mapping that answered for a mod's of this version until now is as the player holds it, or as a mod of
     * another version still says; any other stays as it is.
     */
    public static void own(Class<?> version, KeyMapping own, boolean playing) {
        own(version, own, playing, ReplacedKeys::byHand);
    }

    static void own(Class<?> version, KeyMapping own, boolean playing, Predicate<KeyMapping> byHand) {
        // while a screen is open the game's keys answer no whatever they hold, so they are given back after it
        Taken taken = playing ? TAKEN.get(own) : null;
        if (taken == null || taken.held.remove(version) == null) return;
        taken.asked.remove(version);
        boolean hand = byHand.test(own);
        if (taken.held.isEmpty()) {
            TAKEN.remove(own);
            own.setDown(false);
        }
        hold(own, taken.answer(hand));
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
