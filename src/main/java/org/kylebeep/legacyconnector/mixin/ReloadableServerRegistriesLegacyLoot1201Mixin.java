package org.kylebeep.legacyconnector.mixin;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.core.WritableRegistry;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.ReloadableServerRegistries;
import net.minecraft.server.packs.resources.ResourceManager;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyLootData;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LootTableRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.20.1 mods add loot tables they build in code by hooking {@code LootDataManager.apply}, the step of each loot load that collects the parsed loot
 * data. 1.21.1 loads loot into reloadable registries instead; just before it freezes and validates them, the layer runs the 1.20.1 step
 * ({@link LegacyLootData#reloaded}) and registers what those hooks added, so the tables reach the game as data pack entries would.
 */
@Mixin(ReloadableServerRegistries.class)
public abstract class ReloadableServerRegistriesLegacyLoot1201Mixin {
    @Inject(method = "reload", at = @At("HEAD"), require = 0)
    private static void legacyconnector$lootLoadBegins(LayeredRegistryAccess<RegistryLayer> access, ResourceManager resources, Executor executor,
            CallbackInfoReturnable<CompletableFuture<LayeredRegistryAccess<RegistryLayer>>> cir) {
        LootTableRegistries.loadBegins(access);
    }

    @Inject(method = "reload", at = @At("RETURN"), require = 0)
    private static void legacyconnector$lootLoadEnds(LayeredRegistryAccess<RegistryLayer> access, ResourceManager resources, Executor executor,
            CallbackInfoReturnable<CompletableFuture<LayeredRegistryAccess<RegistryLayer>>> cir) {
        LootTableRegistries.endsWith(cir.getReturnValue());
    }

    @Inject(method = "apply", at = @At("HEAD"), require = 0)
    private static void legacyconnector$legacyLootHooks(LayeredRegistryAccess<RegistryLayer> access, List<WritableRegistry<?>> registries,
            CallbackInfoReturnable<LayeredRegistryAccess<RegistryLayer>> cir) {
        LootTableRegistries.parsed();
        try {
            LegacyLootData.reloaded(registries);
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Loot").warn("Legacy loot hooks failed; the loot data packs load without them", e);
        } finally {
            LootTableRegistries.loadEnds();
        }
    }
}
