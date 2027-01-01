package org.kylebeep.legacyconnector.v1_7_10.adapter;

import legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.core.TraceContext;
import org.kylebeep.legacyconnector.core.WorldPositions;

/**
 * The context of one legacy {@code World.rayTraceBlocks} (see {@link TraceContext}). It lets a legacy block tell its ray trace apart from the outline the
 * client draws: in 1.7.10 the trace used the block's bounds while the selection box (what is drawn) could be empty (Thaumcraft's aura nodes answer a
 * zero-size selection box, yet the wand finds them through their 0.3-0.7 bounds).
 */
public final class LegacyRayContext extends TraceContext<MovingObjectPosition> {
    /** The world that traces: blocks set their bounds and answer from it. */
    final World world;

    public LegacyRayContext(World world, Level level, Vec3 from, Vec3 to) {
        super(level, from, to);
        this.world = world;
    }

    @Override
    protected void moved(MovingObjectPosition hit, Level level) {
        toWorld(hit, level);
    }

    /** Moves the point of a hit that was found in a ship's frame to where it shows in the world. */
    static void toWorld(MovingObjectPosition hit, Level level) {
        if (hit.hitVec == null) return;
        Vec3 at = WorldPositions.project(level, hit.hitVec.mcc$modern());
        hit.hitVec = legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(at.x, at.y, at.z);
    }
}
