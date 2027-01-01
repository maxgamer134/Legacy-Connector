package org.kylebeep.legacyconnector.compat.playeranim;

import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Tuple;

/**
 * playerAnimator 0.4 (1.16.5) over the installed 2.x build for 1.21.1. Most of the two APIs is the same; what changed is how a part is bent
 * ({@link IBendHelper}) and that the registry answers any playable animation where it answered the key frame one. The library's classes are reached through
 * method handles, the layer does not compile against it.
 */
public final class PlayerAnimBridge {
    private PlayerAnimBridge() {}

    private static final int TORSO = 0, RIGHT_ARM = 1, LEFT_ARM = 2, RIGHT_LEG = 3, LEFT_LEG = 4;
    /** The helpers a mod has put on a model ({@code setLeftArm} and the like); the others are made over the model's own parts. */
    private static final Map<Object, IBendHelper[]> SET = new WeakHashMap<>();

    /** The library's own members, looked up once. */
    private static final class Lib {
        static final MethodHandle BEND_ENABLED, BEND, INIT, ROTATE, UPPER, PAIR_LEFT, PAIR_RIGHT, ANIMATION;
        static final Object HELPER;
        static final Class<?> KEYFRAMES, UPPER_PART;

        static {
            try {
                ClassLoader loader = PlayerAnimBridge.class.getClassLoader();
                String lib = "dev.kosmx.playerAnim.";
                Class<?> helper = Class.forName(lib + "impl.animation.IBendHelper", true, loader);
                Class<?> pair = Class.forName(lib + "core.util.Pair", true, loader);
                MethodHandles.Lookup l = MethodHandles.publicLookup();
                BEND_ENABLED = l.unreflect(Class.forName(lib + "impl.Helper", true, loader).getMethod("isBendEnabled"));
                BEND = l.unreflect(helper.getMethod("bend", ModelPart.class, float.class, float.class));
                INIT = l.unreflect(helper.getMethod("initBend", ModelPart.class, Direction.class));
                ROTATE = l.unreflect(helper.getMethod("rotateMatrixStack", PoseStack.class, pair));
                UPPER_PART = Class.forName(lib + "impl.IUpperPartHelper", true, loader);
                UPPER = l.unreflect(UPPER_PART.getMethod("setUpperPart", boolean.class));
                PAIR_LEFT = l.unreflect(pair.getMethod("getLeft"));
                PAIR_RIGHT = l.unreflect(pair.getMethod("getRight"));
                ANIMATION = l.unreflect(Class.forName(lib + "minecraftApi.PlayerAnimationRegistry", true, loader).getMethod("getAnimation", ResourceLocation.class));
                HELPER = helper.getField("INSTANCE").get(null);
                KEYFRAMES = Class.forName(lib + "core.data.KeyframeAnimation", true, loader);
            } catch (ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
    }

    /** bendy-lib's cubes: only asked for while the library says that bending is on. */
    private static final class Cubes {
        static final MethodHandle CUBE, ACTIVE, AXIS, BEND;
        static final Class<?> BENT;

        static {
            try {
                ClassLoader loader = PlayerAnimBridge.class.getClassLoader();
                String lib = "io.github.kosmx.bendylib.";
                BENT = Class.forName(lib + "impl.BendableCuboid", true, loader);
                MethodHandles.Lookup l = MethodHandles.publicLookup();
                CUBE = l.unreflect(Class.forName(lib + "ModelPartAccessor", true, loader).getMethod("optionalGetCuboid", ModelPart.class, int.class));
                ACTIVE = l.unreflect(Class.forName(lib + "MutableCuboid", true, loader).getMethod("getActiveMutator"));
                AXIS = l.unreflect(BENT.getMethod("getBendAxis"));
                BEND = l.unreflect(BENT.getMethod("getBend"));
            } catch (ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
    }

    private static RuntimeException thrown(Throwable t) {
        if (t instanceof Error e) throw e;
        return t instanceof RuntimeException r ? r : new IllegalStateException(t);
    }

    private static boolean bendEnabled() {
        try {
            return (boolean) Lib.BEND_ENABLED.invoke();
        } catch (Throwable t) {
            throw thrown(t);
        }
    }

    static void bend(ModelPart part, float axis, float angle) {
        try {
            Lib.BEND.invoke(Lib.HELPER, part, axis, angle);
        } catch (Throwable t) {
            throw thrown(t);
        }
    }

    static void initBend(ModelPart part, Direction direction) {
        try {
            Lib.INIT.invoke(Lib.HELPER, part, direction);
        } catch (Throwable t) {
            throw thrown(t);
        }
    }

    static void setUpperPart(ModelPart part, boolean upper) {
        try {
            if (Lib.UPPER_PART.isInstance(part)) Lib.UPPER.invoke((Object) part, upper);
        } catch (Throwable t) {
            throw thrown(t);
        }
    }

    /** Axis and angle the part's first cube is bent by now, zeros when it is straight; null when the part has no cube. */
    static float[] bendOf(ModelPart part) {
        if (!bendEnabled()) return null;
        try {
            Object cube = ((Optional<?>) Cubes.CUBE.invoke(part, 0)).orElse(null);
            if (cube == null) return null;
            Tuple<?, ?> active = (Tuple<?, ?>) Cubes.ACTIVE.invoke(cube);
            Object bent = active == null ? null : active.getB();
            if (!Cubes.BENT.isInstance(bent)) return new float[2];
            return new float[] {(float) Cubes.AXIS.invoke(bent), (float) Cubes.BEND.invoke(bent)};
        } catch (Throwable t) {
            throw thrown(t);
        }
    }

    // --- rows: IBendHelper's methods that name the library's classes -----------------------------------------------------------------------------

    /** {@code IBendHelper.create(part, isUpperPart, animation)}: a dummy while bendy-lib is not installed, as in the old library. */
    public static IBendHelper create(ModelPart part, boolean isUpperPart, Object animation) {
        return bendEnabled() ? new BendHelper(part, isUpperPart) : new IBendHelper.DummyBendable();
    }

    /** {@code IBendHelper.create(part, animation)}. */
    public static IBendHelper create(ModelPart part, Object animation) {
        return create(part, false, animation);
    }

    /** {@code IBendHelper.setAnimation(supplier)}: the supplier told whether the part is drawn bent; the new library straightens a part itself. */
    public static void setAnimation(IBendHelper helper, Object animation) {
        java.util.Objects.requireNonNull(helper);
    }

    /** {@code IBendHelper.bend(pair)}: left is the axis, right the angle. */
    public static void bend(IBendHelper helper, Object pair) {
        try {
            helper.bend((Float) Lib.PAIR_LEFT.invoke(pair), (Float) Lib.PAIR_RIGHT.invoke(pair));
        } catch (Throwable t) {
            throw thrown(t);
        }
    }

    /** {@code IBendHelper.rotateMatrixStack(poseStack, pair)}. */
    public static void rotateMatrixStack(PoseStack pose, Object pair) {
        try {
            Lib.ROTATE.invoke(pose, pair);
        } catch (Throwable t) {
            throw thrown(t);
        }
    }

    // --- rows: IMutableModel, which every humanoid model implements ------------------------------------------------------------------------------

    private static IBendHelper get(Object model, int slot) {
        synchronized (SET) {
            IBendHelper[] set = SET.get(model);
            if (set != null && set[slot] != null) return set[slot];
        }
        if (!bendEnabled()) return new IBendHelper.DummyBendable();
        HumanoidModel<?> m = (HumanoidModel<?>) model;
        return new BendHelper(switch (slot) {
            case TORSO -> m.body;
            case RIGHT_ARM -> m.rightArm;
            case LEFT_ARM -> m.leftArm;
            case RIGHT_LEG -> m.rightLeg;
            default -> m.leftLeg;
        });
    }

    private static void set(Object model, int slot, IBendHelper helper) {
        synchronized (SET) {
            SET.computeIfAbsent(model, k -> new IBendHelper[5])[slot] = helper;
        }
    }

    public static IBendHelper getTorso(Object model) { return get(model, TORSO); }
    public static IBendHelper getRightArm(Object model) { return get(model, RIGHT_ARM); }
    public static IBendHelper getLeftArm(Object model) { return get(model, LEFT_ARM); }
    public static IBendHelper getRightLeg(Object model) { return get(model, RIGHT_LEG); }
    public static IBendHelper getLeftLeg(Object model) { return get(model, LEFT_LEG); }
    public static void setTorso(Object model, IBendHelper helper) { set(model, TORSO, helper); }
    public static void setRightArm(Object model, IBendHelper helper) { set(model, RIGHT_ARM, helper); }
    public static void setLeftArm(Object model, IBendHelper helper) { set(model, LEFT_ARM, helper); }
    public static void setRightLeg(Object model, IBendHelper helper) { set(model, RIGHT_LEG, helper); }
    public static void setLeftLeg(Object model, IBendHelper helper) { set(model, LEFT_LEG, helper); }

    // --- row: PlayerAnimationRegistry ------------------------------------------------------------------------------------------------------------

    /** {@code PlayerAnimationRegistry.getAnimation(id)}: the key frame animation of that name; any other kind is one the old library could not load, so null. */
    public static Object getAnimation(ResourceLocation id) {
        try {
            Object animation = Lib.ANIMATION.invoke(id);
            return Lib.KEYFRAMES.isInstance(animation) ? animation : null;
        } catch (Throwable t) {
            throw thrown(t);
        }
    }
}
