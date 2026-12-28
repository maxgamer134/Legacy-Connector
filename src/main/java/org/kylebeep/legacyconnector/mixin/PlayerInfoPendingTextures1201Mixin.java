package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.player.PlayerSkin;
import org.kylebeep.legacyconnector.v1_20_1.migrate.Round15ClientCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.20.1's {@code PlayerInfo} remembered in {@code pendingTextures} that it had asked for the player's textures; hooks of {@code registerTextures} (cape
 * mods) read it to act once per player. 1.21.1 has no such field: it is kept here and set after the first look at the skin.
 */
@Mixin(PlayerInfo.class)
public abstract class PlayerInfoPendingTextures1201Mixin implements Round15ClientCompat.PendingTextures {
    @Unique
    private boolean legacyconnector$pendingTextures;

    @Inject(method = "getSkin", at = @At("RETURN"), require = 0)
    private void legacyconnector$askedForTextures(CallbackInfoReturnable<PlayerSkin> cir) {
        this.legacyconnector$pendingTextures = true;
    }

    @Override
    public boolean legacyconnector$pendingTextures() {
        return this.legacyconnector$pendingTextures;
    }

    @Override
    public void legacyconnector$setPendingTextures(boolean pending) {
        this.legacyconnector$pendingTextures = pending;
    }
}
