package org.kylebeep.legacyconnector.core;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayerGameMode;

/**
 * Breaking a block for a player, with the old games' answer. Their {@code tryHarvestBlock} said whether the block is gone; a block may refuse to go
 * ({@code removedByPlayer} false: one that only loses a part, or none at all). The game's own method answers true for that, too.
 */
public final class BlockBreaking {
    private BlockBreaking() {}

    /** What the game's method for a player notes down: whether the block it broke last went. */
    public interface Noted {
        Boolean legacyconnector$blockWent();

        void legacyconnector$blockWent(Boolean went);
    }

    /** Breaks the block as the player would (events, tool damage, drops). True when it is gone. */
    public static boolean harvest(ServerPlayerGameMode mode, BlockPos pos) {
        if (!((Object) mode instanceof Noted noted)) return mode.destroyBlock(pos);
        noted.legacyconnector$blockWent(null);
        boolean done = mode.destroyBlock(pos);
        Boolean went = noted.legacyconnector$blockWent();
        return went == null ? done : done && went; // none: another mod broke it in its own way
    }
}
