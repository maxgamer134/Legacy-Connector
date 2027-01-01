package org.kylebeep.legacyconnector.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import org.kylebeep.legacyconnector.compat.ChunkMeshRules;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * PACK COMPAT (Sodium 0.8, mod id "sodium"; not legacy code): Sodium's level slice answers a block's light from the arrays it copied
 * ({@code LevelSlice.getBrightness}, which its light pipeline reads), not through {@code BlockAndTintGetter.getBrightness}. The sky light is passed
 * through 1.7.10 coremods' hooks on World.getSkyBlockTypeBrightness here as {@code BlockAndTintGetterSkyLightHookMixin} does for vanilla meshing.
 * Free without such hooks; does nothing without Sodium.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.world.LevelSlice", remap = false)
public abstract class SodiumSliceSkyLightMixin {
    @Shadow(remap = false)
    @Final
    private ClientLevel level;

    @ModifyReturnValue(method = "getBrightness(Lnet/minecraft/world/level/LightLayer;Lnet/minecraft/core/BlockPos;)I", at = @At("RETURN"), remap = false,
            require = 0)
    private int legacyconnector$coremodSkyLightSlice(int light, LightLayer layer, BlockPos pos) {
        return ChunkMeshRules.light(light, level, layer, pos);
    }
}
