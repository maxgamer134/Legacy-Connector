package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A failed resource reload is put on the translated mod that threw, before Minecraft drops the packs and reloads (ReloadFailure1201).
 * Save a separate copy of the pack selection for diagnosis and manual recovery. A mod frame does not rule out malformed pack assets;
 * Minecraft must be allowed to disable the packs, including on the next start.
 */
@Mixin(Minecraft.class)
public abstract class MinecraftReloadFailureMixin {
    @Shadow
    @Final
    public Options options;

    @Inject(method = "clearResourcePacksOnError", at = @At("HEAD"))
    private void legacyconnector$reportReloadFailure(Throwable throwable, Component message, @Coerce Object cookie, CallbackInfo ci) {
        org.kylepitcock.legacyconnector.v1_20_1.ReloadFailure1201.report(throwable);
        try {
            String blamed = org.kylepitcock.legacyconnector.core.event.GuardedReloadListeners.blame(throwable);
            if (blamed != null && options != null && !options.resourcePacks.isEmpty()) {
                org.kylepitcock.legacyconnector.v1_20_1.ReloadFailure1201.backupPacks(
                        net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().resolve(".legacyconnector/resource-packs-before-reload-failure.json"),
                        blamed, options.resourcePacks, options.incompatibleResourcePacks);
            }
        } catch (RuntimeException | LinkageError ignored) {
            // keeping the packs never changes Minecraft's own recovery
        }
    }

}
