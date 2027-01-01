package org.kylebeep.legacyconnector.mixin;

import java.util.List;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_20_1.OwnGrids1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The stacks of a 1.13.2 to 1.20.1 mod's own crafting grid are what its slots answer ({@link OwnGrids1201}). */
@Mixin(TransientCraftingContainer.class)
public abstract class OwnCraftingGridLegacy1201Mixin {
    @Inject(method = "getItems", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$bySlot(CallbackInfoReturnable<List<ItemStack>> cir) {
        CraftingContainer self = (CraftingContainer) (Object) this;
        if (OwnGrids1201.askedBySlot(self)) cir.setReturnValue(OwnGrids1201.items(self));
    }
}
