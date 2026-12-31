package org.kylebeep.legacyconnector.core;

/** For tests: what waits to be sent. */
public final class ForeignDataPeek {
    private ForeignDataPeek() {}

    public static boolean waits(net.minecraft.world.entity.Entity entity) {
        return ForeignData.waits(entity);
    }
}
