package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.level.chunk.LevelChunkSection;
import org.kylebeep.legacyconnector.core.SectionBottoms;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** The bottom block y a chunk gave this section ({@link SectionBottoms}). */
@Mixin(LevelChunkSection.class)
public abstract class LevelChunkSectionBottomMixin implements SectionBottoms.Holder {
    @Shadow
    private short nonEmptyBlockCount;

    @Override
    public int legacyconnector$filledBlocks() {
        return nonEmptyBlockCount;
    }

    @Unique
    private int legacyconnector$bottomBlockY = Integer.MIN_VALUE;

    @Override
    public int legacyconnector$bottomBlockY() {
        return legacyconnector$bottomBlockY;
    }

    @Override
    public void legacyconnector$setBottomBlockY(int y) {
        legacyconnector$bottomBlockY = y;
    }
}
