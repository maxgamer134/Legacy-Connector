package org.kylebeep.legacyconnector.v1_18_2.fluids;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;

/**
 * The client half of 1.18.2 fluid attributes: the hosted mods' fluid types get client extensions that ask their attributes (textures, tint), their
 * textures go into the block atlas (Forge 40 stitched every fluid's textures), and a view over another mod's fluid reads that fluid's extension.
 * Until 1.18.2 the attributes, textures and colour included, were the same on both sides, so a dedicated server answers them too for the fluids of the
 * game and of the loader ({@link Served}); what another mod's fluid looks like only a client knows today (white, no textures).
 */
public final class FluidClient1182 {
    private FluidClient1182() {}

    private static boolean client() {
        return FMLEnvironment.dist.isClient();
    }

    /** A fluid may be asked while mods are still built, before the loader's types exist. */
    private static boolean is(net.minecraft.core.Holder<FluidType> loaders, FluidType type) {
        return loaders.isBound() && loaders.value() == type;
    }

    static int tint(FluidType type, FluidStack stack) {
        if (is(net.neoforged.neoforge.common.NeoForgeMod.EMPTY_TYPE, type)) return 0;
        if (!client()) return Served.of(type).color();
        return stack == null ? Client.ext(type).getTintColor() : Client.ext(type).getTintColor(stack);
    }

    static int tintAt(FluidType type, BlockAndTintGetter world, BlockPos pos) {
        if (!client() || is(net.neoforged.neoforge.common.NeoForgeMod.EMPTY_TYPE, type)) return tint(type, null);
        return Client.ext(type).getTintColor(world.getFluidState(pos), world, pos);
    }

    static ResourceLocation still(FluidType type, FluidStack stack) {
        if (!client()) return Served.of(type).still();
        return stack == null ? Client.ext(type).getStillTexture() : Client.ext(type).getStillTexture(stack);
    }

    static ResourceLocation flowing(FluidType type, FluidStack stack) {
        if (!client()) return Served.of(type).flowing();
        return stack == null ? Client.ext(type).getFlowingTexture() : Client.ext(type).getFlowingTexture(stack);
    }

    static ResourceLocation overlay(FluidType type) {
        return client() ? Client.ext(type).getOverlayTexture() : Served.of(type).overlay();
    }

    /** What Forge 36 ({@code ForgeHooks.createVanillaFluidAttributes}, {@code ForgeMod}) gave its own fluids, for a side without client extensions. */
    record Served(ResourceLocation still, ResourceLocation flowing, ResourceLocation overlay, int color) {
        private static final Served NONE = new Served(null, null, null, 0xFFFFFFFF);
        private static final Served WATER = new Served(mc("water_still"), mc("water_flow"), mc("water_overlay"), 0xFF3F76E4);
        private static final Served LAVA = new Served(mc("lava_still"), mc("lava_flow"), null, 0xFFFFFFFF);
        // the loader's milk: its textures carry the loader's name today, as the client's answer does
        private static final Served MILK = new Served(loader("milk_still"), loader("milk_flowing"), null, 0xFFFFFFFF);

        private static ResourceLocation mc(String name) {
            return ResourceLocation.withDefaultNamespace("block/" + name);
        }

        private static ResourceLocation loader(String name) {
            return ResourceLocation.fromNamespaceAndPath("neoforge", "block/" + name);
        }

        static Served of(FluidType type) {
            if (is(net.neoforged.neoforge.common.NeoForgeMod.WATER_TYPE, type)) return WATER;
            if (is(net.neoforged.neoforge.common.NeoForgeMod.LAVA_TYPE, type)) return LAVA;
            return net.neoforged.neoforge.common.NeoForgeMod.MILK_TYPE.asOptional().filter(t -> t == type).isPresent() ? MILK : NONE;
        }
    }

    static int waterColor(BlockAndTintGetter world, BlockPos pos, int fallback) {
        if (!client() || world == null || pos == null) return fallback;
        return net.minecraft.client.renderer.BiomeColors.getAverageWaterColor(world, pos) | 0xFF000000;
    }

    /** Client extensions of the registered types (the layer's {@code RegisterClientExtensionsEvent} listener). */
    public static void registerExtensions(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent e) {
        for (LegacyFluidType1182 type : Fluids1182.types()) e.registerFluidType(new Own(type.attributes()), type);
    }

    /** The textures of the registered types, for the block atlas. */
    public static void addTextures(Set<ResourceLocation> out) {
        for (LegacyFluidType1182 type : Fluids1182.types()) {
            try {
                type.attributes().getTextures().forEach(out::add);
            } catch (RuntimeException e) {
                // a mod's texture getter that needs a world: its default textures are in the block atlas through its blockstate models
            }
        }
    }

    private static final class Client {
        static net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions ext(FluidType type) {
            return HookedFluids1182.original(type);
        }
    }

    /** A hosted fluid type's client extension: every answer comes from the mod's attributes. */
    private static final class Own implements net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions {
        private final FluidAttributes1182 a;

        Own(FluidAttributes1182 a) {
            this.a = a;
        }

        @Override public int getTintColor() { return a.getColor(); }
        @Override public int getTintColor(FluidStack stack) { return a.getColor(stack); }
        @Override public int getTintColor(FluidState state, BlockAndTintGetter getter, BlockPos pos) { return a.getColor(getter, pos); }
        @Override public ResourceLocation getStillTexture() { return a.getStillTexture(); }
        @Override public ResourceLocation getStillTexture(FluidStack stack) { return a.getStillTexture(stack); }
        @Override public ResourceLocation getStillTexture(FluidState state, BlockAndTintGetter getter, BlockPos pos) { return a.getStillTexture(getter, pos); }
        @Override public ResourceLocation getFlowingTexture() { return a.getFlowingTexture(); }
        @Override public ResourceLocation getFlowingTexture(FluidStack stack) { return a.getFlowingTexture(stack); }
        @Override public ResourceLocation getFlowingTexture(FluidState state, BlockAndTintGetter getter, BlockPos pos) { return a.getFlowingTexture(getter, pos); }
        @Override public ResourceLocation getOverlayTexture() { return a.getOverlayTexture(); }
    }
}
