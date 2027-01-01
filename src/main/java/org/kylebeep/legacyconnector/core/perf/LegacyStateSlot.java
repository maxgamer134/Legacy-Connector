package org.kylebeep.legacyconnector.core.perf;

/**
 * The 1.7.10 metadata of a modern vanilla block state, remembered on the state ({@code mixin.perf.BlockStateSlotMixin}): plus one,
 * 0 while unknown. The answer depends only on the state (the vanilla flattening table), so it never changes once computed.
 */
public interface LegacyStateSlot {
    int legacyconnector$meta1710();

    void legacyconnector$setMeta1710(int metaPlusOne);

    /** What kind of state this is to writes of old code ({@code core.WrittenKinds}), 0 while unknown. Never changes either. */
    int legacyconnector$writtenKinds();

    void legacyconnector$setWrittenKinds(int kinds);
}
