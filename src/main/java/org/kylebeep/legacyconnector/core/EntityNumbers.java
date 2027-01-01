package org.kylebeep.legacyconnector.core;

/** The game's own counter of entity numbers, for old code that asks for a new one. */
public final class EntityNumbers {
    private EntityNumbers() {}

    public static int next() {
        return net.minecraft.world.entity.Entity.ENTITY_COUNTER.incrementAndGet();
    }
}
