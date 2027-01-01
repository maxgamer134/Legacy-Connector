package org.kylebeep.legacyconnector.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent.AdvancementEarnEvent;
import org.slf4j.LoggerFactory;

/**
 * A player has earned an advancement that shows nothing (no icon, no title). Forge up to 1.20.1 told mods of every earned advancement; NeoForge only of
 * those with a display, and its own mods expect exactly that, so this goes to the listeners of old mods alone.
 */
public final class EarnedUnseen {
    private record Listener(EventPriority priority, Consumer<AdvancementEarnEvent> call, Object owner) {}

    private static final List<Listener> LISTENERS = new CopyOnWriteArrayList<>();

    private EarnedUnseen() {}

    /** {@code owner}: what {@link #remove} names. */
    public static void add(EventPriority priority, Consumer<AdvancementEarnEvent> call, Object owner) {
        LISTENERS.add(new Listener(priority, call, owner));
    }

    public static void remove(Object owner) {
        LISTENERS.removeIf(l -> l.owner == owner);
    }

    /** Called for every advancement a player completes, after the game has posted its own event if it has one. */
    public static void earned(Player player, AdvancementHolder advancement) {
        if (LISTENERS.isEmpty() || advancement.value().display().isPresent()) return;
        var event = new AdvancementEarnEvent(player, advancement);
        List<Listener> order = new ArrayList<>(LISTENERS);
        order.sort(Comparator.comparingInt(l -> l.priority.ordinal()));
        for (Listener l : order) {
            try {
                l.call.accept(event);
            } catch (RuntimeException | LinkageError e) {
                LoggerFactory.getLogger("LegacyConnector/Advancements").error("A listener failed on the earned advancement {}", advancement.id(), e);
            }
        }
    }
}
