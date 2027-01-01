package org.kylebeep.legacyconnector.v1_12_2.client;

import net.minecraft.world.phys.HitResult;

/** Lets tests of other packages ask for 1.12.2's object of a hit. */
public final class HitsForTests {
    private HitsForTests() {}

    public static Object hit(HitResult hit) {
        return Minecraft1122.hit(hit);
    }
}
