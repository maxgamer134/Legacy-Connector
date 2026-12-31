package org.kylebeep.legacyconnector.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Before NeoForge opens a world's server config files, the in-memory defaults the layer gave legacy mods' server configs while loading are dropped
 * ({@code EarlyServerConfigs1201.beforeWorldConfigs}), so the open does not warn once per server config that it was already loaded, and the world gets the files of legacy
 * mods' server configs ({@code intoWorld}).
 */
@Mixin(targets = "net.neoforged.neoforge.server.ServerLifecycleHooks")
public abstract class ServerConfigDefaultsDropMixin {
    @Inject(method = "handleServerAboutToStart", at = @At("HEAD"), require = 0)
    private static void legacyconnector$dropDefaults(net.minecraft.server.MinecraftServer server, CallbackInfo ci) {
        org.kylebeep.legacyconnector.v1_20_1.migrate.EarlyServerConfigs1201.beforeWorldConfigs();
        org.kylebeep.legacyconnector.v1_20_1.migrate.EarlyServerConfigs1201.intoWorld(
                server.getWorldPath(new net.minecraft.world.level.storage.LevelResource("serverconfig")),
                !server.getWorldData().overworldData().isInitialized());
    }
}
