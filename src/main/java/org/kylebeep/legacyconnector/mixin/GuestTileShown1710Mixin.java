package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.level.block.entity.BlockEntity;
import org.kylebeep.legacyconnector.v1_7_10.bridge.GuestTiles1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** A chunk sent to a client tells it of the game's block entity where a 1.7.10 mod's tile entity stands in the game's block ({@link GuestTiles1710#shown}). */
@Mixin(targets = "net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData$BlockEntityInfo")
public abstract class GuestTileShown1710Mixin {
    @ModifyVariable(method = "create", at = @At("HEAD"), argsOnly = true)
    private static BlockEntity legacyconnector$guestShown1710(BlockEntity be) {
        return GuestTiles1710.shown(be);
    }
}
