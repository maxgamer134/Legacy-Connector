package org.kylebeep.legacyconnector.v1_14_4.client.model;

import com.google.common.collect.ImmutableMap;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Transformation;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import javax.vecmath.Matrix4f;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import org.apache.commons.lang3.tuple.Pair;
import org.kylebeep.legacyconnector.v1_16_5.client.model.PerspectiveMapWrapper1165;

/** Forge 28's {@code PerspectiveMapWrapper}: {@link PerspectiveMapWrapper1165} on {@link TRSRTransformation1144}s (about the block's corner in the map). */
public class PerspectiveMapWrapper1144 extends PerspectiveMapWrapper1165 {
    private final ImmutableMap<ItemDisplayContext, TRSRTransformation1144> transforms;

    public PerspectiveMapWrapper1144(BakedModel parent, ImmutableMap<ItemDisplayContext, TRSRTransformation1144> transforms) {
        super(parent, toModern(transforms));
        this.transforms = transforms;
    }

    public PerspectiveMapWrapper1144(BakedModel parent, IModelState1144 state) {
        this(parent, getTransforms(state));
    }

    static ImmutableMap<ItemDisplayContext, Transformation> toModern(ImmutableMap<ItemDisplayContext, TRSRTransformation1144> transforms) {
        ImmutableMap.Builder<ItemDisplayContext, Transformation> out = ImmutableMap.builder();
        transforms.forEach((context, t) -> out.put(context, States1144.toModern(t)));
        return out.build();
    }

    public static ImmutableMap<ItemDisplayContext, TRSRTransformation1144> getTransforms(IModelState1144 state) {
        return getTransformsWithFallback(state, ItemTransforms.NO_TRANSFORMS);
    }

    /** Raw: it hides the 1.16.5 method of the same descriptor, whose map holds Minecraft's transformations. */
    @SuppressWarnings("rawtypes")
    public static ImmutableMap getTransforms(ItemTransforms transforms) {
        return getTransformsWithFallback(null, transforms);
    }

    public static ImmutableMap<ItemDisplayContext, TRSRTransformation1144> getTransformsWithFallback(IModelState1144 state, ItemTransforms transforms) {
        Map<ItemDisplayContext, TRSRTransformation1144> map = new EnumMap<>(ItemDisplayContext.class);
        for (ItemDisplayContext context : ItemDisplayContext.values()) {
            Optional<TRSRTransformation1144> t = state == null ? Optional.empty() : States1144.applyPart(state, context);
            if (t.isPresent()) map.put(context, t.get());
            else if (transforms.hasTransform(context)) {
                map.put(context, TRSRTransformation1144.blockCenterToCorner(TRSRTransformation1144.from(transforms.getTransform(context))));
            }
        }
        return ImmutableMap.copyOf(map);
    }

    private static Pair<? extends BakedModel, Matrix4f> pair(BakedModel model, TRSRTransformation1144 t) {
        return Pair.of(model, t == null || t.isIdentity() ? null : TRSRTransformation1144.blockCornerToCenter(t).getMatrixVec());
    }

    public static Pair<? extends BakedModel, Matrix4f> handlePerspective(BakedModel model, ImmutableMap<ItemDisplayContext, TRSRTransformation1144> transforms,
            ItemDisplayContext context) {
        return pair(model, transforms.get(context));
    }

    public static Pair<? extends BakedModel, Matrix4f> handlePerspective(BakedModel model, IModelState1144 state, ItemDisplayContext context) {
        return pair(model, States1144.applyPart(state, context).orElse(null));
    }

    public Pair<? extends BakedModel, Matrix4f> handlePerspective(ItemDisplayContext context) {
        return handlePerspective(this, transforms, context);
    }

    @Override
    public BakedModel applyTransform(ItemDisplayContext context, PoseStack pose, boolean leftHand) {
        return Perspective1144.apply(handlePerspective(context), pose, leftHand);
    }
}
