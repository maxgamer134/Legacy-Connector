package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.Set;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.client.network.ClientPayloadHandler;
import org.kylebeep.legacyconnector.compat.backport.BackportHandshake;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

/** A client that lacks entries of the server because a back-port mod's copies are off here is told which config key does it (compat/backport). */
@Mixin(value = ClientPayloadHandler.class, remap = false)
public abstract class ClientRegistrySyncBackportsMixin {
    @ModifyExpressionValue(
            method = "handle(Lnet/neoforged/neoforge/network/payload/FrozenRegistrySyncCompletedPayload;Lnet/neoforged/neoforge/network/handling/IPayloadContext;)V",
            slice = @Slice(from = @At(value = "CONSTANT", args = "stringValue=neoforge.network.registries.sync.server-with-unknown-keys")),
            at = @At(value = "INVOKE", ordinal = 0,
                    target = "Lnet/minecraft/network/chat/Component;translatable(Ljava/lang/String;[Ljava/lang/Object;)Lnet/minecraft/network/chat/MutableComponent;"))
    private static MutableComponent legacyconnector$nameTheKey(MutableComponent original, @Local Set<ResourceKey<?>> unknown) {
        return BackportHandshake.missing(original, unknown);
    }
}
