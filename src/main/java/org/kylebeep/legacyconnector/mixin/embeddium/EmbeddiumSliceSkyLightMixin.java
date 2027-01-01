package org.kylebeep.legacyconnector.mixin.embeddium;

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

/** PACK COMPAT (Embeddium 1.0, mod id "embeddium"; not legacy code): {@code SodiumSliceSkyLightMixin} at Embeddium's place for it. */
@Pseudo
@Mixin(targets = "org.embeddedt.embeddium.impl.world.WorldSlice", remap = false)
public abstract class EmbeddiumSliceSkyLightMixin {
    @Shadow(remap = false)
    @Final
    public ClientLevel world;

    @ModifyReturnValue(method = "getBrightness(Lnet/minecraft/world/level/LightLayer;Lnet/minecraft/core/BlockPos;)I", at = @At("RETURN"), remap = false,
            require = 0)
    private int legacyconnector$coremodSkyLightSlice(int light, LightLayer layer, BlockPos pos) {
        return ChunkMeshRules.light(light, world, layer, pos);
    }
}
