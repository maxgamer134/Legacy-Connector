package org.kylebeep.legacyconnector.v1_7_10.client;

import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.phys.HitResult;
import org.kylebeep.legacyconnector.core.WorldStateReset;
import org.kylebeep.legacyconnector.core.client.LastHit;

/** What the crosshair is on, as 1.7.10 mods see it: the same object from {@code Minecraft.objectMouseOver} and in the highlight event. */
public final class LegacyHits {
    private static final LastHit<MovingObjectPosition> HIT = new LastHit<>();

    static {
        WorldStateReset.onClientLogout(HIT::clear);
    }

    private LegacyHits() {}

    /** Null when nothing is hit. */
    public static MovingObjectPosition of(HitResult hit) {
        return hit == null || hit.getType() == HitResult.Type.MISS ? null : HIT.of(hit, LegacyHits::made, Minecraft::mcc$hit);
    }

    private static MovingObjectPosition made(HitResult hit) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        var viewer = mc == null ? null : mc.getCameraEntity();
        MovingObjectPosition own = viewer == null ? null : own(mc.level, hit, viewer.getEyePosition(mc.getTimer().getGameTimeDeltaPartialTick(true)));
        return own != null ? own : Minecraft.mcc$hit(hit);
    }

    /** The object the mod's block made itself, when there is more in it than the game's result has. */
    static MovingObjectPosition own(net.minecraft.world.level.Level level, HitResult hit, net.minecraft.world.phys.Vec3 eye) {
        return level != null && hit instanceof net.minecraft.world.phys.BlockHitResult at
                && level.getBlockState(at.getBlockPos()).getBlock() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter block && block.mcc$core() != null
                ? block.mcc$core().ownHit(level, at, eye) : null;
    }
}
