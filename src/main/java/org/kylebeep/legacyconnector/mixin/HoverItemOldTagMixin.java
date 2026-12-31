package org.kylebeep.legacyconnector.mixin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.RegistryOps;
import org.kylebeep.legacyconnector.v1_20_1.migrate.HoverItem1201;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A hover event's item keeps the tag old text gives it, wherever the game reads the text ({@link HoverItem1201}). */
@Mixin(HoverEvent.ItemStackInfo.class)
public abstract class HoverItemOldTagMixin {
    @Shadow
    @Final
    @Mutable
    public static Codec<HoverEvent.ItemStackInfo> CODEC;

    // wrapped as the class starts: HoverEvent.Action takes CODEC only after that
    @Inject(method = "<clinit>", at = @At("TAIL"))
    private static void legacyconnector$oldContents(CallbackInfo ci) {
        CODEC = HoverItem1201.codec(CODEC);
    }

    @Inject(method = "legacyCreate", at = @At("HEAD"), cancellable = true)
    private static void legacyconnector$oldValue(Component name, RegistryOps<?> ops, CallbackInfoReturnable<DataResult<HoverEvent.ItemStackInfo>> cir) {
        HoverEvent.ItemStackInfo old = HoverItem1201.ofText(name.getString());
        if (old != null) cir.setReturnValue(DataResult.success(old));
    }
}
