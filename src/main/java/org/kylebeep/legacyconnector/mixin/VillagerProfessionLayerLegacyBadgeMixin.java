package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.VillagerProfessionLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.VillagerDataHolder;
import org.kylebeep.legacyconnector.core.client.LegacyVillagerHat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The third picture this layer draws is the badge of the level; a villager of a legacy mod's profession is drawn without it ({@link LegacyVillagerHat}). */
@Mixin(VillagerProfessionLayer.class)
public abstract class VillagerProfessionLayerLegacyBadgeMixin {
    @WrapWithCondition(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/VillagerProfessionLayer;renderColoredCutoutModel(Lnet/minecraft/client/model/EntityModel;Lnet/minecraft/resources/ResourceLocation;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;I)V",
                    ordinal = 2), require = 0)
    private boolean legacyconnector$noBadgeOnAnOldSkin(EntityModel<?> model, ResourceLocation texture, PoseStack pose, MultiBufferSource buffers, int light,
            LivingEntity entity, int color) {
        return !(entity instanceof VillagerDataHolder villager) || LegacyVillagerHat.wearsLevelBadge(villager);
    }
}
