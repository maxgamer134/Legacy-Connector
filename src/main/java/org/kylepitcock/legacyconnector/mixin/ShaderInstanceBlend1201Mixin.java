package org.kylepitcock.legacyconnector.mixin;

import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.Blend1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.20.1 core shaders keep their blend state ({@link Blend1201}): read from the definition when the shader is made, applied when it is bound.
 * Shaders without a 1.20.1 blend entry (every native one) only update 1.20.1's last-applied cache ({@link Blend1201#bind}).
 */
@Mixin(ShaderInstance.class)
public abstract class ShaderInstanceBlend1201Mixin implements Blend1201.Holder {
    @Unique
    private Blend1201.Mode legacyconnector$blend;

    @Inject(method = "<init>(Lnet/minecraft/server/packs/resources/ResourceProvider;Lnet/minecraft/resources/ResourceLocation;Lcom/mojang/blaze3d/vertex/VertexFormat;)V",
            at = @At("RETURN"), require = 0)
    private void legacyconnector$readBlend1201(ResourceProvider provider, ResourceLocation name, VertexFormat format, CallbackInfo ci) {
        legacyconnector$blend = Blend1201.read(provider, name);
    }

    @Inject(method = "apply", at = @At("TAIL"), require = 0)
    private void legacyconnector$applyBlend1201(CallbackInfo ci) {
        Blend1201.bind(legacyconnector$blend);
    }

    @Override
    public Blend1201.Mode legacyconnector$blend1201() {
        return legacyconnector$blend;
    }
}
