package org.kylebeep.legacyconnector.core.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;

/**
 * The sound engine's walks through its ticking and its waiting sounds. Old mods start, queue and stop sounds from a sound's own update and from the event
 * of a starting sound, which both run in the middle of a walk: the engine goes through what the list held when the walk began. Game thread only.
 */
public final class SoundWalks {
    /** The waiting sound the engine starts right now and takes out of its queue afterwards. */
    private static SoundInstance starting;

    private SoundWalks() {}

    /** The ticking sounds to go through now; one that starts meanwhile ticks from the next time on. */
    public static <T> Iterator<T> ticking(List<T> sounds) {
        return new ArrayList<>(sounds).iterator();
    }

    /** The waiting sounds to go through now; one queued meanwhile stays, one taken out meanwhile is passed over. */
    public static Iterator<Map.Entry<SoundInstance, Integer>> waiting(Set<Map.Entry<SoundInstance, Integer>> queue) {
        starting = null;
        Iterator<Map.Entry<SoundInstance, Integer>> all = new ArrayList<>(queue).iterator();
        return new Iterator<>() {
            private Map.Entry<SoundInstance, Integer> next, last;

            @Override
            public boolean hasNext() {
                starting = null;
                while (next == null && all.hasNext()) {
                    var one = all.next();
                    if (queue.contains(one)) next = one;
                }
                return next != null;
            }

            @Override
            public Map.Entry<SoundInstance, Integer> next() {
                if (!hasNext()) throw new NoSuchElementException();
                last = next;
                next = null;
                starting = last.getKey();
                return last;
            }

            @Override
            public void remove() {
                if (last == null) throw new IllegalStateException();
                queue.remove(last);
                last = null;
                starting = null;
            }
        };
    }

    /** Whether the engine takes {@code sound} out of its queue as soon as it has started it, which happens now. */
    public static boolean starting(SoundInstance sound) {
        return sound != null && sound == starting;
    }

    /** Queues {@code sound} in place of {@code known}, what the engine got for the same old sound before (null: nothing). */
    public static void queue(SoundManager manager, SoundInstance known, SoundInstance sound, int delay) {
        if (known != null && known != sound) DelayedSounds.engineTicks("queuedSounds").remove(known);
        manager.playDelayed(sound, delay);
    }

    /** The engine's lists belong to the game's thread: what another thread asks for is done there, in its order. */
    public static void onGameThread(Consumer<SoundManager> what) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isSameThread()) what.accept(mc.getSoundManager());
        else mc.execute(() -> what.accept(mc.getSoundManager()));
    }
}
