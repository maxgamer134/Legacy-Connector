package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import org.kylebeep.legacyconnector.core.worldgen.VeinCalls;

/** {@link VeinCalls} for the generators of 1.12.2 mods, which are given a {@code BlockPos}. */
public final class VeinCalls1122 {
    private VeinCalls1122() {}

    /** A mod's generator starts at {@code pos} (called by translated mod code); ended by {@link VeinCalls#exit}. */
    public static void enter(BlockPos pos) {
        if (pos == null) VeinCalls.enterNowhere();
        else VeinCalls.enter(pos.getX(), pos.getY(), pos.getZ());
    }
}
