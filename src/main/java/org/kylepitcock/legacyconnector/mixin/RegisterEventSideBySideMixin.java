package org.kylepitcock.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.kylepitcock.legacyconnector.v1_20_1.SideBySideRegistry1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A side-by-side library copy does not register entries in its native build's namespace ({@link SideBySideRegistry1201}). A translated mod that registers a
 * second object under a {@code minecraft} name (a Forge registry override; two 1.19.2 mods replacing the same vanilla enchantment through their deferred
 * registers) is a Forge registry override, handled as for the layer's Forge registries ({@code ForgeApi1201.vanillaOverride}: the replacement takes the
 * slot while the registry is open, the last one wins as on Forge); the call answers the entry the name holds afterwards.
 */
@Mixin(RegisterEvent.class)
public abstract class RegisterEventSideBySideMixin {
    @WrapOperation(method = "*", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/Registry;register(Lnet/minecraft/core/Registry;Lnet/minecraft/resources/ResourceLocation;Ljava/lang/Object;)Ljava/lang/Object;"),
            require = 0)
    private Object legacyconnector$sideBySideNamespace(Registry<Object> registry, ResourceLocation id, Object value, Operation<Object> original) {
        if (SideBySideRegistry1201.leaveOut(id)) return value;
        if ("minecraft".equals(id.getNamespace()) && registry.containsKey(id) && translatedModActive()
                && legacyconnector.v1_20_1.ForgeApi1201.vanillaOverride(registry, id, value)) {
            return registry.get(id);
        }
        return original.call(registry, id, value);
    }

    private static boolean translatedModActive() {
        try {
            net.neoforged.fml.ModContainer c = net.neoforged.fml.ModLoadingContext.get().getActiveContainer();
            return c != null && org.kylepitcock.legacyconnector.v1_20_1.Forge1201Runtime.modIds().contains(c.getModId());
        } catch (RuntimeException e) {
            return false;
        }
    }
}
