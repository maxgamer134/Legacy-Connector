package org.kylebeep.legacyconnector.compat.fusion;

import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.world.level.BlockAndTintGetter;
import org.embeddedt.embeddium.impl.world.WorldSlice;
import org.junit.jupiter.api.Test;

class FusionSliceLevelTest {
    /** The mod's dimension and biome conditions ask the level behind the view a chunk is drawn from. */
    @Test
    void theLevelBehindEmbeddiumsSlice() {
        BlockAndTintGetter level = new WorldSlice(null);
        assertSame(level, FusionModelParts.level(new WorldSlice(level)));
    }
}
