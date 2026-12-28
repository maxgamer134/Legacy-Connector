package org.kylebeep.legacyconnector.fabric.v1_18_2;

import java.util.function.Supplier;
import net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.fabricmc.fabric.api.transfer.v1.client.fluid.FluidVariantRenderHandler;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182;

/** Client calls of Fabric API 1.18.2: how a fluid variant looks and is named, and models that draw themselves with a {@code Random}. */
public final class FabricRenderingClient1182 {
    private FabricRenderingClient1182() {}

    /** A fluid's name is an attribute of the fluid on both sides since 1.19, not of its renderer. */
    public static Component getName(FluidVariantRenderHandler handler, FluidVariant variant) {
        return FluidVariantAttributes.getName(variant);
    }

    public static boolean fillsFromTop(FluidVariantRenderHandler handler, FluidVariant variant) {
        return FluidVariantAttributes.isLighterThanAir(variant);
    }

    public static TextureAtlasSprite getSprite(FluidVariantRenderHandler handler, FluidVariant variant) {
        TextureAtlasSprite[] sprites = handler.getSprites(variant);
        return sprites == null ? null : sprites[0];
    }

    public static int getColor(FluidVariantRenderHandler handler, FluidVariant variant) {
        return handler.getColor(variant, null, null);
    }

    /** What a mod's own {@code getSprite} answers, as the still and the flowing sprite. */
    public static TextureAtlasSprite[] sprites(TextureAtlasSprite sprite) {
        return sprite == null ? null : new TextureAtlasSprite[] {sprite, sprite};
    }

    /** A mod's supplier of a {@code Random} for a model, which takes one of a {@code RandomSource}; the type is not in the descriptor. */
    private static Supplier<RandomSource> sources(Supplier<?> randoms) {
        return randoms == null ? null : () -> Random1182.source((Object) randoms.get());
    }

    public static void emitBlockQuads(FabricBakedModel model, BlockAndTintGetter level, BlockState state, BlockPos pos, Supplier<?> randoms, RenderContext context) {
        model.emitBlockQuads(level, state, pos, sources(randoms), context);
    }

    public static void emitItemQuads(FabricBakedModel model, ItemStack stack, Supplier<?> randoms, RenderContext context) {
        model.emitItemQuads(stack, sources(randoms), context);
    }
}
