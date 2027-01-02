package org.kylebeep.legacyconnector.core;

import java.util.function.IntFunction;

/**
 * What the biomes of a chunk looked like when a legacy biome array was filled from them. The game puts a new container into a section whenever it
 * changes its biomes (/fillbiome, the packet that brings them to a client, a mod's write through the layer), so the array is filled again only after
 * that. Something that changes a container in place, or an answer that does not come from the chunk (a mod's chunk manager or provider), is seen
 * after {@link #KEPT} ticks at the latest.
 */
public final class BiomesSeen {
    public static final int KEPT = 20;

    private final Object[] containers;
    private final long time;

    private BiomesSeen(Object[] containers, long time) {
        this.containers = containers;
        this.time = time;
    }

    /** The {@code count} containers of a chunk at game time {@code time}. */
    public static BiomesSeen of(int count, IntFunction<?> container, long time) {
        var all = new Object[count];
        for (int i = 0; i < count; i++) all[i] = container.apply(i);
        return new BiomesSeen(all, time);
    }

    /** Whether the chunk still holds these containers and they were seen lately. Makes no objects: asked each time a mod comes back to a chunk. */
    public boolean stillHolds(int count, IntFunction<?> container, long now) {
        if (count != containers.length || now - time >= KEPT || now < time) return false;
        for (int i = 0; i < count; i++) if (container.apply(i) != containers[i]) return false;
        return true;
    }
}
