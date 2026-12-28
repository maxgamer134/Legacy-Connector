package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.resources.model.cuboid.FaceBakery;
import net.minecraft.core.Direction;
import org.kylebeep.legacyconnector.v1_20_1.client.FaceNormals1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A face of a 1.20.1 mod's model has the normal Forge 1.20.1 gave it ({@link FaceNormals1201}). */
@Mixin(FaceBakery.class)
public abstract class FaceBakeryNormals1201Mixin {
    @WrapOperation(method = "bakeQuad", at = @At(value = "INVOKE", remap = false,
            target = "Lnet/neoforged/neoforge/client/ClientHooks;fillNormal([ILnet/minecraft/core/Direction;)V"))
    private void legacyconnector$normalOfTheDirection(int[] vertices, Direction facing, Operation<Void> original, @Local(argsOnly = true) BlockElementFace face) {
        if (FaceNormals1201.byDirection(face.faceData())) FaceNormals1201.fill(vertices, facing);
        else original.call(vertices, facing);
    }
}
