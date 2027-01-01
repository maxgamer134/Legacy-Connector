package org.kylebeep.legacyconnector.v1_12_2.client;

import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ItemTransformVec3f;
import legacyconnector.v1_12_2.net.minecraftforge.client.model.PerspectiveMapWrapper;
import legacyconnector.v1_12_2.net.minecraftforge.common.model.TRSRTransformation;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Matrix4f;

/**
 * Item models a 1.8 mod builds in code. 1.8 applied a model's transform at another place of the drawing than 1.9 and later: after a scale of 2 (hands,
 * flat items, heads), before a scale of 0.5, and with other turns of the hand, the gui and the item frame around it. The transforms of model files are
 * rewritten when the resources are made (Assets1122.convertDisplay18, with the derivation); those a model gives in code are rewritten here, with the
 * same result. A model that hands out the transform of one of the game's models gives numbers that are rewritten already.
 */
public final class CodeModels18 {
    private static final ClassValue<Boolean> WRITTEN = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> c) {
            return org.kylebeep.legacyconnector.util.LegacyCallers.sourceVersion(c).startsWith("1.8");
        }
    };
    /** Whether a transform of the game's own models was handed out since the last {@link #ask}. */
    private static final ThreadLocal<Boolean> GAMES = ThreadLocal.withInitial(() -> false);

    private CodeModels18() {}

    /** Whether the model comes from a 1.8 mod's code. */
    static boolean written(IBakedModel model) {
        IBakedModel m = model;
        for (int depth = 0; depth < 8 && m instanceof PerspectiveMapWrapper wrapper && wrapper.getClass() == PerspectiveMapWrapper.class; depth++) m = wrapper.mcc$parent();
        return m != null && WRITTEN.get(m.getClass());
    }

    static void ask() {
        GAMES.set(false);
    }

    static boolean gaveGames() {
        return GAMES.get();
    }

    /** Numbers in the newer form go into a transform a model is asked for. */
    public static void gave() {
        GAMES.set(true);
    }

    /** A model's own numbers as a transform: 1.8 turned about y, x and z in this order, 1.9 and later about x, y and z. */
    public static TRSRTransformation transform(IBakedModel model, ItemTransformVec3f numbers) {
        return transform(numbers, written(model));
    }

    static TRSRTransformation transform(ItemTransformVec3f numbers, boolean of18) {
        if (numbers.mcc$ofGame) GAMES.set(true);
        if (!of18 || numbers.mcc$ofGame || numbers == ItemTransformVec3f.DEFAULT) return TRSRTransformation.from(numbers);
        return new TRSRTransformation(TRSRTransformation.toVecmath(numbers.translation),
                TRSRTransformation.quatFromYXZDegrees(TRSRTransformation.toVecmath(numbers.rotation)), TRSRTransformation.toVecmath(numbers.scale), null);
    }

    /** 1.8 knew one hand; the caller mirrors its transform for the left one. */
    static ItemDisplayContext rightHand(ItemDisplayContext context) {
        return switch (context) {
            case THIRD_PERSON_LEFT_HAND -> ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
            case FIRST_PERSON_LEFT_HAND -> ItemDisplayContext.FIRST_PERSON_RIGHT_HAND;
            default -> context;
        };
    }

    /**
     * The transform to apply now for a 1.8 model's {@code old} one (null: none). {@code gui3d}: not a flat item; {@code builtIn}: drawn by a tile
     * entity item renderer, which 1.8 turned half round. The lift of a dropped item is not in it: the game takes it from the model's ground scale, as
     * 1.8 did.
     */
    public static Matrix4f modern(ItemDisplayContext context, Matrix4f old, boolean gui3d, boolean builtIn) {
        Matrix4f m = around(context, gui3d);
        if (m == null) return old;
        if (old != null) m.mul(old);
        m.scale(0.5F);
        return builtIn ? m.rotateY(rad(180)) : m;
    }

    /** What 1.8 did before a model's transform, seen from where the newer game applies one; null for a context 1.8 did not have. */
    static Matrix4f around(ItemDisplayContext context, boolean gui3d) {
        Matrix4f m = new Matrix4f();
        switch (context) {
            case THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND ->
                    // out of the newer hand (turn x -90, y 180, move 1, 2, -10 pixels), into 1.8's
                    m.translate(-1 / 16F, -2 / 16F, 10 / 16F).rotateY(rad(-180)).rotateX(rad(90)).translate(-1 / 16F, 7 / 16F, 1 / 16F).scale(2);
            case FIRST_PERSON_LEFT_HAND, FIRST_PERSON_RIGHT_HAND -> m.rotateY(rad(45)).scale(0.8F);
            case GUI -> {
                if (gui3d) m.scale(1.25F).rotateX(rad(30)).rotateY(rad(225));
                else m.scale(2);
            }
            case GROUND -> {
                if (gui3d) m.scale(0.5F);
            }
            case FIXED -> {
                if (!gui3d) m.rotateY(rad(180)).scale(2);
            }
            case HEAD -> m.scale(2);
            default -> {
                return null;
            }
        }
        return m;
    }

    private static float rad(float degrees) {
        return (float) Math.toRadians(degrees);
    }
}
