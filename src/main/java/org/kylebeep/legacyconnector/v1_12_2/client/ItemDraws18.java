package org.kylebeep.legacyconnector.v1_12_2.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Matrix4f;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/**
 * Items a 1.8 mod's own renderer draws (a pedestal, a mob's hand). 1.8's RenderItem drew every model at half its size and a flat one, or in the hands
 * ItemRenderer a solid one, at twice that; the item models of today have those steps, and the turns 1.8's own hand, slot and item frame made
 * around them, in their transforms. A mod that called RenderItem itself had made its own steps, so the game's are taken out for it.
 *
 * <p>Limit: a dropped item's model ({@code GROUND}) that a mod builds in code from the transform of a game's model lies up to 3 pixels too high.
 * Item transforms a mod turns into matrices itself ({@code new TRSRTransformation(ItemTransformVec3f)}, {@code PerspectiveMapWrapper.getTransforms})
 * turn about x, y, z as in 1.12.2, not about y, x, z as in 1.8.9.</p>
 */
public final class ItemDraws18 {
    private static final StackWalker WALKER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);
    private static final Class<?> ITEMS = legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderItem.class,
            HANDS = legacyconnector.v1_12_2.net.minecraft.client.renderer.ItemRenderer.class;
    private static Boolean hosted;

    private ItemDraws18() {}

    /** Moves {@code pose} for a draw with a transform; the caller has pushed it. */
    public static void before(PoseStack pose, ItemDisplayContext context, BakedModel model) {
        int from = hosted() ? caller() : 0;
        if (from == 0) return;
        boolean lifted = !(model instanceof Models1122.ModernView view && CodeModels18.written(view.mcc$legacy()));
        pose.mulPose(step(context, model.isGui3d(), model.isCustomRenderer(), from == 2, lifted ? model.getTransforms().ground.scale.y() : 0));
    }

    /** The same for a draw of a model without a transform. */
    public static void before(PoseStack pose, BakedModel model) {
        if (hosted() && caller() != 0) pose.mulPose(half(model.isCustomRenderer()));
    }

    /** {@code hands}: called through ItemRenderer; {@code groundScale}: the model's height for {@code GROUND}, whose transform holds a lift. */
    static Matrix4f step(ItemDisplayContext context, boolean gui3d, boolean builtIn, boolean hands, float groundScale) {
        float size = (gui3d ? 1 : 2) * (hands && gui3d ? 2 : 1);
        Matrix4f games = CodeModels18.around(context, gui3d);
        if (games == null) return new Matrix4f().scaling(size).mul(half(builtIn));
        if (context == ItemDisplayContext.GROUND) games.translateLocal(0, groundScale * (gui3d ? 0.75F : 0.25F), 0);
        return new Matrix4f().scaling(size).mul(games.invert());
    }

    private static Matrix4f half(boolean builtIn) {
        Matrix4f m = new Matrix4f().scaling(0.5F);
        return builtIn ? m.rotateY((float) Math.PI) : m;
    }

    private static boolean hosted() {
        if (hosted == null) {
            boolean any = false;
            for (var mod : org.kylebeep.legacyconnector.core.LegacyMods.all()) {
                any |= mod.metadata != null && mod.metadata.has("sourceVersion") && mod.metadata.get("sourceVersion").getAsString().startsWith("1.8");
            }
            hosted = any;
        }
        return hosted;
    }

    /** 0: not a 1.8 mod's class calls RenderItem, 1: one does, 2: one calls it through ItemRenderer. */
    private static int caller() {
        return WALKER.walk(frames -> caller(frames.<Class<?>>map(StackWalker.StackFrame::getDeclaringClass).iterator(), LegacyCallers::sourceVersion));
    }

    /** {@code writtenFor}: the Minecraft version of a hosted jar's class, empty for one that runs as what it was written for. */
    static int caller(java.util.Iterator<Class<?>> classes, java.util.function.Function<Class<?>, String> writtenFor) {
        int by = 1;
        while (classes.hasNext()) {
            Class<?> c = classes.next();
            if (c == ItemDraws18.class || c == ITEMS) continue;
            if (c == HANDS) by = 2;
            else return writtenFor.apply(c).startsWith("1.8") ? by : 0;
        }
        return 0;
    }
}
