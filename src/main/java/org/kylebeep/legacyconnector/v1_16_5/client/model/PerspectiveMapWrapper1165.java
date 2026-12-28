package org.kylebeep.legacyconnector.v1_16_5.client.model;

import com.google.common.collect.ImmutableMap;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Transformation;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.model.data.ModelData;
import net.neoforged.neoforge.common.util.TransformationHelper;
import net.minecraft.util.TriState;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Forge 36's {@code PerspectiveMapWrapper} (removed in Forge 41): a baked model with one transformation per display context, applied when the item is
 * drawn. Forge 36 asked {@code handlePerspective} and mirrored the answer for the left hand itself; NeoForge asks {@code applyTransform}, which does
 * both here. Its statics read the transformations of a model state or of the vanilla item transforms.
 */
public class PerspectiveMapWrapper1165 implements BakedModel {
    private final BakedModel parent;
    private final ImmutableMap<ItemDisplayContext, Transformation> transforms;
    private final ItemOverrides overrides;

    public PerspectiveMapWrapper1165(BakedModel parent, ImmutableMap<ItemDisplayContext, Transformation> transforms) {
        this.parent = parent;
        this.transforms = transforms;
        this.overrides = new Overrides(this);
    }

    public PerspectiveMapWrapper1165(BakedModel parent, ModelState state) {
        this(parent, getTransforms(state));
    }

    /** The part transformation of every display context of {@code state} that is not the identity. */
    public static ImmutableMap<ItemDisplayContext, Transformation> getTransforms(ModelState state) {
        Map<ItemDisplayContext, Transformation> map = new EnumMap<>(ItemDisplayContext.class);
        for (ItemDisplayContext context : ItemDisplayContext.values()) {
            Transformation t = PartTransforms1165.of(state, context);
            if (!t.isIdentity()) map.put(context, t);
        }
        return ImmutableMap.copyOf(map);
    }

    /** The vanilla item transforms as transformations (Forge 36's {@code TransformationHelper.toTransformation}), identity ones left out. */
    public static ImmutableMap<ItemDisplayContext, Transformation> getTransforms(ItemTransforms transforms) {
        Map<ItemDisplayContext, Transformation> map = new EnumMap<>(ItemDisplayContext.class);
        for (ItemDisplayContext context : ItemDisplayContext.values()) {
            Transformation t = toTransformation(transforms.getTransform(context));
            if (!t.isIdentity()) map.put(context, t);
        }
        return ImmutableMap.copyOf(map);
    }

    static Transformation toTransformation(ItemTransform transform) {
        if (transform == null || transform.equals(ItemTransform.NO_TRANSFORM)) return Transformation.identity();
        Quaternionf rotation = TransformationHelper.quatFromXYZ(transform.rotation, true);
        return new Transformation(new Vector3f(transform.translation), rotation, new Vector3f(transform.scale), null);
    }

    /** Applies the context's transformation to {@code pose} and answers {@code model} (Forge 36 pushed it on the pose; the caller's pose is moved here). */
    public static BakedModel handlePerspective(BakedModel model, ImmutableMap<ItemDisplayContext, Transformation> transforms, ItemDisplayContext context,
            PoseStack pose) {
        Transformation t = transforms.get(context);
        if (t != null) apply(t, pose);
        return model;
    }

    public static BakedModel handlePerspective(BakedModel model, ModelState state, ItemDisplayContext context, PoseStack pose) {
        Transformation t = PartTransforms1165.of(state, context);
        if (!t.isIdentity()) apply(t, pose);
        return model;
    }

    static void apply(Transformation t, PoseStack pose) {
        if (t.isIdentity()) return;
        Vector3f translation = t.getTranslation();
        pose.translate(translation.x(), translation.y(), translation.z());
        pose.mulPose(t.getLeftRotation());
        Vector3f scale = t.getScale();
        pose.scale(scale.x(), scale.y(), scale.z());
        pose.mulPose(t.getRightRotation());
    }

    /**
     * A layer model's {@code applyTransform}: its {@code handlePerspective}, mirrored for the left hand as Forge 36's
     * {@code ForgeHooksClient.handleCameraTransforms} did. A mod's subclass with a {@code handlePerspective} of its own is mirrored by its caller
     * (ClientHooksLegacyPerspectiveMixin).
     */
    static BakedModel mirrored(BakedModel self, PoseStack pose, boolean leftHand, java.util.function.Function<PoseStack, BakedModel> perspective) {
        if (!leftHand || org.kylebeep.legacyconnector.core.client.LegacyPerspective.legacy(self)) return perspective.apply(pose);
        return org.kylebeep.legacyconnector.core.client.LegacyPerspective.apply(pose, true, perspective);
    }

    /** Forge 36's instance {@code handlePerspective(context, pose)}. */
    public BakedModel handlePerspective(ItemDisplayContext context, PoseStack pose) {
        return handlePerspective(this, transforms, context, pose);
    }

    public boolean doesHandlePerspectives() {
        return true;
    }

    @Override
    public BakedModel applyTransform(ItemDisplayContext context, PoseStack pose, boolean leftHand) {
        return mirrored(this, pose, leftHand, p -> handlePerspective(context, p));
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
        return parent.getQuads(state, side, random);
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data, RenderType renderType) {
        return parent.getQuads(state, side, random, data, renderType);
    }

    /** Forge 36's {@code getQuads(state, side, random, extraData)}. */
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data) {
        return parent.getQuads(state, side, random, data, null);
    }

    @Override
    public boolean useAmbientOcclusion() {
        return parent.useAmbientOcclusion();
    }

    @Override
    public TriState useAmbientOcclusion(BlockState state, ModelData data, RenderType renderType) {
        return parent.useAmbientOcclusion(state, data, renderType);
    }

    @Override
    public boolean isGui3d() {
        return parent.isGui3d();
    }

    @Override
    public boolean usesBlockLight() {
        return parent.usesBlockLight();
    }

    @Override
    public boolean isCustomRenderer() {
        return parent.isCustomRenderer();
    }

    @Override
    public TextureAtlasSprite getParticleIcon() {
        return parent.getParticleIcon();
    }

    @Override
    public TextureAtlasSprite getParticleIcon(ModelData data) {
        return parent.getParticleIcon(data);
    }

    @Override
    public ItemTransforms getTransforms() {
        return ItemTransforms.NO_TRANSFORMS;
    }

    @Override
    public ItemOverrides getOverrides() {
        return overrides;
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        return parent.getModelData(level, pos, state, data);
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        return parent.getRenderTypes(state, random, data);
    }

    @Override
    public List<RenderType> getRenderTypes(ItemStack stack, boolean fabulous) {
        return parent.getRenderTypes(stack, fabulous);
    }

    @Override
    public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
        return parent.getRenderPasses(stack, fabulous);
    }

    /** The parent's overrides; a model they choose keeps this wrapper's transformations (Forge 36's {@code OverrideListWrapper}). */
    private static final class Overrides extends ItemOverrides {
        private final PerspectiveMapWrapper1165 wrapper;

        Overrides(PerspectiveMapWrapper1165 wrapper) {
            this.wrapper = wrapper;
        }

        @Override
        public BakedModel resolve(BakedModel model, ItemStack stack, ClientLevel level, LivingEntity entity, int seed) {
            BakedModel chosen = wrapper.parent.getOverrides().resolve(wrapper.parent, stack, level, entity, seed);
            if (chosen == null || chosen == wrapper.parent) return wrapper;
            return new PerspectiveMapWrapper1165(chosen, wrapper.transforms);
        }
    }
}
