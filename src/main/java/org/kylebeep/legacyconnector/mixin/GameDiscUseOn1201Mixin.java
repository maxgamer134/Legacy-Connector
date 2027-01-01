package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import org.kylebeep.legacyconnector.v1_20_1.migrate.GameDisc1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The game's own music discs, plain items now, take a 1.16.5 to 1.20.1 mod's hook into the disc's {@code useOn} ({@link GameDisc1201}). */
@Mixin(Item.class)
public abstract class GameDiscUseOn1201Mixin {
    @Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$asADisc(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        // an item class of its own (every legacy disc) has its own useOn, which may call this one
        if (((Object) this).getClass() != Item.class || !context.getItemInHand().has(DataComponents.JUKEBOX_PLAYABLE)) return;
        InteractionResult result = GameDisc1201.use(context);
        if (result != InteractionResult.PASS) cir.setReturnValue(result);
    }
}
