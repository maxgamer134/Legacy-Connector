package legacyconnector.v1_12_2.net.minecraftforge.client.model;

import java.util.List;
import java.util.function.Function;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BakedQuad;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemOverrideList;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.VertexFormat;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.animation.AnimationItemOverrideList;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.IModelState;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation;
import legacyconnector.v1_12_2.net.minecraftforge.common.property.IExtendedBlockState;
import legacyconnector.v1_12_2.net.minecraftforge.common.property.Properties;

/**
 * A baked model whose json has joints: asked with a block state that carries an animation ({@link Properties#AnimationProperty}) it answers the quads the
 * animation moved, as Forge's wrapper of a vanilla model did by baking the model again. Otherwise it is the model at rest. As an item's model its
 * overrides move it for a stack with an animation state machine.
 */
public final class AnimatedModel1122 extends BakedModelWrapper<IBakedModel> {
    private final ModelLoader.VanillaModelWrapper joints;
    private final IModelState rest;
    private final VertexFormat format;
    private final Function<ResourceLocation, TextureAtlasSprite> getter;
    /** The last answer: a draw asks once for each side. */
    private volatile Moved last;
    private ItemOverrideList overrides;

    private record Moved(IModelState by, IBakedModel model) {}

    AnimatedModel1122(IBakedModel still, ModelLoader.VanillaModelWrapper joints, IModelState rest, VertexFormat format,
            Function<ResourceLocation, TextureAtlasSprite> getter) {
        super(still);
        this.joints = joints;
        this.rest = rest;
        this.format = format;
        this.getter = getter;
    }

    @Override
    public ItemOverrideList getOverrides() {
        if (overrides == null) {
            overrides = AnimationItemOverrideList.mcc$over(joints, rest == null ? TRSRTransformation.identity() : rest, format, getter, super.getOverrides());
        }
        return overrides;
    }

    @Override
    public List<BakedQuad> getQuads(IBlockState state, EnumFacing side, long rand) {
        if (!(state instanceof IExtendedBlockState extended) || !extended.getUnlistedNames().contains(Properties.AnimationProperty)) return super.getQuads(state, side, rand);
        IModelState by = extended.getValue(Properties.AnimationProperty);
        if (by == null) return super.getQuads(state, side, rand);
        Moved moved = last;
        if (moved == null || moved.by != by) {
            IModelState whole = rest == null ? by : new ModelStateComposition(rest, by);
            // always from its own json, also when nothing moves: the model at rest may be the metadata's, which holds other parts
            last = moved = new Moved(by, joints.bake(whole, format, getter));
        }
        return moved.model.getQuads(extended.withProperty(Properties.AnimationProperty, null), side, rand);
    }
}
