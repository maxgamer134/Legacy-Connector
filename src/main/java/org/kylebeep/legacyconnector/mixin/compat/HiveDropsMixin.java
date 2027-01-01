package org.kylebeep.legacyconnector.mixin.compat;

import forestry.apiculture.hives.BlockBeeHive;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.compat.forestry.HiveDrops;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** PACK COMPAT (Forestry CE): a hive also drops what legacy mods added to it ({@link HiveDrops}). */
@Pseudo
@Mixin(targets = "forestry.apiculture.hives.BlockBeeHive", remap = false)
public abstract class HiveDropsMixin {
    @Inject(method = "getDrops(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;I)Ljava/util/List;", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$addedDrops(ServerLevel level, BlockPos pos, int fortune, CallbackInfoReturnable<List<ItemStack>> info) {
        List<ItemStack> drops = HiveDrops.of((BlockBeeHive) (Object) this, level, pos, fortune);
        if (drops != null) info.setReturnValue(drops);
    }
}
