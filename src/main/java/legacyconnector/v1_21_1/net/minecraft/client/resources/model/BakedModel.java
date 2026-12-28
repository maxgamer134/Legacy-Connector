package legacyconnector.v1_21_1.net.minecraft.client.resources.model;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.ChunkRenderTypeSet;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.TriState;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.model.data.ModelData;
import org.jspecify.annotations.Nullable;

/** The baked model of Minecraft 1.21.1 and older. Newer versions split it into block state models and item models; hosted mods still make these. */
public interface BakedModel {
    List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random);

    boolean useAmbientOcclusion();

    boolean isGui3d();

    boolean usesBlockLight();

    boolean isCustomRenderer();

    TextureAtlasSprite getParticleIcon();

    ItemOverrides getOverrides();

    default ItemTransforms getTransforms() {
        return ItemTransforms.NO_TRANSFORMS;
    }

    default List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data,
            @Nullable RenderType renderType) {
        return getQuads(state, side, random);
    }

    default TriState useAmbientOcclusion(BlockState state, ModelData data, RenderType renderType) {
        return useAmbientOcclusion() ? TriState.DEFAULT : TriState.FALSE;
    }

    default BakedModel applyTransform(ItemDisplayContext context, PoseStack pose, boolean leftHand) {
        getTransforms().getTransform(context).apply(leftHand, pose.last());
        return this;
    }

    default ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        return data;
    }

    default TextureAtlasSprite getParticleIcon(ModelData data) {
        return getParticleIcon();
    }

    default ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        return RenderTypeHelper.layersOf(state);
    }

    default List<RenderType> getRenderTypes(ItemStack stack, boolean fabulous) {
        return List.of(RenderTypeHelper.getFallbackItemRenderType(stack, this, fabulous));
    }

    default List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
        return List.of(this);
    }
}
