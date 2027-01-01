package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_19_2.migrate.UsingTick1192;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** A hosted item's {@code onUsingTick} ({@link UsingTick1192}) runs before the game's {@code onUseTick}, as Forge ran both up to 1.19.2. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityUsingTick1192Mixin {
    @Shadow
    protected ItemStack useItem;

    @WrapOperation(method = "updateUsingItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;onUseTick(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;I)V"), require = 0)
    private void legacyconnector$usingTick(ItemStack stack, Level level, LivingEntity entity, int remaining, Operation<Void> original) {
        if (stack.getItem() instanceof UsingTick1192 own) {
            own.onUsingTick(stack, entity, remaining);
            // Forge read both again: the item may have ended its own use
            stack = useItem;
            remaining = entity.getUseItemRemainingTicks();
        }
        original.call(stack, level, entity, remaining);
    }
}
