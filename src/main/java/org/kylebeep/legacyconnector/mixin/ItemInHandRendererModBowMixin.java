package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.client.ModBows;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 1.12.2 drew only the hand in use while any {@code ItemBow} was drawn; 1.21.1 asks for its own bow, so the other hand stayed beside a mod's. */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererModBowMixin {
    @WrapOperation(method = {"evaluateWhichHandsToRender", "selectionUsingItemWhileHoldingBowLike"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/world/item/Item;)Z"), require = 0)
    private static boolean legacyconnector$anOldBowIsABow(ItemStack stack, Item asked, Operation<Boolean> original) {
        return original.call(stack, asked) || ModBows.countsAs(stack, asked);
    }
}
