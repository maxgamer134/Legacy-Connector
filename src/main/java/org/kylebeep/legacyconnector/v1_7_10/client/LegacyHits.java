package org.kylebeep.legacyconnector.v1_7_10.client;

import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.phys.HitResult;
import org.kylebeep.legacyconnector.core.client.LastHit;

/** What the crosshair is on, as 1.7.10 mods see it: the same object from {@code Minecraft.objectMouseOver} and in the highlight event. */
public final class LegacyHits {
    private static final LastHit<MovingObjectPosition> HIT = new LastHit<>();

    private LegacyHits() {}

    /** Null when nothing is hit. */
    public static MovingObjectPosition of(HitResult hit) {
        return hit == null || hit.getType() == HitResult.Type.MISS ? null : HIT.of(hit, Minecraft::mcc$hit);
    }
}
