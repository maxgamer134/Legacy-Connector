package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.ClientHooks;
import org.kylebeep.legacyconnector.v1_20_1.migrate.RenderBox1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A 1.20.1 mod's block entity decides itself whether it is in view, also when one of the game's renderers draws it ({@link RenderBox1201#seen}). */
@Mixin(ClientHooks.class)
public abstract class RenderBoxOfTile1201Mixin {
    @WrapOperation(method = "isBlockEntityRendererVisible", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/blockentity/BlockEntityRenderer;getRenderBoundingBox(Lnet/minecraft/world/level/block/entity/BlockEntity;)Lnet/minecraft/world/phys/AABB;"),
            require = 0)
    private static AABB legacyconnector$boxOfTheTile(BlockEntityRenderer<?> renderer, BlockEntity blockEntity, Operation<AABB> original) {
        return RenderBox1201.seen(blockEntity, () -> original.call(renderer, blockEntity));
    }
}
