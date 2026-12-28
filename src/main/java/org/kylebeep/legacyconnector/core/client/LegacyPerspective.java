package org.kylebeep.legacyconnector.core.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.Method;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/**
 * Forge 1.16.5 to 1.18.2 called a model's {@code handlePerspective(type, poseStack)} on a fresh pose stack and multiplied what it left on top into the
 * real one (flipped for the left hand): the default implementation, and many mods' models, push onto that stack and never pop. The translation
 * bridges the method to {@code applyTransform}, which NeoForge calls with the real stack, so each such push stayed on it ("Pose stack not empty" after
 * an item entity of Sophisticated Backpacks was drawn). A model whose class declares the legacy {@code handlePerspective} gets Forge's old call.
 */
public final class LegacyPerspective {
    private static final ClassValue<Boolean> LEGACY = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
                for (Method m : c.getDeclaredMethods()) {
                    Class<?>[] p = m.getParameterTypes();
                    if (m.getName().equals("handlePerspective") && p.length == 2 && p[0] == ItemDisplayContext.class && p[1] == PoseStack.class
                            && LegacyCallers.fromTranslatedJar(c)) return true;
                }
            }
            return false;
        }
    };

    private LegacyPerspective() {}

    public static boolean legacy(Object model) {
        return model != null && LEGACY.get(model.getClass());
    }

    /** Forge 1.18.2's handleCameraTransforms: {@code apply} runs on a fresh stack, its top is multiplied into {@code pose}'s. */
    public static BakedModel apply(PoseStack pose, boolean leftHand, java.util.function.Function<PoseStack, BakedModel> apply) {
        PoseStack fresh = new PoseStack();
        BakedModel result = apply.apply(fresh);
        Matrix4f m = new Matrix4f(fresh.last().pose());
        Matrix3f n = new Matrix3f(fresh.last().normal());
        if (leftHand) {
            Matrix4f flip = new Matrix4f().scaling(-1, 1, 1);
            m = new Matrix4f(flip).mul(m).mul(flip);
            Matrix3f flipN = new Matrix3f().scaling(-1, 1, 1);
            n = new Matrix3f(flipN).mul(n).mul(flipN);
        }
        pose.last().pose().mul(m);
        pose.last().normal().mul(n);
        return result;
    }
}
