package org.kylebeep.legacyconnector.v1_18_2.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.Identifier;

/**
 * A call of 1.18.2's {@code HumanoidArmorLayer.renderModel(pose, buffers, light, foil, model, r, g, b, texture)} from a mod's mixin shadow: the layer's
 * {@code HumanoidArmorLayerLegacy1182Mixin} puts the method back, which a shadow cannot attach to (Mixin checks the class as it was), so the call
 * comes here and runs the put-back method.
 */
public final class ArmorLayers1182 {
    private ArmorLayers1182() {}

    private static volatile MethodHandle putBack;

    public static void renderModel(HumanoidArmorLayer<?, ?, ?> layer, PoseStack pose, MultiBufferSource buffers, int light, boolean foil, Model model,
            float r, float g, float b, Identifier texture) {
        try {
            putBack().invoke(layer, pose, buffers, light, foil, model, r, g, b, texture);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }

    private static MethodHandle putBack() throws ReflectiveOperationException {
        MethodHandle h = putBack;
        if (h == null) {
            Method m = HumanoidArmorLayer.class.getDeclaredMethod("renderModel", PoseStack.class, MultiBufferSource.class, int.class, boolean.class, Model.class,
                    float.class, float.class, float.class, Identifier.class);
            m.setAccessible(true);
            putBack = h = MethodHandles.lookup().unreflect(m);
        }
        return h;
    }
}
