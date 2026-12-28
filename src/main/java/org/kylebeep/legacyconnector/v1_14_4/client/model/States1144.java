package org.kylebeep.legacyconnector.v1_14_4.client.model;

import com.mojang.math.Transformation;
import java.util.Optional;
import javax.vecmath.Matrix4f;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.minecraft.core.Direction;
import org.kylebeep.legacyconnector.v1_16_5.client.model.PartTransforms1165;

/**
 * Forge 28's model states over Minecraft's. Forge patched {@code IModelState} and {@code ITransformation} onto {@code ModelRotation} and {@code getState()} onto
 * {@code ISprite}: a mod hands {@code ModelRotation.X0_Y90} on as an {@code IModelState}, which here is an enum constant that does not implement it, so every
 * call on those interfaces comes here (forward/1.14.4/mc-calls.tsv) and looks at what the receiver is.
 */
public final class States1144 {
    private States1144() {}

    /** A mod's own {@code ISprite} that overrides Forge's {@code getState()}. */
    public interface Source {
        IModelState1144 getState();
    }

    /** The Forge view of a Minecraft model state. */
    private record Modern(ModelState state) implements IModelState1144 {
        @Override
        public Optional<TRSRTransformation1144> apply(Optional<? extends IModelPart1144> part) {
            Transformation t = part.isEmpty() ? state.getRotation() : PartTransforms1165.of(state, ((Optional<?>) part).get());
            if (part.isPresent() && t.isIdentity()) return Optional.empty();
            return Optional.of(fromModern(t));
        }
    }

    /** About the block's corner (Forge) to about its centre (Minecraft); null is the identity. */
    public static Transformation toModern(TRSRTransformation1144 t) {
        if (t == null || t.isIdentity()) return Transformation.identity();
        return new Transformation(TRSRTransformation1144.toMojang(TRSRTransformation1144.blockCornerToCenter(t).getMatrixVec()));
    }

    public static TRSRTransformation1144 fromModern(Transformation t) {
        if (t == null || t.isIdentity()) return TRSRTransformation1144.identity();
        return TRSRTransformation1144.blockCenterToCorner(new TRSRTransformation1144(TRSRTransformation1144.toVecmath(new org.joml.Matrix4f(t.getMatrixCopy()))));
    }

    /** {@code ISprite.getState()} on any model state. */
    public static IModelState1144 getState(ModelState state) {
        if (state instanceof Source own) return own.getState();
        if (state instanceof HostState1144 own) return own.getState();
        return state == null ? TRSRTransformation1144.identity() : new Modern(state);
    }

    /** The 1.21.1 {@code getRotation()} of a mod's own {@code ISprite} with a {@code getState()}. */
    public static Transformation rotation(Object self) {
        return toModern(apply(((Source) self).getState(), Optional.empty()).orElse(null));
    }

    public static Optional<TRSRTransformation1144> apply(IModelState1144 state, Optional<? extends IModelPart1144> part) {
        Object receiver = state;
        if (receiver instanceof IModelState1144 own) return own.apply(part);
        if (receiver instanceof ModelState modern) return new Modern(modern).apply(part);
        return Optional.empty();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static Optional<TRSRTransformation1144> applyPart(IModelState1144 state, Object part) {
        return apply(state, (Optional) Optional.ofNullable(part));
    }

    private static TRSRTransformation1144 transformation(Object receiver) {
        if (receiver instanceof TRSRTransformation1144 t) return t;
        if (receiver instanceof ModelState modern) return fromModern(modern.getRotation());
        return TRSRTransformation1144.identity();
    }

    public static Matrix4f getMatrixVec(ITransformation1144 t) {
        Object receiver = t;
        return receiver instanceof ITransformation1144 own ? own.getMatrixVec() : transformation(receiver).getMatrixVec();
    }

    public static Direction rotateTransform(ITransformation1144 t, Direction facing) {
        Object receiver = t;
        return receiver instanceof ITransformation1144 own ? own.rotateTransform(facing) : transformation(receiver).rotateTransform(facing);
    }

    public static int rotate(ITransformation1144 t, Direction facing, int vertexIndex) {
        Object receiver = t;
        return receiver instanceof ITransformation1144 own ? own.rotate(facing, vertexIndex) : vertexIndex;
    }

    /** 1.14's {@code ModelState.getRotation()}: the block model rotation of the state, none for a state that is not a quarter turn. */
    public static BlockModelRotation getRotation(ModelState state) {
        if (state instanceof BlockModelRotation own) return own;
        if (state == null) return BlockModelRotation.X0_Y0;
        org.joml.Matrix4f wanted = new org.joml.Matrix4f(state.getRotation().getMatrixCopy());
        for (BlockModelRotation r : BlockModelRotation.values()) {
            if (wanted.equals(new org.joml.Matrix4f(r.transformation().getMatrixCopy()), 1.0E-4F)) return r;
        }
        return BlockModelRotation.X0_Y0;
    }

    public static IModelState1144 getState(BlockModelRotation rotation) {
        return getState((ModelState) rotation);
    }

    public static BlockModelRotation getRotation(BlockModelRotation rotation) {
        return rotation;
    }

    /** The transformation of the block model rotation a mod's own {@code ISprite} answers. */
    public static Transformation rotationOf(BlockModelRotation rotation) {
        return rotation == null ? Transformation.identity() : rotation.transformation();
    }
}
