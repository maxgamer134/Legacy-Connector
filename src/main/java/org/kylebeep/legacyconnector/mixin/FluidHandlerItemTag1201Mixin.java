package org.kylebeep.legacyconnector.mixin;

import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStack;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ItemFluidTag1201;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A hosted mod's fluid item keeps its fluid where Forge did, in the stack's tag ({@link ItemFluidTag1201}); other mods' handlers are left alone. */
@Mixin(FluidHandlerItemStack.class)
public abstract class FluidHandlerItemTag1201Mixin {
    @Shadow
    @Final
    protected Supplier<DataComponentType<SimpleFluidContent>> componentType;

    @Shadow
    protected ItemStack container;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void legacyconnector$adopt(CallbackInfo ci) {
        if (ItemFluidTag1201.legacy(componentType)) ItemFluidTag1201.adopt(container);
    }

    @Inject(method = "getFluid", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$fromTag(CallbackInfoReturnable<FluidStack> cir) {
        if (ItemFluidTag1201.legacy(componentType)) cir.setReturnValue(ItemFluidTag1201.get(container));
    }

    @Inject(method = "setFluid", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$intoTag(FluidStack fluid, CallbackInfo ci) {
        if (!ItemFluidTag1201.legacy(componentType)) return;
        ItemFluidTag1201.set(container, fluid);
        ci.cancel();
    }

    @Inject(method = "setContainerToEmpty", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$outOfTag(CallbackInfo ci) {
        if (!ItemFluidTag1201.legacy(componentType)) return;
        ItemFluidTag1201.clear(container);
        ci.cancel();
    }
}
