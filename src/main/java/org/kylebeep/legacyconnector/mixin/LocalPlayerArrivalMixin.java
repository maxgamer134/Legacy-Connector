package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.player.LocalPlayer;
import org.kylebeep.legacyconnector.core.client.LoadingStandIn;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * An arriving player waits for the ground. The clients of 1.7.10 and 1.12.2 did not tick their player while its chunk was missing
 * ({@code EntityClientPlayerMP.onUpdate}: {@code blockExists}, {@code EntityPlayerSP.onUpdate}: {@code isBlockLoaded}). 1.21.1 asks the same in
 * {@code LocalPlayer.tick}, but its client level answers yes for every chunk, so the player falls from the moment the new dimension is announced. The game's own
 * travel has found its place by then; an old mod's teleporter looks for it afterwards and may make many chunks on the way. The player
 * fell out of the world meanwhile, and that ended the loading screen over an empty sky.
 *
 * <p>Only while the loading screen, or a mod's picture in its place, is up (it goes by itself after 30 seconds), and not for a rider, whose tick only reports to the server.
 */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerArrivalMixin {
    @Shadow
    @Final
    protected Minecraft minecraft;

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$waitForGround(CallbackInfo ci) {
        if (!(this.minecraft.screen instanceof ReceivingLevelScreen) && !LoadingStandIn.isUp(this.minecraft.screen)) return;
        LocalPlayer self = (LocalPlayer) (Object) this;
        if (!self.isPassenger() && !self.clientLevel.getChunkSource().hasChunk(self.chunkPosition().x, self.chunkPosition().z)) ci.cancel();
    }
}
