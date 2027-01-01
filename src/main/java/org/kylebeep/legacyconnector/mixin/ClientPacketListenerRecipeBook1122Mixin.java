package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundPlaceGhostRecipePacket;
import net.minecraft.network.protocol.game.ClientboundRecipePacket;
import org.kylebeep.legacyconnector.v1_12_2.client.RecipeBooks1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The game tells only screens of its own kind about recipes: a 1.12.2 mod's screen with a recipe book hears it here ({@link RecipeBooks1122}). */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerRecipeBook1122Mixin {
    @Inject(method = "handleAddOrRemoveRecipes", at = @At("TAIL"), require = 0)
    private void legacyconnector$recipesChanged(ClientboundRecipePacket packet, CallbackInfo ci) {
        RecipeBooks1122.changed(Minecraft.getInstance().screen);
    }

    @Inject(method = "handlePlaceRecipe", at = @At("TAIL"), require = 0)
    private void legacyconnector$ghostRecipe(ClientboundPlaceGhostRecipePacket packet, CallbackInfo ci) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.containerMenu.containerId != packet.getContainerId()) return;
        ((ClientPacketListener) (Object) this).getRecipeManager().byKey(packet.getRecipe()).ifPresent(recipe -> RecipeBooks1122.ghost(mc.screen, recipe));
    }
}
