package org.kylebeep.legacyconnector.mixin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.RegistryOps;
import org.kylebeep.legacyconnector.core.OldHoverItems;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The game reads the item of a hover event as the old versions wrote it too ({@link OldHoverItems}); what it writes stays its own. */
@Mixin(HoverEvent.ItemStackInfo.class)
public abstract class HoverItemOldFormsMixin {
    @Shadow
    @Final
    @Mutable
    public static Codec<HoverEvent.ItemStackInfo> CODEC;

    @Inject(method = "<clinit>", at = @At("TAIL"))
    private static void legacyconnector$oldContents(CallbackInfo ci) {
        CODEC = OldHoverItems.alsoOld(CODEC);
    }

    @Inject(method = "legacyCreate", at = @At("HEAD"), cancellable = true)
    private static void legacyconnector$oldValue(Component text, RegistryOps<?> ops, CallbackInfoReturnable<DataResult<HoverEvent.ItemStackInfo>> cir) {
        var stack = OldHoverItems.ofText(text.getString());
        if (stack != null && OldHoverItems.sendable(stack, ops)) cir.setReturnValue(DataResult.success(new HoverEvent.ItemStackInfo(stack)));
    }
}
