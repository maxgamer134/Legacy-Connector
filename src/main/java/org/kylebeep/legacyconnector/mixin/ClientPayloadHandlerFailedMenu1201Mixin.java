package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.client.network.ClientPayloadHandler;
import org.kylebeep.legacyconnector.v1_20_1.client.FailedMenus1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A hosted mod's menu with extra data that cannot be built stays closed ({@link FailedMenus1201}). */
@Mixin(value = ClientPayloadHandler.class, remap = false)
public abstract class ClientPayloadHandlerFailedMenu1201Mixin {
    @WrapOperation(method = "handle(Lnet/neoforged/neoforge/network/payload/AdvancedOpenScreenPayload;Lnet/neoforged/neoforge/network/handling/IPayloadContext;)V",
            at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/client/network/ClientPayloadHandler;createMenuScreen(Lnet/minecraft/network/chat/Component;"
                    + "Lnet/minecraft/world/inventory/MenuType;ILnet/minecraft/network/RegistryFriendlyByteBuf;)V"))
    private static void legacyconnector$failedMenu(Component name, MenuType<?> type, int window, RegistryFriendlyByteBuf data, Operation<Void> open) {
        FailedMenus1201.open(type, () -> open.call(name, type, window, data));
    }
}
