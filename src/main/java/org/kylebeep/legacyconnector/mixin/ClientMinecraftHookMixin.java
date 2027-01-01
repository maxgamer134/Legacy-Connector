package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.sounds.Music;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Coremod hook sites of {@code Minecraft} (generic, {@link CoremodSitesClient#TEXTURE_TICK}, {@link CoremodSitesClient#MUSIC_TYPE}): a hook that stands
 * in for the texture manager's tick in {@code runTick}, and a hook that answers the background music type. No-ops without such hooks.
 */
@CoremodHook
@Mixin(Minecraft.class)
public abstract class ClientMinecraftHookMixin {
    @WrapOperation(method = "tick()V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/TextureManager;tick()V"), require = 0)
    private void legacyconnector$coremodTextureTick(TextureManager manager, Operation<Void> original) {
        if (!CoremodSitesClient.TEXTURE_TICK.listed() || !CoremodSitesClient.textureTick(manager)) original.call(manager);
    }

    /** {@code CoremodSites.Client.WORLD_CHANGE}: 1.7.10's loadWorld ran on joining, on each dimension change and on leaving, as this method does. */
    @Inject(method = "updateLevelInEngines", at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodWorldChange(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.WORLD_CHANGE.active()) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Client.WORLD_CHANGE.fire();
        }
    }

    /** {@code CoremodClientTicks1122.LEAVES_SERVER}: the modern game leaves here, not in the method that sets a world. */
    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;Z)V", at = @At(value = "FIELD", opcode = org.objectweb.asm.Opcodes.PUTFIELD,
            target = "Lnet/minecraft/client/Minecraft;singleplayerServer:Lnet/minecraft/client/server/IntegratedServer;"), require = 0)
    private void legacyconnector$coremodLeavesServer(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (!org.kylebeep.legacyconnector.v1_12_2.client.CoremodClientTicks1122.LEAVES_SERVER.listed()) return;
        org.kylebeep.legacyconnector.v1_12_2.client.CoremodClientTicks1122.leavesServer(((Minecraft) (Object) this).getSingleplayerServer() != null);
    }

    /** {@code CoremodClientTicks1122.LEFT}: after the same call as in 1.12.2. */
    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;Z)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;resetData()V", shift = At.Shift.AFTER), require = 0)
    private void legacyconnector$coremodLeft(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (org.kylebeep.legacyconnector.v1_12_2.client.CoremodClientTicks1122.LEFT.listed()) org.kylebeep.legacyconnector.v1_12_2.client.CoremodClientTicks1122.left();
    }

    /** {@code CoremodClientTicks1122.BLOCK_HIT}: 1.12.2's clickMouse left the method there, without the swing. */
    @Inject(method = "startAttack", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;startDestroyBlock(Lnet/minecraft/core/BlockPos;"
            + "Lnet/minecraft/core/Direction;)Z"), cancellable = true, require = 0)
    private void legacyconnector$coremodBlockHit(CallbackInfoReturnable<Boolean> cir) {
        if (org.kylebeep.legacyconnector.v1_12_2.client.CoremodClientTicks1122.BLOCK_HIT.listed() && org.kylebeep.legacyconnector.v1_12_2.client.CoremodClientTicks1122.blockHit()) {
            cir.setReturnValue(false);
        }
    }

    /** {@code CoremodClientTicks1122.WORLD_SET}: the end of 1.7.10's and 1.12.2's loadWorld. */
    @Inject(method = "updateLevelInEngines", at = @At("TAIL"), require = 0)
    private void legacyconnector$coremodWorldSet(net.minecraft.client.multiplayer.ClientLevel level, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (org.kylebeep.legacyconnector.v1_12_2.client.CoremodClientTicks1122.WORLD_SET.listed()) {
            org.kylebeep.legacyconnector.v1_12_2.client.CoremodClientTicks1122.worldSet(level);
        }
    }

    @Inject(method = "getSituationalMusic()Lnet/minecraft/sounds/Music;", at = @At("RETURN"), cancellable = true, require = 0)
    private void legacyconnector$coremodMusicType(CallbackInfoReturnable<Music> cir) {
        if (!CoremodSitesClient.MUSIC_TYPE.listed()) return;
        Music modern = cir.getReturnValue();
        Music chosen = CoremodSitesClient.music(modern);
        if (chosen != modern) cir.setReturnValue(chosen);
    }
}
