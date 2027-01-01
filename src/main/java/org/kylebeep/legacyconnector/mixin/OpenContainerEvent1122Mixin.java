package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.player.Player;
import org.kylebeep.legacyconnector.v1_12_2.bridge.OpenContainers1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The {@code PlayerOpenContainerEvent} of Forge 1.7.10, 1.9 and 1.10, asked where a player's tick closes a container out of reach. The game now also asks the menu before it
 * takes a click; 1.12 did not, so the event's answer counts there too: a container a mod keeps open can be used. A no-op without a handler of the event.
 */
@Mixin({Player.class, ServerPlayer.class, ServerGamePacketListenerImpl.class})
public abstract class OpenContainerEvent1122Mixin {
    @ModifyExpressionValue(method = {"tick", "handleContainerClick", "handlePlaceRecipe", "handleContainerButtonClick"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;stillValid(Lnet/minecraft/world/entity/player/Player;)Z"), require = 0)
    private boolean legacyconnector$openContainerEvent(boolean own) {
        Object self = this;
        Player player = self instanceof ServerGamePacketListenerImpl net ? net.player : (Player) self;
        own = org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodAsked1122.mayInteract(player, own);
        boolean event = org.kylebeep.legacyconnector.v1_7_10.bridge.OpenContainers1710.mayStayOpen(player, OpenContainers1122.mayStayOpen(player, own));
        // a coremod's check in front of the game's (both players of 1.12.2 have it): false leaves the check out
        return event || !org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesMore1122.containerChecked(player);
    }
}
