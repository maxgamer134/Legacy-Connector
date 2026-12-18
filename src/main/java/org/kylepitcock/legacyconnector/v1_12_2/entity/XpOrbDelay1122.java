package org.kylepitcock.legacyconnector.v1_12_2.entity;

/** An experience orb's 1.12 pickup delay ({@code EntityXPOrb.delayBeforeCanPickup}): no player takes it while above 0; counts down each tick. */
public interface XpOrbDelay1122 {
    int legacyconnector$pickupDelay();

    void legacyconnector$setPickupDelay(int ticks);
}
