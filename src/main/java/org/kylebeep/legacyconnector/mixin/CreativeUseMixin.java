package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.core.CreativeUse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** In creative an old mod's item used in the air keeps its size and wear ({@link CreativeUse}). */
@Mixin(ServerPlayerGameMode.class)
public abstract class CreativeUseMixin {
    @WrapOperation(method = "useItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;use(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResultHolder;"))
    private InteractionResultHolder<ItemStack> legacyconnector$noteUse(ItemStack stack, Level level, Player user, InteractionHand hand,
            Operation<InteractionResultHolder<ItemStack>> original, @Local(argsOnly = true) ServerPlayer player, @Share("before") LocalRef<CreativeUse> before) {
        before.set(CreativeUse.before(player, stack));
        return original.call(stack, level, user, hand);
    }

    // the question whether the hand is empty now: behind the early answer for a stack that did not change, before the slot is cleared and the client told
    @WrapOperation(method = "useItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;isEmpty()Z", ordinal = 0))
    private boolean legacyconnector$giveBack(ItemStack out, Operation<Boolean> original, @Local(ordinal = 0) int count, @Local(ordinal = 1) int damage,
            @Share("before") LocalRef<CreativeUse> before) {
        if (before.get() != null) before.get().giveBack(out, count, damage);
        return original.call(out);
    }
}
