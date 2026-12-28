package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.List;
import net.minecraft.client.renderer.ShaderInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A core shader made without a vertex format. Up to 1.20.1 the constructor asked the format for its attribute names only when the shader's definition listed
 * attributes, so a mod's own subclass that brings its program itself passes null; 1.21.1 always asks. No format means no attribute to bind.
 */
@Mixin(ShaderInstance.class)
public abstract class ShaderInstanceNoFormat1201Mixin {
    @WrapOperation(method = "<init>(Lnet/minecraft/server/packs/resources/ResourceProvider;Lnet/minecraft/resources/Identifier;Lcom/mojang/blaze3d/vertex/VertexFormat;)V", require = 0,
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/VertexFormat;getElementAttributeNames()Ljava/util/List;"))
    private List<String> legacyconnector$noFormatNoAttributes(VertexFormat format, Operation<List<String>> original) {
        return format == null ? List.of() : original.call(format);
    }
}
