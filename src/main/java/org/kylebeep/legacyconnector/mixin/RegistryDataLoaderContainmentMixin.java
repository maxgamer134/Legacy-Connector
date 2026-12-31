package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.google.gson.JsonElement;
import com.mojang.serialization.Decoder;
import java.util.List;
import java.util.Map;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.WritableRegistry;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.kylebeep.legacyconnector.v1_20_1.migrate.DataContainment1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.KnownPackEntries1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * One data pack registry entry of a translated 1.20.1 mod that does not decode must not fail the whole registry load (1.21.1 does: no world can be
 * created, or it opens in safe mode). See {@link DataContainment1201}: the version of the pack below is used, or without one the entry is left out, and when others reference it they are left out too and
 * the load runs again (bounded). Packs that are not translated 1.20.1 mods keep the vanilla behaviour.
 */
@Mixin(RegistryDataLoader.class)
public abstract class RegistryDataLoaderContainmentMixin {
    @WrapOperation(method = "loadContentsFromManager", require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/resources/RegistryDataLoader;loadElementFromResource(Lnet/minecraft/core/WritableRegistry;Lcom/mojang/serialization/Decoder;Lnet/minecraft/resources/RegistryOps;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/server/packs/resources/Resource;Lnet/minecraft/core/RegistrationInfo;)V"))
    private static <E> void legacyconnector$containElement(WritableRegistry<E> registry, Decoder<E> codec, RegistryOps<JsonElement> ops, ResourceKey<E> key,
                                                           Resource resource, RegistrationInfo info, Operation<Void> original,
                                                           @Local(argsOnly = true) ResourceManager rm) {
        if (!DataContainment1201.legacyPack(resource.sourcePackId())) {
            original.call(registry, codec, ops, key, resource, KnownPackEntries1201.info(registry, key, resource, info));
            return;
        }
        if (DataContainment1201.dropped(key)) return;
        Exception why = null;
        if (!DataContainment1201.replaced(key)) {
            try {
                original.call(registry, codec, ops, key, resource, KnownPackEntries1201.info(registry, key, resource, info));
                return;
            } catch (Exception e) {
                why = e;
            }
        }
        // the version it replaced (vanilla's biome under a mod's old copy of it) takes its place
        for (Resource lower : DataContainment1201.below(rm, key, resource)) {
            try {
                original.call(registry, codec, ops, key, lower, KnownPackEntries1201.info(registry, key, lower, info));
                if (why != null) DataContainment1201.replace(key, lower, why);
                return;
            } catch (Exception e) {
                if (!DataContainment1201.legacyPack(lower.sourcePackId())) throw e;
                if (why == null) why = e;
            }
        }
        DataContainment1201.drop(key, resource, why != null ? why : new IllegalStateException("no version of it can be loaded"));
    }

    /** The registries a server sends: its enchantments answer to their former ids on the client too. */
    @Inject(method = "load(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceProvider;Lnet/minecraft/core/RegistryAccess;Ljava/util/List;)Lnet/minecraft/core/RegistryAccess$Frozen;",
            at = @At("RETURN"), require = 0)
    private static void legacyconnector$aliasesOfSyncedEnchantments(CallbackInfoReturnable<RegistryAccess.Frozen> cir) {
        org.kylebeep.legacyconnector.core.EnchantmentIds.addAliases(cir.getReturnValue());
        org.kylebeep.legacyconnector.core.PlainNames.addAliases(cir.getReturnValue());
    }

    @Inject(method = "logErrors", at = @At("HEAD"), require = 0)
    private static void legacyconnector$rememberErrors(Map<ResourceKey<?>, Exception> errors, CallbackInfo ci) {
        DataContainment1201.LAST_ERRORS.set(errors);
    }

    @WrapMethod(method = "load(Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/core/RegistryAccess;Ljava/util/List;)Lnet/minecraft/core/RegistryAccess$Frozen;", require = 0)
    private static RegistryAccess.Frozen legacyconnector$retryWithoutBrokenLegacyEntries(ResourceManager rm, RegistryAccess access,
                                                                                         List<RegistryDataLoader.RegistryData<?>> data, Operation<RegistryAccess.Frozen> original) {
        // 1.16 generators built while the dimensions decode take their noise settings from these (Generators1165.worldRegistries)
        org.kylebeep.legacyconnector.v1_16_5.world.Generators1165.registriesLoading(access);
        for (int attempt = 0; ; attempt++) {
            DataContainment1201.LAST_ERRORS.remove();
            try {
                RegistryAccess.Frozen loaded = original.call(rm, access, data);
                DataContainment1201.countUnresolvedOptionalTagEntries(rm, loaded, data);
                org.kylebeep.legacyconnector.core.worldgen.LegacyStructureNames.addAliases(loaded);
                org.kylebeep.legacyconnector.core.EnchantmentIds.addAliases(loaded);
                org.kylebeep.legacyconnector.core.PlainNames.addAliases(loaded);
                return loaded;
            } catch (IllegalStateException e) {
                if (attempt >= 5 || !DataContainment1201.prepareRetry(rm, data)) throw e;
            } finally {
                DataContainment1201.LAST_ERRORS.remove();
            }
        }
    }
}
