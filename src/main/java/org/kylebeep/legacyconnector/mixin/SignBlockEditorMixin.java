package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import org.kylebeep.legacyconnector.v1_16_5.migrate.EntityAi1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Mods of 1.16.5 and older ask a sign for the player who may write on it; the sign keeps the id only ({@link EntityAi1165#getPlayerWhoMayEdit}). */
@Mixin(SignBlock.class)
public abstract class SignBlockEditorMixin {
    @Inject(method = "openTextEdit", at = @At("HEAD"), require = 0)
    private void legacyconnector$rememberEditor(Player player, SignBlockEntity sign, boolean front, CallbackInfo ci) {
        EntityAi1165.rememberEditor(sign, player);
    }
}
