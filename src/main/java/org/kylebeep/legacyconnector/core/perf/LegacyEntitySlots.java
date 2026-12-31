package org.kylebeep.legacyconnector.core.perf;

/** {@link LegacySlot} for entities, which have a 1.12.2 view beside the 1.7.10 one: hooks and events of both ask for it for every entity every tick. */
public interface LegacyEntitySlots extends LegacySlot {
    Object legacyconnector$slot1122();

    void legacyconnector$setSlot1122(Object value);
}
