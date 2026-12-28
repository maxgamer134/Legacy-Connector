package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.network.ClientPayloadHandler;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.payload.FrozenRegistrySyncCompletedPayload;
import net.neoforged.neoforge.registries.RegistrySnapshot;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;
import org.kylebeep.legacyconnector.v1_20_1.migrate.IdMappings1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A client took over a server's numeric ids: Forge posted its id mapping event then, NeoForge posts nothing ({@link IdMappings1201}). */
@Mixin(value = ClientPayloadHandler.class, remap = false)
public abstract class ClientPayloadHandlerIdMapping1201Mixin {
    @WrapOperation(method = "handle(Lnet/neoforged/neoforge/network/payload/FrozenRegistrySyncCompletedPayload;Lnet/neoforged/neoforge/network/handling/IPayloadContext;)V",
            at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/registries/RegistryManager;applySnapshot(Ljava/util/Map;Z)Ljava/util/Set;"), require = 0)
    private static Set<ResourceKey<?>> legacyconnector$idsChanged(Map<Identifier, RegistrySnapshot> snapshots, boolean allowMissing,
                                                                  Operation<Set<ResourceKey<?>>> original) {
        return legacyconnector$apply(snapshots, () -> original.call(snapshots, allowMissing));
    }

    /** The same call in earlier NeoForge 21.1 builds, which had a third argument. */
    @WrapOperation(method = "handle(Lnet/neoforged/neoforge/network/payload/FrozenRegistrySyncCompletedPayload;Lnet/neoforged/neoforge/network/handling/IPayloadContext;)V",
            at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/registries/RegistryManager;applySnapshot(Ljava/util/Map;ZZ)Ljava/util/Set;"), require = 0)
    private static Set<ResourceKey<?>> legacyconnector$idsChangedOldBuild(Map<Identifier, RegistrySnapshot> snapshots, boolean allowMissing, boolean localWorld,
                                                                          Operation<Set<ResourceKey<?>>> original) {
        return legacyconnector$apply(snapshots, () -> original.call(snapshots, allowMissing, localWorld));
    }

    @Unique
    private static Set<ResourceKey<?>> legacyconnector$apply(Map<Identifier, RegistrySnapshot> snapshots, Supplier<Set<ResourceKey<?>>> original) {
        if (!Forge1201Runtime.active()) return original.get();
        var changes = IdMappings1201.changes(snapshots);
        Set<ResourceKey<?>> missing = original.get();
        // with missing entries the client refuses the server and goes back to its own ids, below
        if (missing.isEmpty()) IdMappings1201.post(changes, false);
        return missing;
    }

    /**
     * The client refuses the server and is back on its own ids. Earlier 21.1 builds only disconnect here: with entries missing nothing was
     * announced, so nothing is taken back (a failure after the ids were applied stays unannounced there).
     */
    @Inject(method = "handle(Lnet/neoforged/neoforge/network/payload/FrozenRegistrySyncCompletedPayload;Lnet/neoforged/neoforge/network/handling/IPayloadContext;)V",
            at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/registries/RegistryManager;revertToFrozen()V", shift = At.Shift.AFTER), require = 0)
    private static void legacyconnector$idsReverted(FrozenRegistrySyncCompletedPayload payload, IPayloadContext context, CallbackInfo ci) {
        IdMappings1201.onReverted();
    }
}
