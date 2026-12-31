package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.kylebeep.legacyconnector.v1_20_1.LibraryEntries1201;
import org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ModOwners1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Every supplied registry entry passes {@code RegisterEvent.register(registry, name, supplier)}, whoever's deferred register holds it: an entry of a
 * translated mod that fails there becomes a stand-in instead of ending the event ({@link LibraryEntries1201}).
 */
@Mixin(RegisterEvent.class)
public abstract class RegisterEventStandInMixin {
    @WrapOperation(method = "register(Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/resources/ResourceLocation;Ljava/util/function/Supplier;)V",
            at = @At(value = "INVOKE", target = "Ljava/util/function/Supplier;get()Ljava/lang/Object;"), require = 0)
    private Object legacyconnector$standIn(Supplier<?> supplier, Operation<Object> original, @Local(argsOnly = true) ResourceKey<?> registry,
                                           @Local(argsOnly = true) ResourceLocation id) {
        return LibraryEntries1201.supply(() -> original.call(supplier), LoadGuard1201.containsRegisterEvents(), ModOwners1201::of,
                failure -> legacyconnector.v1_20_1.ForgeApi1201.standIn(registry, id.toString(), failure));
    }
}
