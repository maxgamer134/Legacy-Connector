package org.kylebeep.legacyconnector.core;

import com.google.common.collect.Lists;
import java.util.ArrayList;
import java.util.function.BooleanSupplier;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.event.EventHooks;

/**
 * An item used on a block by a mod's own code (a machine's fake player, a building wand), with what Forge did around it from 1.7 to 1.12.2 in
 * {@code ForgeHooks.onPlaceItemIntoWorld}: the blocks the use sets are recorded, the placement event is posted once for all of them, and a handler that
 * cancels it gets the old blocks back and the stack as it was. The event is NeoForge's, so the game's other mods are asked too and the legacy one
 * follows from it. A player's click does not come here: the game does the same around that itself.
 */
public final class PlacedByCode {
    private PlacedByCode() {}

    /** The stack in use: the event sees it as it was before, and it keeps that when the event is canceled. */
    public interface UsedStack {
        /** Notes what the use left of the stack and makes it what it was. */
        void before();

        /** Makes it what the use left. */
        void after();
    }

    /**
     * On a server level. {@code record}: false for a bucket, whose use Forge did not record. {@code finish}: whether blocks set by a use that answered no
     * are carried out in full all the same (see {@link CapturedUse}).
     *
     * @return whether the use did something and no handler canceled it
     */
    public static boolean use(Level level, Player player, Direction side, boolean record, boolean finish, UsedStack stack, BooleanSupplier use) {
        boolean done = false, failed = true;
        if (record) level.captureBlockSnapshots = true;
        try {
            done = use.getAsBoolean();
            failed = false;
        } finally {
            level.captureBlockSnapshots = false;
            if (!done) {
                if (failed || finish) CapturedUse.complete(level, 0);
                level.capturedBlockSnapshots.clear();
            }
        }
        if (!done) return false;
        var placed = new ArrayList<>(level.capturedBlockSnapshots);
        level.capturedBlockSnapshots.clear();
        if (placed.isEmpty()) return true;
        stack.before();
        boolean canceled = placed.size() > 1 ? EventHooks.onMultiBlockPlace(player, placed, side) : EventHooks.onBlockPlace(player, placed.get(0), side);
        if (canceled) {
            for (var snapshot : Lists.reverse(placed)) {
                level.restoringBlockSnapshots = true;
                try {
                    snapshot.restore(snapshot.getFlags() | Block.UPDATE_CLIENTS);
                } finally {
                    level.restoringBlockSnapshots = false;
                }
            }
        } else {
            stack.after();
            for (var snapshot : placed) {
                var pos = snapshot.getPos();
                var old = snapshot.getState();
                var now = level.getBlockState(pos);
                now.onPlace(level, pos, old, false);
                level.markAndNotifyBlock(pos, level.getChunkAt(pos), old, now, snapshot.getFlags(), 512);
            }
        }
        level.capturedBlockSnapshots.clear();
        return !canceled;
    }
}
