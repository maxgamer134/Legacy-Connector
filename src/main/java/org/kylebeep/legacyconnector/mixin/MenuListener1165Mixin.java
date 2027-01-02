package org.kylebeep.legacyconnector.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerListener;
import org.kylebeep.legacyconnector.v1_16_5.migrate.BlockItem1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Up to 1.16.5 a menu told a new listener all its contents before it looked for changes; 1.17 dropped that call with the method. Here, and not at the mods'
 * calls, because a mod's menu may override {@code addSlotListener} and reach the game's through its super call. Only listeners of mods of those versions that
 * bring the method hear it ({@link BlockItem1165#listenerAdded}); one that is already in the list is not added and hears nothing.
 */
@Mixin(AbstractContainerMenu.class)
public abstract class MenuListener1165Mixin {
    /**
     * Up to 1.16.5 the player was a listener itself, and mods that open their menus by hand add it ({@code menu.addSlotListener(player)}). 1.21.1's player is
     * none (an {@code IncompatibleClassChangeError} at the first slot it was told): it takes the menu as it takes one it opens.
     */
    @Inject(method = "addSlotListener", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$playerListens1165(ContainerListener listener, CallbackInfo ci) {
        if ((Object) listener instanceof ServerPlayer player && !((Object) listener instanceof ContainerListener)) {
            player.initMenu((AbstractContainerMenu) (Object) this);
            ci.cancel();
        }
    }

    @Inject(method = "addSlotListener", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;broadcastChanges()V"), require = 0)
    private void legacyconnector$listenerAdded1165(ContainerListener listener, CallbackInfo ci) {
        BlockItem1165.listenerAdded(listener, (AbstractContainerMenu) (Object) this);
    }
}
