package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.function.Function;
import net.minecraft.server.MinecraftServer;
import org.kylebeep.legacyconnector.core.ServerStack;
import org.kylebeep.legacyconnector.core.ServerStartGuard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Records that a server thread was started ({@link ServerStartGuard}): a {@code main} that returns after this started a server. Its stack is larger ({@link ServerStack}). */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerSpinMixin {
    @Inject(method = "spin", at = @At("HEAD"))
    private static <S extends MinecraftServer> void legacyconnector$spinning(Function<Thread, S> factory, CallbackInfoReturnable<S> cir) {
        ServerStartGuard.spinning();
    }

    @WrapOperation(method = "spin", at = @At(value = "NEW", target = "(Ljava/lang/ThreadGroup;Ljava/lang/Runnable;Ljava/lang/String;)Ljava/lang/Thread;"), require = 0)
    private static Thread legacyconnector$deepStack(ThreadGroup group, Runnable run, String name, Operation<Thread> original) {
        return ServerStack.thread(group, run, name);
    }
}
