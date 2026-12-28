package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * NeoForge numbers the chunk layers in {@code RenderType}'s static initialiser; vanilla 1.20.1 had no such numbers, so a Fabric mod could add its own
 * layers to {@code chunkBufferLayers()} from a class that extends {@code RenderType}. Initialising that class initialises {@code RenderType} first, and the
 * list then holds the mod's still empty fields: a NullPointerException that leaves no {@code RenderType} at all. Layers not made yet are skipped there, and a
 * layer without a number gets its place in the list when the number is first asked for.
 */
@Mixin(RenderType.class)
public abstract class RenderTypeChunkLayers1201Mixin {
    @Shadow(remap = false) public int chunkLayerId;

    @ModifyExpressionValue(method = "<clinit>", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/rendertype/RenderType;chunkBufferLayers()Ljava/util/List;"), require = 0)
    private static List<RenderType> legacyconnector$layersMadeSoFar(List<RenderType> layers) {
        for (RenderType layer : layers) if (layer == null) return layers.stream().filter(Objects::nonNull).toList();
        return layers;
    }

    @Inject(method = "getChunkLayerId", at = @At("HEAD"), require = 0, remap = false)
    private void legacyconnector$numberLateLayer(CallbackInfoReturnable<Integer> cir) {
        if (chunkLayerId >= 0) return;
        List<RenderType> layers = legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.chunkBufferLayers();
        for (int i = 0; i < layers.size(); i++) {
            if (layers.get(i) != (Object) this) continue;
            chunkLayerId = i;
            return;
        }
    }
}
