package org.kylebeep.legacyconnector.v1_14_4.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import javax.vecmath.Matrix4f;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import org.apache.commons.lang3.tuple.Pair;

/**
 * Forge 28's {@code IForgeBakedModel.handlePerspective(type)}: the model to draw and the matrix of the perspective (null for none); Forge 31 hands it the pose to
 * change instead. NeoForge asks {@code applyTransform}, which a mod's old method answers here.
 */
public final class Perspective1144 {
    private Perspective1144() {}

    /** A mod's baked model with the Forge 28 method. */
    public interface Source {
        Pair<? extends BakedModel, Matrix4f> handlePerspective(ItemDisplayContext context);
    }

    /** NeoForge's {@code applyTransform} of such a model. */
    public static BakedModel applyTransform(Object self, ItemDisplayContext context, PoseStack pose, boolean leftHand) {
        return apply(((Source) self).handlePerspective(context), pose, leftHand);
    }

    /** What Forge 28's {@code ForgeHooksClient.handleCameraTransforms} did with the answer; the left hand mirrors the matrix. */
    static BakedModel apply(Pair<? extends BakedModel, Matrix4f> pair, PoseStack pose, boolean leftHand) {
        if (pair.getRight() != null) {
            org.joml.Matrix4f m = TRSRTransformation1144.toMojang(pair.getRight());
            if (leftHand) m = new org.joml.Matrix4f().scaling(-1, 1, 1).mul(m).scale(-1, 1, 1);
            pose.mulPose(m);
        }
        return pair.getLeft();
    }

    /** {@code model.handlePerspective(type)} on any model. */
    public static Pair<? extends BakedModel, Matrix4f> handlePerspective(BakedModel model, ItemDisplayContext context) {
        if (model instanceof Source own) return own.handlePerspective(context);
        PoseStack pose = new PoseStack();
        BakedModel result = model.applyTransform(context, pose, false);
        return Pair.of(result, matrixOf(pose));
    }

    /** {@code super.handlePerspective(type)}: Forge's default, the model's display settings. */
    public static Pair<? extends BakedModel, Matrix4f> superHandlePerspective(Object self, ItemDisplayContext context) {
        if (self instanceof legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.BakedModelWrapper<?>) return superWrapper(self, context);
        return ofTransforms((BakedModel) self, context);
    }

    /** The wrapped model's answer, through NeoForge's {@code BakedModelWrapper.applyTransform} (the mod's class overrides that one with the bridge). */
    private static Pair<? extends BakedModel, Matrix4f> superWrapper(Object self, ItemDisplayContext context) {
        Class<?> caller = self.getClass();
        while (caller.getSuperclass() != null && !caller.getSuperclass().getName().startsWith("net.neoforged.")) caller = caller.getSuperclass();
        PoseStack pose = new PoseStack();
        BakedModel result;
        try {
            java.lang.invoke.MethodHandle h = org.kylebeep.legacyconnector.v1_20_1.migrate.SuperCalls.superMethod(self, caller.getName().replace('.', '/'),
                    "applyTransform", java.lang.invoke.MethodType.methodType(BakedModel.class, ItemDisplayContext.class, PoseStack.class, boolean.class));
            if (h == null) return ofTransforms((BakedModel) self, context);
            result = (BakedModel) h.invoke(context, pose, false);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException("super.handlePerspective of " + caller.getName(), t);
        }
        return Pair.of(result, matrixOf(pose));
    }

    private static Matrix4f matrixOf(PoseStack pose) {
        org.joml.Matrix4f m = pose.last().pose();
        return m.equals(new org.joml.Matrix4f(), 1.0E-6F) ? null : TRSRTransformation1144.toVecmath(m);
    }

    /** {@code ForgeHooksClient.handlePerspective(model, type)}. */
    public static Pair<? extends BakedModel, Matrix4f> ofTransforms(BakedModel model, ItemDisplayContext context) {
        TRSRTransformation1144 t = TRSRTransformation1144.from(model.getTransforms().getTransform(context));
        return Pair.of(model, t.isIdentity() ? null : t.getMatrixVec());
    }
}
