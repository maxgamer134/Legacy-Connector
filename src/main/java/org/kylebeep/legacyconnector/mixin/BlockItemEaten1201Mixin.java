package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import org.kylebeep.legacyconnector.v1_20_1.migrate.OldAnswers1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A legacy mod's food that can be placed keeps its own use where it cannot be placed ({@link OldAnswers1201#eatenWhenNotPlaced}). */
@Mixin(BlockItem.class)
public abstract class BlockItemEaten1201Mixin {
    @Inject(method = "useOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/Item;use(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResultHolder;"),
            cancellable = true)
    private void legacyconnector$ownUse(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        InteractionResult own = OldAnswers1201.eatenWhenNotPlaced((Item) (Object) this, context.getLevel(), context.getPlayer(), context.getHand());
        if (own != null) cir.setReturnValue(own);
    }
}
