package org.kylebeep.legacyconnector.core;

import java.util.ArrayList;
import net.minecraft.world.level.Level;

/**
 * Block changes of an item's use that answered "nothing done". While an item is used on a block, the server records the changes for the placement event
 * and only carries them out in full (neighbours, placement callbacks, clients) when the use succeeds; otherwise it forgets the record and keeps the bare
 * blocks. Forge has recorded since 1.7: before it, a block change was complete at once whatever the item answered, and mods for those versions do
 * their work and return the superclass's false (an axe that takes down the farthest log of a tree, #721).
 */
public final class CapturedUse {
    private CapturedUse() {}

    /** Whether a mod written for this version ({@code LegacyCallers.writtenFor}) comes from before Forge recorded block changes (1.7). */
    public static boolean beforeCapture(String writtenFor) {
        if (writtenFor == null || !writtenFor.startsWith("1.")) return false;
        int end = writtenFor.indexOf('.', 2);
        try {
            return Integer.parseInt(writtenFor.substring(2, end < 0 ? writtenFor.length() : end)) < 7;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** How many changes are recorded now, or -1 when none are being recorded. */
    public static int mark(Level level) {
        return level.isClientSide || !level.captureBlockSnapshots ? -1 : level.capturedBlockSnapshots.size();
    }

    /** Carries out the changes recorded since {@code mark} as the game does after a successful use, without a placement event. */
    public static void complete(Level level, int mark) {
        if (mark < 0 || level.capturedBlockSnapshots.size() <= mark) return;
        var recorded = level.capturedBlockSnapshots.subList(mark, level.capturedBlockSnapshots.size());
        var mine = new ArrayList<>(recorded);
        recorded.clear();
        boolean capturing = level.captureBlockSnapshots;
        level.captureBlockSnapshots = false;
        try {
            for (var snapshot : mine) {
                var pos = snapshot.getPos();
                var before = snapshot.getState();
                var now = level.getBlockState(pos);
                if (now != before && PlacedAdds.afterUse(now)) now.onPlace(level, pos, before, false);
                level.markAndNotifyBlock(pos, level.getChunkAt(pos), before, now, snapshot.getFlags(), 512);
            }
        } finally {
            level.captureBlockSnapshots = capturing;
        }
    }
}
