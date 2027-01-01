package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.level.chunk.ChunkAccess;
import org.kylebeep.legacyconnector.core.ChunkViewAnchor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** See {@link ChunkViewAnchor}. */
@Mixin(ChunkAccess.class)
public abstract class ChunkViewAnchorMixin implements ChunkViewAnchor {
    @Unique
    private volatile ChunkViewAnchor.View legacyconnector$view1710;
    @Unique
    private volatile ChunkViewAnchor.View legacyconnector$view1122;
    @Unique
    private volatile ChunkAccess legacyconnector$loadedAs;

    @Override
    public ChunkViewAnchor.View mcc$anchoredView(int version) {
        return version == V1_7_10 ? this.legacyconnector$view1710 : this.legacyconnector$view1122;
    }

    @Override
    public void mcc$anchorView(int version, ChunkViewAnchor.View view) {
        if (version == V1_7_10) this.legacyconnector$view1710 = view;
        else this.legacyconnector$view1122 = view;
    }

    @Override
    public ChunkAccess mcc$loadedAs() {
        return this.legacyconnector$loadedAs;
    }

    @Override
    public void mcc$loadedAs(ChunkAccess loaded) {
        this.legacyconnector$loadedAs = loaded;
    }
}
