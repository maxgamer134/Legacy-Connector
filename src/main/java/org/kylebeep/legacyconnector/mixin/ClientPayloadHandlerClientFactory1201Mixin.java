package org.kylebeep.legacyconnector.mixin;

import net.neoforged.neoforge.client.network.ClientPayloadHandler;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.payload.AdvancedAddEntityPayload;
import org.kylebeep.legacyconnector.v1_20_1.client.ClientSpawn1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The extra spawn data of an entity held for its Forge custom client factory builds that entity ({@code ClientSpawn1201}); data of every other entity is
 * NeoForge's as before.
 */
@Mixin(value = ClientPayloadHandler.class, remap = false)
public abstract class ClientPayloadHandlerClientFactory1201Mixin {
    @Inject(method = "handle(Lnet/neoforged/neoforge/network/payload/AdvancedAddEntityPayload;Lnet/neoforged/neoforge/network/handling/IPayloadContext;)V",
            at = @At("HEAD"), cancellable = true)
    private static void lc$customClientFactory(AdvancedAddEntityPayload payload, IPayloadContext context, CallbackInfo ci) {
        if (ClientSpawn1201.payload(payload, context.listener().getConnectionType())) ci.cancel();
    }
}
