package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelBaker;
import net.neoforged.neoforge.client.model.geometry.UnbakedGeometryHelper;
import org.kylebeep.legacyconnector.v1_16_5.client.model.PerspectiveTransforms1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Forge 36-40 put a model file's transformations per display context round whatever was baked from it ({@link PerspectiveTransforms1165#withParts});
 * a model whose file has none stays as it is.
 */
@Mixin(value = UnbakedGeometryHelper.class, remap = false)
public abstract class PerspectivePartsBakeMixin {
    @ModifyReturnValue(method = "bake", at = @At("RETURN"), require = 0)
    private static BakedModel legacyconnector$perspectiveParts(BakedModel baked, BlockModel blockModel, ModelBaker modelBaker, BlockModel owner) {
        return PerspectiveTransforms1165.withParts(baked, blockModel, owner);
    }
}
