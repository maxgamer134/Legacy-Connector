package org.kylepitcock.legacyconnector.v1_12_2.bridge;

/** A modern block or effect a 1.12.2 registry override may put a mod's object behind ({@link VanillaSwap1122}); mixed into Block and MobEffect. */
public interface SwapTarget1122 {
    /** The swap, or null for none. */
    Object legacyconnector$swap1122();

    void legacyconnector$setSwap1122(Object swap);
}
