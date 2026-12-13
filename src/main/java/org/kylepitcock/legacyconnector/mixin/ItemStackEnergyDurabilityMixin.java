package org.kylepitcock.legacyconnector.mixin;

import java.util.function.Consumer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.kylepitcock.legacyconnector.compat.EnergyDurability;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Energy tools pay their wear from stored energy while they have some ({@link EnergyDurability}). */
@Mixin(ItemStack.class)
public abstract class ItemStackEnergyDurabilityMixin {
    // NeoForge's overload every other one calls
    @Inject(method = "hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Consumer;)V",
            at = @At("HEAD"), cancellable = true, require = 1)
    private void legacyconnector$payWithEnergy(int amount, ServerLevel level, LivingEntity entity, Consumer<Item> onBreak, CallbackInfo ci) {
        ItemStack self = (ItemStack) (Object) this;
        if (!self.isDamageableItem() || entity != null && entity.hasInfiniteMaterials()) return;
        if (EnergyDurability.pay(self, amount)) ci.cancel();
    }
}
