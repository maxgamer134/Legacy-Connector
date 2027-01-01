package org.kylebeep.legacyconnector.core.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Portal;

/**
 * An old mod's thrown thing enters portals. They have no collision box, so its line of flight passes them. Today's thrown things tell the blocks they are in before
 * they move on, and a nether portal, an end portal or a gateway takes them along; the same is done here. Only portals are told: the old thrown things told no block.
 */
public final class ThrownIntoPortals {
    private ThrownIntoPortals() {}

    public static void enter(Entity thrown) {
        if (!thrown.isAlive()) return;
        var level = thrown.level();
        var box = thrown.getBoundingBox();
        var min = BlockPos.containing(box.minX + 1.0E-7D, box.minY + 1.0E-7D, box.minZ + 1.0E-7D);
        var max = BlockPos.containing(box.maxX - 1.0E-7D, box.maxY - 1.0E-7D, box.maxZ - 1.0E-7D);
        if (!level.hasChunksAt(min, max)) return;
        for (var pos : BlockPos.betweenClosed(min, max)) {
            var state = level.getBlockState(pos);
            if (state.getBlock() instanceof Portal) state.entityInside(level, pos.immutable(), thrown);
        }
    }
}
