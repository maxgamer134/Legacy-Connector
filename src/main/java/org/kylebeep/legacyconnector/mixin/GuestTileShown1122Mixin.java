package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.level.block.entity.BlockEntity;
import org.kylebeep.legacyconnector.v1_12_2.bridge.GuestTiles1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** A chunk sent to a client tells it of the game's block entity where a 1.12.2 mod's tile entity stands in the game's block ({@link GuestTiles1122#shown}). */
@Mixin(targets = "net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData$BlockEntityInfo")
public abstract class GuestTileShown1122Mixin {
    @ModifyVariable(method = "create", at = @At("HEAD"), argsOnly = true)
    private static BlockEntity legacyconnector$guestShown1122(BlockEntity be) {
        return GuestTiles1122.shown(be);
    }
}
