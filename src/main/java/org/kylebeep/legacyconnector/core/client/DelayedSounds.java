package org.kylebeep.legacyconnector.core.client;

import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.kylebeep.legacyconnector.v1_12_2.client.Fields1122;

/**
 * The legacy sound manager's {@code delayedSounds} (sound to the engine tick it starts at) as a live view of the game engine's queue: it shows the
 * legacy sounds that wait there; taking one out keeps it from starting and putting one in queues it.
 */
public final class DelayedSounds<S> extends AbstractMap<S, Integer> {
    private final Supplier<Map<S, SoundInstance>> known;
    private final Function<S, SoundInstance> maker;

    /** {@code known}: the legacy sounds handed to the engine, with what the engine got for them; {@code maker} makes that for a new one (null: unknown sound). */
    public DelayedSounds(Supplier<Map<S, SoundInstance>> known, Function<S, SoundInstance> maker) {
        this.known = known;
        this.maker = maker;
    }

    /** One of the engine's maps by sound instance; empty while there is no engine. */
    @SuppressWarnings("unchecked")
    public static Map<SoundInstance, Integer> engineTicks(String field) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc == null || mc.getSoundManager() == null) return new java.util.HashMap<>();
        Object engine = Fields1122.get(net.minecraft.client.sounds.SoundManager.class, mc.getSoundManager(), "soundEngine");
        return engine != null && Fields1122.get(SoundEngine.class, engine, field) instanceof Map<?, ?> map ? (Map<SoundInstance, Integer>) map : new java.util.HashMap<>();
    }

    @Override
    public Integer put(S sound, Integer tick) {
        SoundInstance starts = known.get().get(sound);
        if (SoundWalks.starting(starts)) return engineTicks("queuedSounds").put(starts, tick);
        Integer before = remove(sound);
        SoundInstance instance = maker.apply(sound);
        if (instance != null) engineTicks("queuedSounds").put(instance, tick);
        return before;
    }

    @Override
    public Set<Entry<S, Integer>> entrySet() {
        return new AbstractSet<>() {
            private List<SimpleImmutableEntry<S, SoundInstance>> waiting() {
                var queue = engineTicks("queuedSounds");
                List<SimpleImmutableEntry<S, SoundInstance>> out = new ArrayList<>();
                if (!queue.isEmpty()) known.get().forEach((sound, instance) -> {
                    if (queue.containsKey(instance)) out.add(new SimpleImmutableEntry<>(sound, instance));
                });
                return out;
            }

            @Override
            public Iterator<Entry<S, Integer>> iterator() {
                var all = waiting().iterator();
                return new Iterator<>() {
                    private SoundInstance last;

                    @Override
                    public boolean hasNext() {
                        return all.hasNext();
                    }

                    @Override
                    public Entry<S, Integer> next() {
                        var next = all.next();
                        last = next.getValue();
                        return new SimpleImmutableEntry<>(next.getKey(), engineTicks("queuedSounds").getOrDefault(last, 0));
                    }

                    @Override
                    public void remove() {
                        if (last == null) throw new IllegalStateException();
                        engineTicks("queuedSounds").remove(last);
                        last = null;
                    }
                };
            }

            @Override
            public int size() {
                return waiting().size();
            }
        };
    }
}
