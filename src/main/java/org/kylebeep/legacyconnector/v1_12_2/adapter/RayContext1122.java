package org.kylebeep.legacyconnector.v1_12_2.adapter;

import legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.core.TraceContext;
import org.kylebeep.legacyconnector.core.WorldPositions;

/** The context of one 1.12.2 {@code World.rayTraceBlocks} (see {@link TraceContext}). */
public final class RayContext1122 extends TraceContext<RayTraceResult> {
    final World world;

    public RayContext1122(World world, Level level, Vec3 from, Vec3 to) {
        super(level, from, to);
        this.world = world;
    }

    @Override
    protected void moved(RayTraceResult hit, Level level) {
        toWorld(hit, level);
    }

    /** Moves the point of a hit that was found in a ship's frame to where it shows in the world. */
    static void toWorld(RayTraceResult hit, Level level) {
        if (hit.hitVec == null) return;
        Vec3 at = WorldPositions.project(level, hit.hitVec.mcc$modern());
        hit.hitVec = new Vec3d(at.x, at.y, at.z);
    }
}
