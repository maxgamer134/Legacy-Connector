package org.kylebeep.legacyconnector.v1_18_2.fluids;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import org.kylebeep.legacyconnector.mixin.ClientExtensionsManagerAccess;
import org.kylebeep.legacyconnector.mixinplugin.LegacyHookTargets;

/**
 * Colours and textures of fluids whose {@code getAttributes()} a mod hooks: Forge 40 drew a fluid with what that method answered, 1.21.1 asks the fluid
 * type's client extension. Only when hooked, every extension is wrapped; where the hook answers other attributes than the layer's own, those answer.
 */
public final class HookedFluids1182 {
    /** The extensions before wrapping: a view of the fluid's own type must not ask the hook again. */
    private static final Map<FluidType, IClientFluidTypeExtensions> ORIGINAL = new ConcurrentHashMap<>();
    private static boolean wrapped;

    private HookedFluids1182() {}

    public static void install() {
        if (!LegacyHookTargets.hooked("net/minecraft/world/level/material/Fluid", "getAttributes",
                "()Lorg/kylebeep/legacyconnector/v1_18_2/fluids/FluidAttributes1182;")) return;
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Pre.class, e -> wrap());
    }

    static IClientFluidTypeExtensions original(FluidType type) {
        IClientFluidTypeExtensions o = ORIGINAL.get(type);
        return o != null ? o : IClientFluidTypeExtensions.of(type);
    }

    private static void wrap() {
        if (wrapped) return;
        wrapped = true;
        // existing keys only, their values change in place (as DispatcherFluids1165)
        for (Map.Entry<FluidType, IClientFluidTypeExtensions> e : ClientExtensionsManagerAccess.legacyconnector$fluidTypeExtensions().entrySet()) {
            ORIGINAL.put(e.getKey(), e.getValue());
            e.setValue(new Hooked(e.getValue(), source(e.getKey())));
        }
    }

    /** The fluid that stands for its type where the caller names none: the source of the type. */
    private static Fluid source(FluidType type) {
        Fluid any = null;
        for (Fluid f : BuiltInRegistries.FLUID) {
            if (f.getFluidType() != type) continue;
            if (f.isSource(f.defaultFluidState())) return f;
            if (any == null) any = f;
        }
        return any;
    }

    /** The hook's attributes of the fluid, null where it leaves the fluid's own. */
    static FluidAttributes1182 changed(Fluid fluid) {
        if (fluid == null) return null;
        FluidAttributes1182 a = Fluids1182.attributes(fluid);
        return a == null || a == Fluids1182.ownAttributes(fluid) ? null : a;
    }

    private static final class Hooked extends FluidExtensionView {
        private final Fluid source;

        Hooked(IClientFluidTypeExtensions original, Fluid source) {
            super(original);
            this.source = source;
        }

        @Override public int getTintColor() { var a = changed(source); return a == null ? original.getTintColor() : a.getColor(); }
        @Override public int getTintColor(FluidStack s) { var a = changed(s.getFluid()); return a == null ? original.getTintColor(s) : a.getColor(s); }
        @Override public int getTintColor(FluidState s, BlockAndTintGetter l, BlockPos p) { var a = changed(s.getType()); return a == null ? original.getTintColor(s, l, p) : a.getColor(l, p); }
        @Override public Identifier getStillTexture() { var a = changed(source); return a == null ? original.getStillTexture() : a.getStillTexture(); }
        @Override public Identifier getStillTexture(FluidStack s) { var a = changed(s.getFluid()); return a == null ? original.getStillTexture(s) : a.getStillTexture(s); }
        @Override public Identifier getStillTexture(FluidState s, BlockAndTintGetter l, BlockPos p) { var a = changed(s.getType()); return a == null ? original.getStillTexture(s, l, p) : a.getStillTexture(l, p); }
        @Override public Identifier getFlowingTexture() { var a = changed(source); return a == null ? original.getFlowingTexture() : a.getFlowingTexture(); }
        @Override public Identifier getFlowingTexture(FluidStack s) { var a = changed(s.getFluid()); return a == null ? original.getFlowingTexture(s) : a.getFlowingTexture(s); }
        @Override public Identifier getFlowingTexture(FluidState s, BlockAndTintGetter l, BlockPos p) { var a = changed(s.getType()); return a == null ? original.getFlowingTexture(s, l, p) : a.getFlowingTexture(l, p); }
        @Override public Identifier getOverlayTexture() { var a = changed(source); return a == null ? original.getOverlayTexture() : a.getOverlayTexture(); }
        @Override public Identifier getOverlayTexture(FluidStack s) { var a = changed(s.getFluid()); return a == null ? original.getOverlayTexture(s) : a.getOverlayTexture(); }
        @Override public Identifier getOverlayTexture(FluidState s, BlockAndTintGetter l, BlockPos p) { var a = changed(s.getType()); return a == null ? original.getOverlayTexture(s, l, p) : a.getOverlayTexture(); }
    }
}
