package org.kylepitcock.legacyconnector.v1_18_2.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;

/**
 * Calls whose 1.18.2 form (also 1.19.2's) lost or changed a parameter by 1.21.1 (forward stage B, mc-calls.tsv): the missing argument is taken from
 * where the old game took it.
 */
public final class Calls1182 {
    private Calls1182() {}

    /**
     * {@code renderStatic(stack, context, light, overlay, pose, buffers, seed)}: 1.19.4 added the level (for item property functions). 1.18.2's and
     * 1.19.2's level-less overload passed no level (null) to the full one, so item properties saw none; kept that way.
     */
    public static void renderStatic(ItemRenderer renderer, ItemStack stack, ItemDisplayContext context, int light, int overlay, PoseStack pose,
            MultiBufferSource buffers, int seed) {
        renderer.renderStatic(stack, context, light, overlay, pose, buffers, null, seed);
    }

    /** {@code drawInBatch(..., boolean seeThrough, background, light)}: 1.19.4 made the flag a display mode. */
    public static int drawInBatch(Font font, String text, float x, float y, int color, boolean shadow, Matrix4f matrix, MultiBufferSource buffers,
            boolean seeThrough, int background, int light) {
        return font.drawInBatch(text, x, y, color, shadow, matrix, buffers, mode(seeThrough), background, light);
    }

    public static int drawInBatch(Font font, Component text, float x, float y, int color, boolean shadow, Matrix4f matrix, MultiBufferSource buffers,
            boolean seeThrough, int background, int light) {
        return font.drawInBatch(text, x, y, color, shadow, matrix, buffers, mode(seeThrough), background, light);
    }

    public static int drawInBatch(Font font, FormattedCharSequence text, float x, float y, int color, boolean shadow, Matrix4f matrix,
            MultiBufferSource buffers, boolean seeThrough, int background, int light) {
        return font.drawInBatch(text, x, y, color, shadow, matrix, buffers, mode(seeThrough), background, light);
    }

    /** The 1.18.2/1.19.2 string overload with the bidirectional-text flag last. */
    public static int drawInBatch(Font font, String text, float x, float y, int color, boolean shadow, Matrix4f matrix, MultiBufferSource buffers,
            boolean seeThrough, int background, int light, boolean bidirectional) {
        return font.drawInBatch(text, x, y, color, shadow, matrix, buffers, mode(seeThrough), background, light, bidirectional);
    }

    private static Font.DisplayMode mode(boolean seeThrough) {
        return seeThrough ? Font.DisplayMode.SEE_THROUGH : Font.DisplayMode.NORMAL;
    }

    /** {@code NbtUtils.readBlockState(tag)}: 1.19.3 reads the block through a lookup; the built-in block registry is the one 1.18.2 read. */
    public static BlockState readBlockState(CompoundTag tag) {
        return NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), tag);
    }

    /** {@code ItemBlockRenderTypes.canRenderInLayer(state, type)} (Forge 40): whether the block's chunk layers hold the type. */
    public static boolean canRenderInLayer(BlockState state, RenderType type) {
        return ItemBlockRenderTypes.getRenderLayers(state).contains(type);
    }

    public static boolean canRenderInLayer(FluidState state, RenderType type) {
        return ItemBlockRenderTypes.getRenderLayer(state) == type;
    }

    /** {@code BonemealableBlock.isValidBonemealTarget(BlockGetter, pos, state, isClient)}: 1.20.2 takes a level reader and no flag. */
    public static boolean isValidBonemealTarget(BonemealableBlock block, BlockGetter level, BlockPos pos, BlockState state, boolean isClient) {
        return level instanceof LevelReader reader && block.isValidBonemealTarget(reader, pos, state);
    }

    /** {@code RegisterShadersEvent.getResourceManager()}: 1.19.3 hands out a resource provider; the shaders load from the client's manager. */
    public static ResourceManager shaderResources(RegisterShadersEvent event) {
        return event.getResourceProvider() instanceof ResourceManager manager ? manager : Minecraft.getInstance().getResourceManager();
    }

    /** {@code builder.withRandom(random)} on the 1.19.2 loot context builder stand-in, which takes a RandomSource. */
    public static org.kylepitcock.legacyconnector.v1_19_2.migrate.LegacyLootContextBuilder1192 lootWithRandom(
            org.kylepitcock.legacyconnector.v1_19_2.migrate.LegacyLootContextBuilder1192 builder, java.util.Random random) {
        return builder.withRandom(Random1182.source(random));
    }
}
