package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.registries.GameData;
import org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The registry events go to the mods one after the other; one translated mod's failing handler must not keep the event from the mods after it (and
 * make the game roll every registry back to vanilla). {@link LoadGuard1201#postInModOrder} posts them with that failure contained on its own mod.
 */
@Mixin(GameData.class)
public abstract class GameDataRegisterGuardMixin {
    @WrapOperation(method = "postRegisterEvents", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/fml/ModLoader;postEventWrapContainerInModOrder(Lnet/neoforged/bus/api/Event;)V"), require = 0)
    private static void legacyconnector$containRegister(Event event, Operation<Void> original) {
        // Logging repair is needed for native callbacks too, independently of failure containment.
        LoadGuard1201.postInModOrder(event);
        if (event instanceof net.neoforged.neoforge.registries.RegisterEvent done) {
            org.kylebeep.legacyconnector.v1_20_1.ObjectHolders1201.registered(done.getRegistryKey().location());
        }
    }

    /** After the last registry event, registries still open: Forge 40's last legacy event (RegistryEvent.Register<ForgeWorldPreset>, 1.18.2 jars). */
    @Inject(method = "postRegisterEvents", at = @At(value = "INVOKE", target = "Ljava/lang/RuntimeException;getSuppressed()[Ljava/lang/Throwable;", ordinal = 0),
            require = 0)
    private static void legacyconnector$afterRegisterEvents(CallbackInfo ci) {
        if (!org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.modIds().isEmpty()) {
            org.kylebeep.legacyconnector.v1_18_2.Registry1182.afterRegisterEvents();
        }
    }
}
