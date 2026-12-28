package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.SignRenderer;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.properties.WoodType;
import org.kylebeep.legacyconnector.mixinplugin.LegacyHookTargets;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** 1.19.2's choice of a sign's material in {@code render}, with the block entity; a hook's answer is what 1.21.1's {@code renderSign} draws,
 * and one that cancels draws no sign. (The cancelled 1.19.2 method left its pose pushed; that is not brought back.) */
@Mixin(value = SignRenderer.class, priority = 100)
public abstract class SignRendererMaterialLegacy1192Mixin {
    private static final String LC$RENDER =
            "(Lnet/minecraft/world/level/block/entity/SignBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V";
    @Unique
    private static byte legacyconnector$signPath;
    /** The material of the sign being drawn; null outside {@code render} or without a hook. */
    @Unique
    private SpriteId legacyconnector$material;

    @WrapMethod(method = "render(Lnet/minecraft/world/level/block/entity/SignBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V")
    private void legacyconnector$ask(SignBlockEntity sign, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay, Operation<Void> original) {
        byte b = legacyconnector$signPath;
        if (b == 0) legacyconnector$signPath = b = LegacyHookTargets.hooked("net/minecraft/client/renderer/blockentity/SignRenderer", "lc$signMaterial", LC$RENDER)
                ? (byte) 2 : (byte) 1;
        if (b == 1) {
            original.call(sign, partialTick, pose, buffers, light, overlay);
            return;
        }
        lc$signMaterial(sign, partialTick, pose, buffers, light, overlay);
        if (this.legacyconnector$material == null) return;
        try {
            original.call(sign, partialTick, pose, buffers, light, overlay);
        } finally {
            this.legacyconnector$material = null;
        }
    }

    private void lc$signMaterial(SignBlockEntity sign, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        WoodType wood = SignBlock.getWoodType(sign.getBlockState().getBlock());
        SpriteId material = Sheets.getSignMaterial(wood);
        this.legacyconnector$material = material;
    }

    @WrapOperation(method = "renderSign", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/blockentity/SignRenderer;getSignMaterial(Lnet/minecraft/world/level/block/state/properties/WoodType;)Lnet/minecraft/client/resources/model/sprite/SpriteId;"))
    private SpriteId legacyconnector$material(SignRenderer self, WoodType wood, Operation<SpriteId> original) {
        SpriteId asked = this.legacyconnector$material;
        // a subclass that chooses its own material keeps it unless a hook answered another one than the wood's
        return asked == null || asked == Sheets.getSignMaterial(wood) ? original.call(self, wood) : asked;
    }
}
