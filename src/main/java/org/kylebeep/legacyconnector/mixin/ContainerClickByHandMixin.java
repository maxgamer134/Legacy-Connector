package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import org.kylebeep.legacyconnector.core.FreeBrew;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** {@link FreeBrew#byHand}: a player's click in a container, whatever class the menu is. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ContainerClickByHandMixin {
    @WrapOperation(method = "handleContainerClick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;clicked(IILnet/minecraft/world/inventory/ClickType;Lnet/minecraft/world/entity/player/Player;)V"))
    private void legacyconnector$byHand(AbstractContainerMenu menu, int slot, int button, ClickType type, Player player, Operation<Void> original) {
        FreeBrew.byHand(() -> original.call(menu, slot, button, type, player));
    }
}
