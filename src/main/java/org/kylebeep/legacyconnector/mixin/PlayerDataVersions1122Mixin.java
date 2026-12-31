package org.kylebeep.legacyconnector.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import org.kylebeep.legacyconnector.v1_12_2.bridge.DataFix1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Forge wrote the data versions of the mods' fixers into a player's own tag ({@code EntityPlayer.writeEntityToNBT}). Inert without mods that have fixers. */
@Mixin(Player.class)
public abstract class PlayerDataVersions1122Mixin {
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"), require = 0)
    private void legacyconnector$dataVersions(CompoundTag tag, CallbackInfo ci) {
        DataFix1122.stamp(tag);
    }
}
