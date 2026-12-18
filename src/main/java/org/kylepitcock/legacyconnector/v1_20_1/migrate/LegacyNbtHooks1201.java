package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import net.minecraft.nbt.CompoundTag;

/**
 * The NBT work points of objects 1.21.1 reads and writes through codecs (merchant offers): put back by the layer's mixins so that legacy injections into the
 * old NBT constructor and {@code createTag()} still have a target ({@code K} and {@code E} rows of {@code forward/1.20.1/mixin-targets.tsv}).
 */
public final class LegacyNbtHooks1201 {
    private LegacyNbtHooks1201() {}

    /** The old {@code <init>(CompoundTag)}: called with the object's own tag after the codec made it. */
    public interface Loaded {
        void lc$loaded(CompoundTag tag);
    }

    /** The old {@code createTag()}: what legacy code adds to it is merged into the tag the codec wrote. */
    public interface Saved {
        CompoundTag createTag();
    }
}
