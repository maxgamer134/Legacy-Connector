package org.kylebeep.legacyconnector.v1_16_5.world;

/**
 * The sea level of the generator a carving context was made for (mixin {@code CarvingContextSeaLevel1165Mixin}). 1.16.5's {@code applyCarvers} gave every
 * carver {@code generator.getSeaLevel()}, which a dimension's noise settings choose; 1.21.1's context keeps the generator's heights only.
 */
public interface CarvingSeaLevel1165 {
    int legacyconnector$seaLevel();

    /** The context's, or the overworld's 63 for a context without one (no generator). */
    static int of(Object context) {
        return context instanceof CarvingSeaLevel1165 c ? c.legacyconnector$seaLevel() : 63;
    }
}
