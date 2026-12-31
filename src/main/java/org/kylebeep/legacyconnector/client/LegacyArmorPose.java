package org.kylebeep.legacyconnector.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.Entity;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Poses legacy armor like modern armor. 1.7.10 and 1.12.2 armor models work out their own part angles from the legacy rules, so they ignored
 * everything that moves the wearer's modern model: animation mods (a gun mod's aiming and reloading arms), modern crouching, and the slim arm.
 * Modern Minecraft's armor layer copies the wearer's model pose onto the armor model ({@code HumanoidModel.copyPropertiesTo}); this does the
 * same for legacy armor. While a legacy armor layer draws, it names the armor model's six main parts here, and each version's
 * {@code ModelRenderer} takes the position and rotation of the matching part of the wearer's modern model instead of its own. Parts a mod adds
 * as children follow their parent. On a player with slim arms the arm parts are also narrowed from the classic 4-pixel box to the slim 3 pixels,
 * kept against the body side, unless the mod made them for slim arms already. Render thread only.
 */
public final class LegacyArmorPose {
    private static final Object[] LEGACY = new Object[6];
    private static final ModelPart[] MODERN = new ModelPart[6];
    /** Parts the armor model has posed away from the origin since {@link #begin} (see {@link #posed}). */
    private static final boolean[] POSED = new boolean[6];
    /** Where 1.7.10 to 1.12.2 pivoted the six parts sideways, in the order of {@link #begin}. */
    private static final float[] CLASSIC_X = {0.0F, 0.0F, -5.0F, 5.0F, -1.9F, 1.9F};
    /** Pixels the modern pose stands lower than the matrix the armor model draws in expects (see {@link #lowered}). */
    private static float lowered;
    private static boolean slim;
    private static boolean active;

    /** How far from its pivot the slim arm reaches away from the body, in pixels; the classic one reaches 3. */
    private static final float SLIM_REACH = 2.0F;

    /** A legacy model part. */
    public interface Part {
        /**
         * How far its boxes and those of the parts on it reach sideways from its pivot, in pixels and without what they are grown by: to the left
         * ({@code side} 1) or to the right (-1). Negative infinity without a box.
         */
        default float mcc$reach(int side, float scale) {
            return mcc$reach(new Vector3f(side, 0, 0), scale);
        }

        /** The support of the part's uninflated geometry along a direction in that part's local coordinates. */
        float mcc$reach(Vector3f direction, float scale);
    }

    /** The furthest corner along the direction, without allocating or visiting eight vertices. */
    public static float boxReach(Vector3f direction, float x1, float y1, float z1, float x2, float y2, float z2) {
        return Math.max(direction.x * x1, direction.x * x2) + Math.max(direction.y * y1, direction.y * y2)
                + Math.max(direction.z * z1, direction.z * z2);
    }

    /** Offsets are in blocks and pivots are in model units. Rotate the direction into the child's local coordinates. */
    public static float childReach(Part child, Vector3f direction, float scale, float x, float y, float z,
            float offsetX, float offsetY, float offsetZ, float angleX, float angleY, float angleZ) {
        float translation = direction.dot(x, y, z);
        if (scale != 0.0F) translation += direction.dot(offsetX, offsetY, offsetZ) / scale;
        Vector3f local = direction;
        if (angleX != 0 || angleY != 0 || angleZ != 0) {
            local = new Quaternionf().rotationZYX(angleZ, angleY, angleX).transformInverse(direction, new Vector3f());
        }
        return translation + child.mcc$reach(local, scale);
    }

    private LegacyArmorPose() {
    }

    /** The humanoid model the entity is drawn with this frame (already posed by the time its layers draw), or null. */
    public static HumanoidModel<?> modelOf(Entity entity) {
        if (entity == null) return null;
        var renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);
        // a legacy mob is drawn by the layer's own renderer, whose modern model is never posed: that armor keeps its legacy pose
        if (renderer.getClass().getName().startsWith("org.kylebeep.")) return null;
        return renderer instanceof LivingEntityRenderer<?, ?> living && living.getModel() instanceof HumanoidModel<?> humanoid ? humanoid : null;
    }

    /**
     * Starts drawing one armor piece: the legacy parts in the order head, body, right arm, left arm, right leg, left leg. Without a modern
     * humanoid model the legacy model keeps its own pose. {@link #end} must follow.
     */
    public static void begin(Entity wearer, HumanoidModel<?> modern, Object head, Object body, Object rightArm, Object leftArm, Object rightLeg, Object leftLeg) {
        end();
        if (modern == null) return;
        LEGACY[0] = head;
        LEGACY[1] = body;
        LEGACY[2] = rightArm;
        LEGACY[3] = leftArm;
        LEGACY[4] = rightLeg;
        LEGACY[5] = leftLeg;
        MODERN[0] = modern.head;
        MODERN[1] = modern.body;
        MODERN[2] = modern.rightArm;
        MODERN[3] = modern.leftArm;
        MODERN[4] = modern.rightLeg;
        MODERN[5] = modern.leftLeg;
        slim = wearer instanceof AbstractClientPlayer player && player.getSkin().model() == PlayerSkin.Model.SLIM;
        active = true;
    }

    /**
     * The armor model moves the matrix down itself as far as the wearer's modern parts stand lower already (1.12.2 on a sneaking wearer): the
     * parts are raised by these pixels until {@link #end}.
     */
    public static void lowered(float pixels) {
        if (active) lowered = pixels;
    }

    public static void end() {
        if (!active) return;
        lowered = 0.0F;
        java.util.Arrays.fill(LEGACY, null);
        java.util.Arrays.fill(MODERN, null);
        java.util.Arrays.fill(POSED, false);
        active = false;
    }

    /** The wearer's modern part that a legacy armor part named in {@link #begin} stands for, or null (no armor is being drawn, or another part). */
    public static ModelPart modernOf(Object part) {
        if (!active || part == null) return null;
        for (int i = 0; i < 6; i++) if (LEGACY[i] == part) return MODERN[i];
        return null;
    }

    /** Told by the biped model once it has posed a part: whether the pose turned or moved it at all. */
    public static void posed(Object part, boolean away) {
        if (!active || part == null) return;
        for (int i = 0; i < 6; i++) if (LEGACY[i] == part) POSED[i] = away;
    }

    /** Whether a part's offset (in blocks) takes it so far away that a mod can only have meant to hide it. */
    public static boolean outOfSight(float x, float y, float z) {
        return Math.abs(x) >= 16.0F || Math.abs(y) >= 16.0F || Math.abs(z) >= 16.0F;
    }

    /** Whether a part's own rotation point and angles are all zero. */
    public static boolean atOrigin(float x, float y, float z, float angleX, float angleY, float angleZ) {
        return x == 0.0F && y == 0.0F && z == 0.0F && angleX == 0.0F && angleY == 0.0F && angleZ == 0.0F;
    }

    /**
     * Called by a legacy model part in place of its own transform: when the part is one of the named armor parts, applies the matching modern
     * part's pose (and the slim narrowing) and answers true. {@code ownX} is the legacy part's own rotationPointX. {@code atOrigin}: the part's own
     * fields are all zero. A part posed before and now at the origin was put there by a model that applied the pose itself ({@code postRender}, then
     * its own movement, then the part at zero: a suit's opening faceplate); the wearer's pose on top turned it a second time.
     */
    public static boolean transform(Object part, PoseStack pose, float scale, float ownX, boolean atOrigin) {
        if (!active || part == null) return false;
        int i = 0;
        while (i < 6 && LEGACY[i] != part) i++;
        if (i == 6 || atOrigin && POSED[i]) return false;
        ModelPart m = MODERN[i];
        pose.translate(sideways(i, m.x, ownX) * scale, (m.y - lowered) * scale, m.z * scale);
        if (m.xRot != 0 || m.yRot != 0 || m.zRot != 0) pose.mulPose(new Quaternionf().rotationZYX(m.zRot, m.yRot, m.xRot));
        if (m.xScale != 1.0F || m.yScale != 1.0F || m.zScale != 1.0F) pose.scale(m.xScale, m.yScale, m.zScale);
        if (slim && (i == 2 || i == 3) && narrows(((Part) part).mcc$reach(i == 2 ? -1 : 1, scale))) {
            // the classic arm box spans x -3..1 (right) and -1..3 (left) around its pivot, the slim one -2..1 and -1..2
            float edge = (i == 2 ? 1.0F : -1.0F) * scale;
            pose.translate(edge, 0.0F, 0.0F);
            pose.scale(0.75F, 1.0F, 1.0F);
            pose.translate(-edge, 0.0F, 0.0F);
        }
        return true;
    }

    /**
     * Whether an arm that reaches so far is narrowed for a slim wearer. One that ends where the slim arm does was made for it (a suit with a second
     * set of arm boxes, 3 pixels wide): narrowed again it was thinner than the arm in it. One without boxes is drawn by the mod itself in the classic place.
     */
    static boolean narrows(float reach) {
        // Rotating a box onto the boundary can leave a small rounding error.
        return reach > SLIM_REACH + 1.0E-5F || reach == Float.NEGATIVE_INFINITY;
    }

    /**
     * The sideways place of part {@code i}. The legacy pose set it for the arms only; head, body and legs stayed where the model had put them. Armor
     * models whose leg part is an empty anchor in the middle, with the leg or boot boxes hung 1.9 to its side, got the wearer's 1.9 on top.
     * A model that copied the wearer's place already is not moved a second time.
     */
    static float sideways(int i, float modernX, float ownX) {
        return i == 2 || i == 3 || Math.abs(ownX - modernX) < 1.0E-3F ? modernX : modernX + (ownX - CLASSIC_X[i]);
    }
}
