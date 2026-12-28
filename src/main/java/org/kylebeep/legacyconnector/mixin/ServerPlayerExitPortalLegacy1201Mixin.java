package org.kylebeep.legacyconnector.mixin;

import java.util.Optional;
import net.minecraft.util.BlockUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.border.WorldBorder;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 1.20.1's {@code ServerPlayer.getExitPortal(level, exitPos, isNether, border)}, which found the nether portal a player arrives at (1.21.1: the search is
 * in {@code NetherPortalBlock.getExitPortal}), put back so that 1.20.1 mods' injections into it have a target ({@code E} row of {@code mixin-targets.tsv}).
 * It answers empty: 1.21.1's own search decides. A mod's injection that answers a portal (a remembered return portal) is asked by
 * {@code NetherPortalBlockExitPortalLegacy1201Mixin} before that search.
 */
@Mixin(value = ServerPlayer.class, priority = 100)
public abstract class ServerPlayerExitPortalLegacy1201Mixin {
    protected Optional<BlockUtil.FoundRectangle> getExitPortal(ServerLevel level, BlockPos exitPos, boolean isNether, WorldBorder border) {
        return Optional.empty();
    }
}
