package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import org.kylebeep.legacyconnector.v1_20_1.migrate.DroppedItemLook1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A mod's item entity renderer with Forge's {@code shouldBob()} decides itself whether the item bobs; every other renderer asks the item. */
@Mixin(ItemEntityRenderer.class)
public abstract class ItemEntityRendererBob1201Mixin {
    @WrapOperation(method = "render(Lnet/minecraft/world/entity/item/ItemEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/client/extensions/common/IClientItemExtensions;shouldBobAsEntity(Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean legacyconnector$ownBob(IClientItemExtensions item, ItemStack stack, Operation<Boolean> original) {
        return (Object) this instanceof DroppedItemLook1201.Bob own ? own.shouldBob() : original.call(item, stack);
    }
}
