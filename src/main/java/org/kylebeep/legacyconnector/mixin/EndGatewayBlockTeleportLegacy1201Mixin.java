package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.EndGatewayBlock;
import net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity;
import net.minecraft.world.level.portal.TeleportTransition;
import org.kylebeep.legacyconnector.v1_20_1.LegacyQueries1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * An entity passing an End gateway runs 1.20.1's {@code TheEndGatewayBlockEntity.teleportEntity} first ({@code TheEndGatewayTeleportLegacy1201Mixin}),
 * where 1.20.1 mods hook the move (a thrown pearl that takes its thrower along). An entity such a hook removed (the pearl, its thrower moved) travels no
 * further; otherwise 1.21.1's transition moves it.
 */
@Mixin(EndGatewayBlock.class)
public abstract class EndGatewayBlockTeleportLegacy1201Mixin {
    @Inject(method = "getPortalDestination", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$legacyTeleport(ServerLevel level, Entity entity, BlockPos pos, CallbackInfoReturnable<TeleportTransition> cir) {
        if (!(level.getBlockEntity(pos) instanceof TheEndGatewayBlockEntity gateway)) return;
        LegacyQueries1201.gatewayTeleport(level, pos, level.getBlockState(pos), entity, gateway);
        if (entity.isRemoved()) cir.setReturnValue(null);
    }
}
