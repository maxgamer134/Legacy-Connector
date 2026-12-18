package org.kylepitcock.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleReloadInstance;
import net.minecraft.util.profiling.ProfilerFiller;
import org.kylepitcock.legacyconnector.core.event.GuardedReloadListeners;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A listener of a translated mod that a reload starts unguarded (registered some other way than the two guarded registration paths) is guarded when the
 * reload starts it: one that throws fails only itself, not the reload ({@link GuardedReloadListeners}; a guarded one is not wrapped again). Wraps the listener
 * start in the factory of {@code SimpleReloadInstance.of} (client resources and server data packs).
 */
@Mixin(SimpleReloadInstance.class)
public abstract class ReloadListenerContainMixin {
    @WrapOperation(method = "lambda$of$0", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/packs/resources/PreparableReloadListener;reload(Lnet/minecraft/server/packs/resources/PreparableReloadListener$PreparationBarrier;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;Lnet/minecraft/util/profiling/ProfilerFiller;Ljava/util/concurrent/Executor;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
    private static CompletableFuture<?> legacyconnector$guardListener(PreparableReloadListener listener, PreparableReloadListener.PreparationBarrier barrier,
            ResourceManager manager, ProfilerFiller prepareProfiler, ProfilerFiller applyProfiler, Executor background, Executor game,
            Operation<CompletableFuture<?>> original) {
        return original.call(GuardedReloadListeners.guard(listener), barrier, manager, prepareProfiler, applyProfiler, background, game);
    }
}
