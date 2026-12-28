package org.kylebeep.legacyconnector.v1_14_4.client.model;

import java.util.Optional;
import javax.vecmath.Matrix3f;
import javax.vecmath.Matrix4f;
import javax.vecmath.Quat4f;
import javax.vecmath.Vector3f;
import javax.vecmath.Vector4f;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.core.Direction;

/**
 * Forge 28's {@code TRSRTransformation} (Forge 31 replaced it with Minecraft's {@code Transformation}): an affine transform on vecmath types, given as
 * translation, left rotation, scale and right rotation and kept as its 4x4 matrix; the parts are derived from the matrix when asked. Model states hold these
 * about the block's corner, Minecraft's {@code Transformation} is about its centre ({@link States1144} converts).
 */
public final class TRSRTransformation1144 implements IModelState1144, ITransformation1144 {
    private final Matrix4f matrix;
    private boolean full;
    private Vector3f translation;
    private Quat4f leftRot;
    private Vector3f scale;
    private Quat4f rightRot;
    private Matrix3f normalTransform;

    public TRSRTransformation1144(Matrix4f matrix) {
        this.matrix = matrix == null ? identityMatrix() : new Matrix4f(matrix);
    }

    public TRSRTransformation1144(Vector3f translation, Quat4f leftRot, Vector3f scale, Quat4f rightRot) {
        matrix = mul(translation, leftRot, scale, rightRot);
        this.translation = translation != null ? translation : new Vector3f();
        this.leftRot = leftRot != null ? leftRot : new Quat4f(0, 0, 0, 1);
        this.scale = scale != null ? scale : new Vector3f(1, 1, 1);
        this.rightRot = rightRot != null ? rightRot : new Quat4f(0, 0, 0, 1);
        full = true;
    }

    /** A rotation about the origin made a turn about the block's center (0.5, 0.5, 0.5), as Forge's ModelRotation matrices are. */
    public static Matrix4f aboutBlockCenter(Matrix4f rotation) {
        Matrix4f ret = new Matrix4f(rotation), tmp = new Matrix4f();
        tmp.setIdentity();
        tmp.m03 = tmp.m13 = tmp.m23 = .5f;
        ret.mul(tmp, ret);
        tmp.m03 = tmp.m13 = tmp.m23 = -.5f;
        ret.mul(tmp);
        return ret;
    }

    private static Matrix4f identityMatrix() {
        Matrix4f m = new Matrix4f();
        m.setIdentity();
        return m;
    }

    private static final TRSRTransformation1144 IDENTITY = new TRSRTransformation1144(identityMatrix());

    public static TRSRTransformation1144 identity() {
        return IDENTITY;
    }

    public static Matrix4f mul(Vector3f translation, Quat4f leftRot, Vector3f scale, Quat4f rightRot) {
        Matrix4f res = new Matrix4f(), t = new Matrix4f();
        res.setIdentity();
        if (leftRot != null) {
            t.set(leftRot);
            res.mul(t);
        }
        if (scale != null) {
            t.setIdentity();
            t.m00 = scale.x;
            t.m11 = scale.y;
            t.m22 = scale.z;
            res.mul(t);
        }
        if (rightRot != null) {
            t.set(rightRot);
            res.mul(t);
        }
        if (translation != null) res.setTranslation(translation);
        return res;
    }

    public TRSRTransformation1144 compose(TRSRTransformation1144 b) {
        if (isIdentity()) return b;
        if (b.isIdentity()) return this;
        Matrix4f m = getMatrixVec();
        m.mul(b.getMatrixVec());
        return new TRSRTransformation1144(m);
    }

    public TRSRTransformation1144 inverse() {
        if (isIdentity()) return this;
        Matrix4f m = getMatrixVec();
        m.invert();
        return new TRSRTransformation1144(m);
    }

    public boolean isIdentity() {
        return this == IDENTITY || matrix.equals(IDENTITY.matrix);
    }

    @Override
    public Matrix4f getMatrixVec() {
        return (Matrix4f) matrix.clone();
    }

    private void genCheck() {
        if (full) return;
        translation = new Vector3f(matrix.m03, matrix.m13, matrix.m23);
        Vector3f c0 = new Vector3f(matrix.m00, matrix.m10, matrix.m20), c1 = new Vector3f(matrix.m01, matrix.m11, matrix.m21),
                c2 = new Vector3f(matrix.m02, matrix.m12, matrix.m22);
        float sx = c0.length(), sy = c1.length(), sz = c2.length();
        Matrix3f r = new Matrix3f();
        matrix.getRotationScale(r);
        if (r.determinant() < 0) sx = -sx;
        scale = new Vector3f(sx, sy, sz);
        Matrix3f rot = new Matrix3f(sx == 0 ? 1 : matrix.m00 / sx, sy == 0 ? 0 : matrix.m01 / sy, sz == 0 ? 0 : matrix.m02 / sz,
                sx == 0 ? 0 : matrix.m10 / sx, sy == 0 ? 1 : matrix.m11 / sy, sz == 0 ? 0 : matrix.m12 / sz,
                sx == 0 ? 0 : matrix.m20 / sx, sy == 0 ? 0 : matrix.m21 / sy, sz == 0 ? 1 : matrix.m22 / sz);
        leftRot = new Quat4f();
        leftRot.set(rot);
        rightRot = new Quat4f(0, 0, 0, 1);
        full = true;
    }

    public Vector3f getTranslation() {
        genCheck();
        return (Vector3f) translation.clone();
    }

    public Quat4f getLeftRot() {
        genCheck();
        return (Quat4f) leftRot.clone();
    }

    public Vector3f getScale() {
        genCheck();
        return (Vector3f) scale.clone();
    }

    public Quat4f getRightRot() {
        genCheck();
        return (Quat4f) rightRot.clone();
    }

    @Override
    public Optional<TRSRTransformation1144> apply(Optional<? extends IModelPart1144> part) {
        if (part.isPresent()) return Optional.empty();
        return Optional.of(this);
    }

    @Override
    public Direction rotateTransform(Direction facing) {
        return rotate(matrix, facing);
    }

    public static Direction rotate(Matrix4f matrix, Direction facing) {
        var vec = facing.getUnitVec3i();
        Vector4f v = new Vector4f(vec.getX(), vec.getY(), vec.getZ(), 0);
        matrix.transform(v);
        Direction best = facing;
        float bestDot = -Float.MAX_VALUE;
        for (Direction f : Direction.values()) {
            var d = f.getUnitVec3i();
            float dot = v.x * d.getX() + v.y * d.getY() + v.z * d.getZ();
            if (dot > bestDot) {
                bestDot = dot;
                best = f;
            }
        }
        return best;
    }

    public static boolean isInteger(Matrix4f matrix) {
        Matrix4f m = new Matrix4f();
        m.setIdentity();
        m.m30 = m.m31 = m.m32 = 1;
        m.m33 = 0;
        m.mul(matrix, m);
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                float v = m.getElement(i, j) / m.getElement(3, j);
                if (Math.abs(v - Math.round(v)) > 1e-5) return false;
            }
        }
        return true;
    }

    @Override
    public int rotate(Direction facing, int vertexIndex) {
        return vertexIndex;
    }

    public Matrix3f getNormalMatrix() {
        if (normalTransform == null) {
            normalTransform = new Matrix3f();
            matrix.getRotationScale(normalTransform);
            normalTransform.invert();
            normalTransform.transpose();
        }
        return (Matrix3f) normalTransform.clone();
    }

    public void transformPosition(Vector4f position) {
        matrix.transform(position);
    }

    public void transformNormal(Vector3f normal) {
        getNormalMatrix().transform(normal);
        normal.normalize();
    }

    public static Vector3f toYXZDegrees(Quat4f q) {
        Matrix3f m = new Matrix3f();
        m.set(q);
        float x = (float) Math.asin(Math.max(-1, Math.min(1, -m.m12)));
        float y = (float) Math.atan2(m.m02, m.m22);
        float z = (float) Math.atan2(m.m10, m.m11);
        return new Vector3f((float) Math.toDegrees(x), (float) Math.toDegrees(y), (float) Math.toDegrees(z));
    }

    public static Quat4f quatFromXYZDegrees(Vector3f xyz) {
        return quatFromXYZ((float) Math.toRadians(xyz.x), (float) Math.toRadians(xyz.y), (float) Math.toRadians(xyz.z));
    }

    public static Quat4f quatFromXYZ(Vector3f xyz) {
        return quatFromXYZ(xyz.x, xyz.y, xyz.z);
    }

    public static Quat4f quatFromXYZ(float x, float y, float z) {
        Quat4f ret = new Quat4f(0, 0, 0, 1), t = new Quat4f();
        t.set((float) Math.sin(x / 2), 0, 0, (float) Math.cos(x / 2));
        ret.mul(t);
        t.set(0, (float) Math.sin(y / 2), 0, (float) Math.cos(y / 2));
        ret.mul(t);
        t.set(0, 0, (float) Math.sin(z / 2), (float) Math.cos(z / 2));
        ret.mul(t);
        return ret;
    }

    public static Quat4f quatFromYXZDegrees(Vector3f yxz) {
        return quatFromYXZ((float) Math.toRadians(yxz.x), (float) Math.toRadians(yxz.y), (float) Math.toRadians(yxz.z));
    }

    public static Quat4f quatFromYXZ(Vector3f yxz) {
        return quatFromYXZ(yxz.x, yxz.y, yxz.z);
    }

    public static Quat4f quatFromYXZ(float y, float x, float z) {
        Quat4f ret = new Quat4f(0, 0, 0, 1), t = new Quat4f();
        t.set(0, (float) Math.sin(y / 2), 0, (float) Math.cos(y / 2));
        ret.mul(t);
        t.set((float) Math.sin(x / 2), 0, 0, (float) Math.cos(x / 2));
        ret.mul(t);
        t.set(0, 0, (float) Math.sin(z / 2), (float) Math.cos(z / 2));
        ret.mul(t);
        return ret;
    }

    private static final TRSRTransformation1144 FLIP_X;

    static {
        Matrix4f m = identityMatrix();
        m.m00 = -1;
        FLIP_X = new TRSRTransformation1144(m);
    }

    public static TRSRTransformation1144 getFlipX() {
        return FLIP_X;
    }

    /** From a transform about the block's center to one about its corner (the model's origin). */
    public static TRSRTransformation1144 blockCenterToCorner(TRSRTransformation1144 transform) {
        if (transform.isIdentity()) return transform;
        Matrix4f ret = new Matrix4f(transform.getMatrixVec()), tmp = new Matrix4f();
        tmp.setIdentity();
        tmp.m03 = tmp.m13 = tmp.m23 = .5f;
        ret.mul(tmp, ret);
        tmp.m03 = tmp.m13 = tmp.m23 = -.5f;
        ret.mul(tmp);
        return new TRSRTransformation1144(ret);
    }

    public static TRSRTransformation1144 blockCornerToCenter(TRSRTransformation1144 transform) {
        if (transform.isIdentity()) return transform;
        Matrix4f ret = new Matrix4f(transform.getMatrixVec()), tmp = new Matrix4f();
        tmp.setIdentity();
        tmp.m03 = tmp.m13 = tmp.m23 = -.5f;
        ret.mul(tmp, ret);
        tmp.m03 = tmp.m13 = tmp.m23 = .5f;
        ret.mul(tmp);
        return new TRSRTransformation1144(ret);
    }

    @Override
    public boolean equals(Object o) {
        return this == o || o instanceof TRSRTransformation1144 t && matrix.equals(t.matrix);
    }

    @Override
    public int hashCode() {
        return matrix.hashCode();
    }

    @Override
    public String toString() {
        return matrix.toString();
    }

    /** The linear part and the translation of an affine matrix (divided by its w first). */
    public static org.apache.commons.lang3.tuple.Pair<Matrix3f, Vector3f> toAffine(Matrix4f m) {
        m.mul(1.0F / m.m33);
        Vector3f trans = new Vector3f(m.m03, m.m13, m.m23);
        Matrix3f linear = new Matrix3f(m.m00, m.m01, m.m02, m.m10, m.m11, m.m12, m.m20, m.m21, m.m22);
        return org.apache.commons.lang3.tuple.Pair.of(linear, trans);
    }

    /**
     * Singular value decomposition {@code m = U * S * V^T}: U and V^T as rotations (quaternions) and S as the scale. Computed from the
     * eigenvectors of {@code m^T m} (Jacobi rotations); reflections go into the scale's sign.
     */
    public static org.apache.commons.lang3.tuple.Triple<Quat4f, Vector3f, Quat4f> svdDecompose(Matrix3f m) {
        double[][] a = {{m.m00, m.m01, m.m02}, {m.m10, m.m11, m.m12}, {m.m20, m.m21, m.m22}};
        double[][] ata = new double[3][3];
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) for (int k = 0; k < 3; k++) ata[i][j] += a[k][i] * a[k][j];
        double[][] v = {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}};
        for (int sweep = 0; sweep < 50; sweep++) {
            double off = ata[0][1] * ata[0][1] + ata[0][2] * ata[0][2] + ata[1][2] * ata[1][2];
            if (off < 1e-20) break;
            for (int p = 0; p < 2; p++) {
                for (int q = p + 1; q < 3; q++) {
                    if (Math.abs(ata[p][q]) < 1e-30) continue;
                    double theta = (ata[q][q] - ata[p][p]) / (2 * ata[p][q]);
                    double t = Math.signum(theta) / (Math.abs(theta) + Math.sqrt(theta * theta + 1));
                    if (theta == 0) t = 1;
                    double c = 1 / Math.sqrt(t * t + 1);
                    double s = t * c;
                    for (int k = 0; k < 3; k++) {
                        double akp = ata[k][p];
                        double akq = ata[k][q];
                        ata[k][p] = c * akp - s * akq;
                        ata[k][q] = s * akp + c * akq;
                    }
                    for (int k = 0; k < 3; k++) {
                        double apk = ata[p][k];
                        double aqk = ata[q][k];
                        ata[p][k] = c * apk - s * aqk;
                        ata[q][k] = s * apk + c * aqk;
                    }
                    for (int k = 0; k < 3; k++) {
                        double vkp = v[k][p];
                        double vkq = v[k][q];
                        v[k][p] = c * vkp - s * vkq;
                        v[k][q] = s * vkp + c * vkq;
                    }
                }
            }
        }
        double[] sigma = new double[3];
        double[][] u = new double[3][3];
        for (int j = 0; j < 3; j++) {
            sigma[j] = Math.sqrt(Math.max(0, ata[j][j]));
            for (int i = 0; i < 3; i++) {
                double sum = 0;
                for (int k = 0; k < 3; k++) sum += a[i][k] * v[k][j];
                u[i][j] = sigma[j] > 1e-12 ? sum / sigma[j] : (i == j ? 1 : 0);
            }
        }
        // both factors proper rotations: a reflection of V or U is moved into the scale
        if (det(v) < 0) {
            for (int k = 0; k < 3; k++) v[k][2] = -v[k][2];
            for (int k = 0; k < 3; k++) u[k][2] = -u[k][2];
        }
        if (det(u) < 0) {
            for (int k = 0; k < 3; k++) u[k][2] = -u[k][2];
            sigma[2] = -sigma[2];
        }
        Quat4f left = new Quat4f();
        left.set(new Matrix3f((float) u[0][0], (float) u[0][1], (float) u[0][2], (float) u[1][0], (float) u[1][1], (float) u[1][2],
                (float) u[2][0], (float) u[2][1], (float) u[2][2]));
        Quat4f right = new Quat4f();
        right.set(new Matrix3f((float) v[0][0], (float) v[1][0], (float) v[2][0], (float) v[0][1], (float) v[1][1], (float) v[2][1],
                (float) v[0][2], (float) v[1][2], (float) v[2][2]));
        return org.apache.commons.lang3.tuple.Triple.of(left, new Vector3f((float) sigma[0], (float) sigma[1], (float) sigma[2]), right);
    }

    private static double det(double[][] x) {
        return x[0][0] * (x[1][1] * x[2][2] - x[1][2] * x[2][1]) - x[0][1] * (x[1][0] * x[2][2] - x[1][2] * x[2][0])
                + x[0][2] * (x[1][0] * x[2][1] - x[1][1] * x[2][0]);
    }

    // ------------------------------------------------------------------ from and to the game's types

    public static TRSRTransformation1144 from(ItemTransform transform) {
        if (transform == null || transform.equals(ItemTransform.NO_TRANSFORM)) return IDENTITY;
        return new TRSRTransformation1144(toVecmath(transform.translation), quatFromXYZDegrees(toVecmath(transform.rotation)), toVecmath(transform.scale), null);
    }

    public static TRSRTransformation1144 from(BlockModelRotation rotation) {
        if (rotation == BlockModelRotation.X0_Y0) return IDENTITY;
        return new TRSRTransformation1144(aboutBlockCenter(toVecmath(new org.joml.Matrix4f(rotation.transformation().getMatrixCopy()))));
    }

    public static TRSRTransformation1144 from(Direction facing) {
        return from(getRotation(facing));
    }

    public static Matrix4f getMatrix(Direction facing) {
        return from(facing).getMatrixVec();
    }

    public static BlockModelRotation getRotation(Direction facing) {
        return switch (facing) {
            case DOWN -> BlockModelRotation.X90_Y0;
            case UP -> BlockModelRotation.X270_Y0;
            case NORTH -> BlockModelRotation.X0_Y0;
            case SOUTH -> BlockModelRotation.X0_Y180;
            case WEST -> BlockModelRotation.X0_Y270;
            case EAST -> BlockModelRotation.X0_Y90;
        };
    }

    public ItemTransform toItemTransform() {
        genCheck();
        return new ItemTransform(toMojang(toXYZDegrees(leftRot)), toMojang(translation), toMojang(scale));
    }

    public static Vector3f toYXZ(Quat4f q) {
        Vector3f d = toYXZDegrees(q);
        return new Vector3f((float) Math.toRadians(d.x), (float) Math.toRadians(d.y), (float) Math.toRadians(d.z));
    }

    /** The angles {@code quatFromXYZ} makes this rotation of. */
    public static Vector3f toXYZ(Quat4f q) {
        Matrix3f m = new Matrix3f();
        m.set(q);
        float y = (float) Math.asin(Math.max(-1, Math.min(1, m.m02)));
        if (Math.abs(m.m02) > 0.999999F) return new Vector3f((float) Math.atan2(m.m21, m.m11), y, 0);
        return new Vector3f((float) Math.atan2(-m.m12, m.m22), y, (float) Math.atan2(-m.m01, m.m00));
    }

    public static Vector3f toXYZDegrees(Quat4f q) {
        Vector3f r = toXYZ(q);
        return new Vector3f((float) Math.toDegrees(r.x), (float) Math.toDegrees(r.y), (float) Math.toDegrees(r.z));
    }

    public static Vector3f toVecmath(org.joml.Vector3f v) {
        return new Vector3f(v.x(), v.y(), v.z());
    }

    public static Vector4f toVecmath(org.joml.Vector4f v) {
        return new Vector4f(v.x(), v.y(), v.z(), v.w());
    }

    public static Quat4f toVecmath(org.joml.Quaternionf q) {
        return new Quat4f(q.x(), q.y(), q.z(), q.w());
    }

    /** JOML names an element by column, then row; vecmath by row, then column. */
    public static Matrix4f toVecmath(org.joml.Matrix4f m) {
        return new Matrix4f(m.m00(), m.m10(), m.m20(), m.m30(), m.m01(), m.m11(), m.m21(), m.m31(), m.m02(), m.m12(), m.m22(), m.m32(), m.m03(), m.m13(),
                m.m23(), m.m33());
    }

    public static org.joml.Vector3f toMojang(Vector3f v) {
        return new org.joml.Vector3f(v.x, v.y, v.z);
    }

    public static org.joml.Vector4f toMojang(Vector4f v) {
        return new org.joml.Vector4f(v.x, v.y, v.z, v.w);
    }

    public static org.joml.Matrix4f toMojang(Matrix4f m) {
        return new org.joml.Matrix4f(m.m00, m.m10, m.m20, m.m30, m.m01, m.m11, m.m21, m.m31, m.m02, m.m12, m.m22, m.m32, m.m03, m.m13, m.m23, m.m33);
    }

    // ------------------------------------------------------------------ interpolation

    public static Vector3f lerp(javax.vecmath.Tuple3f from, javax.vecmath.Tuple3f to, float progress) {
        Vector3f res = new Vector3f(from);
        res.interpolate(from, to, progress);
        return res;
    }

    public static Vector4f lerp(javax.vecmath.Tuple4f from, javax.vecmath.Tuple4f to, float progress) {
        Vector4f res = new Vector4f(from);
        res.interpolate(from, to, progress);
        return res;
    }

    public static Quat4f slerp(Quat4f from, Quat4f to, float progress) {
        Quat4f res = new Quat4f();
        res.interpolate(from, to, progress);
        return res;
    }

    public TRSRTransformation1144 slerp(TRSRTransformation1144 that, float progress) {
        return new TRSRTransformation1144(lerp(getTranslation(), that.getTranslation(), progress), slerp(getLeftRot(), that.getLeftRot(), progress),
                lerp(getScale(), that.getScale(), progress), slerp(getRightRot(), that.getRightRot(), progress));
    }
}
