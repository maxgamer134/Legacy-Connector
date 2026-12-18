package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.floats.Float2FloatFunction;
import java.nio.FloatBuffer;
import java.util.List;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * Minecraft 1.19.2's {@code com.mojang.math} (removed in 1.19.3) on JOML: stage C renames {@code Vector3f}, {@code Vector4f}, {@code Quaternion},
 * {@code Matrix3f}, {@code Matrix4f} and {@code Vector3d} to the JOML classes 1.20.1 uses everywhere ({@code mc-classes.tsv}), so a legacy vector or
 * matrix IS the JOML object and passes through {@code PoseStack}, {@code VertexConsumer} and {@code Transformation} unchanged. What JOML lacks or
 * shapes differently (the old mutators return {@code void}, {@code Quaternion.i()}, {@code Vector3f.rotationDegrees}, {@code Matrix4f.m03} as a field)
 * is redirected here by {@code mc-calls.tsv} and {@code mc-fields.tsv} rows (stage 2 sections).
 *
 * <p>The bodies are the 1.19.2 algorithms, not JOML's: the old classes had their own conventions (a new {@code Matrix4f} or {@code Matrix3f} is all
 * zero, a new {@code Vector4f} is (0,0,0,0), {@code Vector3f.normalize} answers whether it could, {@code Matrix4f.invert} multiplies the adjugate by
 * the determinant). Matrices are row-major in the old API and column-major in JOML: the old element {@code mRC} (row R, column C) is JOML's
 * {@code mCR}. The 4x4 and 3x3 operations read the JOML matrix into the old row-major layout, run the old code and write it back.
 */
public final class MathFacade1192 {
    private MathFacade1192() {}

    // ------------------------------------------------------------------ row-major views

    /** The 16 elements of a JOML matrix in the old row-major order: {@code a[r * 4 + c]} is the old field {@code mRC}. */
    static float[] rows(Matrix4f m) {
        return new float[] {
                m.m00(), m.m10(), m.m20(), m.m30(),
                m.m01(), m.m11(), m.m21(), m.m31(),
                m.m02(), m.m12(), m.m22(), m.m32(),
                m.m03(), m.m13(), m.m23(), m.m33()};
    }

    static void store(Matrix4f m, float[] a) {
        m.set(a[0], a[4], a[8], a[12], a[1], a[5], a[9], a[13], a[2], a[6], a[10], a[14], a[3], a[7], a[11], a[15]);
    }

    static float[] rows(Matrix3f m) {
        return new float[] {m.m00, m.m10, m.m20, m.m01, m.m11, m.m21, m.m02, m.m12, m.m22};
    }

    static void store(Matrix3f m, float[] a) {
        m.set(a[0], a[3], a[6], a[1], a[4], a[7], a[2], a[5], a[8]);
    }

    // ------------------------------------------------------------------ Vector3f

    public static Vector3f XN() {
        return new Vector3f(-1.0F, 0.0F, 0.0F);
    }

    public static Vector3f XP() {
        return new Vector3f(1.0F, 0.0F, 0.0F);
    }

    public static Vector3f YN() {
        return new Vector3f(0.0F, -1.0F, 0.0F);
    }

    public static Vector3f YP() {
        return new Vector3f(0.0F, 1.0F, 0.0F);
    }

    public static Vector3f ZN() {
        return new Vector3f(0.0F, 0.0F, -1.0F);
    }

    public static Vector3f ZP() {
        return new Vector3f(0.0F, 0.0F, 1.0F);
    }

    public static Vector3f ZERO() {
        return new Vector3f(0.0F, 0.0F, 0.0F);
    }

    /** {@code Vector3f.CODEC}: a list of three floats, as 1.20.1's {@code ExtraCodecs.VECTOR3F}. */
    public static Codec<Vector3f> v3Codec() {
        return ExtraCodecs.VECTOR3F;
    }

    public static Vector3f v3FromV4(Vector4f v) {
        return new Vector3f(v.x(), v.y(), v.z());
    }

    public static Vector3f v3FromVec3(Vec3 v) {
        return new Vector3f((float) v.x, (float) v.y, (float) v.z);
    }

    public static void v3Mul(Vector3f v, float f) {
        v.x *= f;
        v.y *= f;
        v.z *= f;
    }

    public static void v3Mul(Vector3f v, float x, float y, float z) {
        v.x *= x;
        v.y *= y;
        v.z *= z;
    }

    /** The 1.19.2 body, including its slip: y is clamped against {@code min.x}, not {@code min.y}. */
    public static void v3Clamp(Vector3f v, Vector3f min, Vector3f max) {
        v.x = Mth.clamp(v.x, min.x(), max.x());
        v.y = Mth.clamp(v.y, min.x(), max.y());
        v.z = Mth.clamp(v.z, min.z(), max.z());
    }

    public static void v3Clamp(Vector3f v, float min, float max) {
        v.x = Mth.clamp(v.x, min, max);
        v.y = Mth.clamp(v.y, min, max);
        v.z = Mth.clamp(v.z, min, max);
    }

    /** {@code setX/setY/setZ(float)} of 1.19.2's vector: JOML has the public fields only. */
    public static void v3SetX(Vector3f v, float x) {
        v.x = x;
    }

    public static void v3SetY(Vector3f v, float y) {
        v.y = y;
    }

    public static void v3SetZ(Vector3f v, float z) {
        v.z = z;
    }

    /** {@code set(float[])}: the first three values. */
    public static void v3SetArray(Vector3f v, float[] values) {
        v.x = values[0];
        v.y = values[1];
        v.z = values[2];
    }

    public static void v3Set(Vector3f v, float x, float y, float z) {
        v.x = x;
        v.y = y;
        v.z = z;
    }

    public static void v3Load(Vector3f v, Vector3f from) {
        v.x = from.x;
        v.y = from.y;
        v.z = from.z;
    }

    public static void v3Add(Vector3f v, float x, float y, float z) {
        v.x += x;
        v.y += y;
        v.z += z;
    }

    public static void v3Add(Vector3f v, Vector3f o) {
        v.x = v.x + o.x;
        v.y = v.y + o.y;
        v.z = v.z + o.z;
    }

    public static void v3Sub(Vector3f v, Vector3f o) {
        v.x = v.x - o.x;
        v.y = v.y - o.y;
        v.z = v.z - o.z;
    }

    public static float v3Dot(Vector3f v, Vector3f o) {
        return v.x * o.x + v.y * o.y + v.z * o.z;
    }

    public static boolean v3Normalize(Vector3f v) {
        float sq = v.x * v.x + v.y * v.y + v.z * v.z;
        if ((double) sq < 1.0E-5) return false;
        float inv = fastInvSqrt(sq);
        v.x *= inv;
        v.y *= inv;
        v.z *= inv;
        return true;
    }

    public static void v3Cross(Vector3f v, Vector3f o) {
        float x = v.x, y = v.y, z = v.z;
        float ox = o.x(), oy = o.y(), oz = o.z();
        v.x = y * oz - z * oy;
        v.y = z * ox - x * oz;
        v.z = x * oy - y * ox;
    }

    public static void v3Transform(Vector3f v, Matrix3f m) {
        float[] a = rows(m);
        float x = v.x, y = v.y, z = v.z;
        v.x = a[0] * x + a[1] * y + a[2] * z;
        v.y = a[3] * x + a[4] * y + a[5] * z;
        v.z = a[6] * x + a[7] * y + a[8] * z;
    }

    public static void v3Transform(Vector3f v, Quaternionf q) {
        Quaternionf r = qCopy(q);
        qMul(r, new Quaternionf(v.x(), v.y(), v.z(), 0.0F));
        Quaternionf c = qCopy(q);
        qConj(c);
        qMul(r, c);
        v3Set(v, r.x, r.y, r.z);
    }

    public static void v3Lerp(Vector3f v, Vector3f o, float t) {
        float s = 1.0F - t;
        v.x = v.x * s + o.x * t;
        v.y = v.y * s + o.y * t;
        v.z = v.z * s + o.z * t;
    }

    public static Quaternionf v3Rotation(Vector3f axis, float radians) {
        return qAxisAngle(axis, radians, false);
    }

    public static Quaternionf v3RotationDegrees(Vector3f axis, float degrees) {
        return qAxisAngle(axis, degrees, true);
    }

    public static Vector3f v3Copy(Vector3f v) {
        return new Vector3f(v.x, v.y, v.z);
    }

    public static void v3Map(Vector3f v, Float2FloatFunction f) {
        v.x = f.get(v.x);
        v.y = f.get(v.y);
        v.z = f.get(v.z);
    }

    // ------------------------------------------------------------------ Vector4f

    /** {@code new Vector4f()} of 1.19.2 is (0, 0, 0, 0); JOML's is (0, 0, 0, 1). */
    public static Vector4f v4New() {
        return new Vector4f(0.0F, 0.0F, 0.0F, 0.0F);
    }

    public static Vector4f v4FromV3(Vector3f v) {
        return new Vector4f(v.x(), v.y(), v.z(), 1.0F);
    }

    public static void v4Mul(Vector4f v, float f) {
        v.x *= f;
        v.y *= f;
        v.z *= f;
        v.w *= f;
    }

    public static void v4Mul(Vector4f v, Vector3f o) {
        v.x = v.x * o.x();
        v.y = v.y * o.y();
        v.z = v.z * o.z();
    }

    /** {@code setX/setY/setZ/setW(float)} of 1.19.2's vector: JOML has the public fields only. */
    public static void v4SetX(Vector4f v, float x) {
        v.x = x;
    }

    public static void v4SetY(Vector4f v, float y) {
        v.y = y;
    }

    public static void v4SetZ(Vector4f v, float z) {
        v.z = z;
    }

    public static void v4SetW(Vector4f v, float w) {
        v.w = w;
    }

    /** {@code set(float[])}: the first four values. */
    public static void v4SetArray(Vector4f v, float[] values) {
        v.x = values[0];
        v.y = values[1];
        v.z = values[2];
        v.w = values[3];
    }

    public static void v4Set(Vector4f v, float x, float y, float z, float w) {
        v.x = x;
        v.y = y;
        v.z = z;
        v.w = w;
    }

    public static void v4Add(Vector4f v, float x, float y, float z, float w) {
        v.x += x;
        v.y += y;
        v.z += z;
        v.w += w;
    }

    public static float v4Dot(Vector4f v, Vector4f o) {
        return v.x * o.x + v.y * o.y + v.z * o.z + v.w * o.w;
    }

    public static boolean v4Normalize(Vector4f v) {
        float sq = v.x * v.x + v.y * v.y + v.z * v.z + v.w * v.w;
        if ((double) sq < 1.0E-5) return false;
        float inv = fastInvSqrt(sq);
        v.x *= inv;
        v.y *= inv;
        v.z *= inv;
        v.w *= inv;
        return true;
    }

    public static void v4Transform(Vector4f v, Matrix4f m) {
        float[] a = rows(m);
        float x = v.x, y = v.y, z = v.z, w = v.w;
        v.x = a[0] * x + a[1] * y + a[2] * z + a[3] * w;
        v.y = a[4] * x + a[5] * y + a[6] * z + a[7] * w;
        v.z = a[8] * x + a[9] * y + a[10] * z + a[11] * w;
        v.w = a[12] * x + a[13] * y + a[14] * z + a[15] * w;
    }

    public static void v4Transform(Vector4f v, Quaternionf q) {
        Quaternionf r = qCopy(q);
        qMul(r, new Quaternionf(v.x(), v.y(), v.z(), 0.0F));
        Quaternionf c = qCopy(q);
        qConj(c);
        qMul(r, c);
        v4Set(v, r.x, r.y, r.z, v.w());
    }

    public static void v4PerspectiveDivide(Vector4f v) {
        v.x = v.x / v.w;
        v.y = v.y / v.w;
        v.z = v.z / v.w;
        v.w = 1.0F;
    }

    public static void v4Lerp(Vector4f v, Vector4f o, float t) {
        float s = 1.0F - t;
        v.x = v.x * s + o.x * t;
        v.y = v.y * s + o.y * t;
        v.z = v.z * s + o.z * t;
        v.w = v.w * s + o.w * t;
    }

    // ------------------------------------------------------------------ Quaternion (i, j, k, r = JOML x, y, z, w)

    /** {@code Quaternion.ONE}: a fresh identity each read (the old constant was mutable and callers copied it). */
    public static Quaternionf ONE() {
        return new Quaternionf(0.0F, 0.0F, 0.0F, 1.0F);
    }

    public static Quaternionf qAxisAngle(Vector3f axis, float angle, boolean degrees) {
        if (degrees) angle *= (float) (Math.PI / 180.0);
        float s = sin(angle / 2.0F);
        return new Quaternionf(axis.x() * s, axis.y() * s, axis.z() * s, cos(angle / 2.0F));
    }

    public static Quaternionf qEuler(float x, float y, float z, boolean degrees) {
        if (degrees) {
            x *= (float) (Math.PI / 180.0);
            y *= (float) (Math.PI / 180.0);
            z *= (float) (Math.PI / 180.0);
        }
        float sx = sin(0.5F * x), cx = cos(0.5F * x);
        float sy = sin(0.5F * y), cy = cos(0.5F * y);
        float sz = sin(0.5F * z), cz = cos(0.5F * z);
        return new Quaternionf(sx * cy * cz + cx * sy * sz, cx * sy * cz - sx * cy * sz, sx * sy * cz + cx * cy * sz, cx * cy * cz - sx * sy * sz);
    }

    public static Quaternionf qCopy(Quaternionf q) {
        return new Quaternionf(q.x, q.y, q.z, q.w);
    }

    public static Quaternionf fromYXZ(float y, float x, float z) {
        Quaternionf q = ONE();
        qMul(q, new Quaternionf(0.0F, (float) Math.sin(y / 2.0F), 0.0F, (float) Math.cos(y / 2.0F)));
        qMul(q, new Quaternionf((float) Math.sin(x / 2.0F), 0.0F, 0.0F, (float) Math.cos(x / 2.0F)));
        qMul(q, new Quaternionf(0.0F, 0.0F, (float) Math.sin(z / 2.0F), (float) Math.cos(z / 2.0F)));
        return q;
    }

    public static Quaternionf fromXYZDegrees(Vector3f v) {
        return fromXYZ((float) Math.toRadians(v.x()), (float) Math.toRadians(v.y()), (float) Math.toRadians(v.z()));
    }

    public static Quaternionf fromXYZ(Vector3f v) {
        return fromXYZ(v.x(), v.y(), v.z());
    }

    public static Quaternionf fromXYZ(float x, float y, float z) {
        Quaternionf q = ONE();
        qMul(q, new Quaternionf((float) Math.sin(x / 2.0F), 0.0F, 0.0F, (float) Math.cos(x / 2.0F)));
        qMul(q, new Quaternionf(0.0F, (float) Math.sin(y / 2.0F), 0.0F, (float) Math.cos(y / 2.0F)));
        qMul(q, new Quaternionf(0.0F, 0.0F, (float) Math.sin(z / 2.0F), (float) Math.cos(z / 2.0F)));
        return q;
    }

    public static Vector3f qToXYZ(Quaternionf q) {
        float r2 = q.w * q.w, i2 = q.x * q.x, j2 = q.y * q.y, k2 = q.z * q.z;
        float sum = r2 + i2 + j2 + k2;
        float s = 2.0F * q.w * q.x - 2.0F * q.y * q.z;
        float mid = (float) Math.asin(s / sum);
        return Math.abs(s) > 0.999F * sum
                ? new Vector3f(2.0F * (float) Math.atan2(q.x, q.w), mid, 0.0F)
                : new Vector3f((float) Math.atan2(2.0F * q.y * q.z + 2.0F * q.x * q.w, r2 - i2 - j2 + k2), mid,
                        (float) Math.atan2(2.0F * q.x * q.y + 2.0F * q.w * q.z, r2 + i2 - j2 - k2));
    }

    public static Vector3f qToXYZDegrees(Quaternionf q) {
        Vector3f v = qToXYZ(q);
        return new Vector3f((float) Math.toDegrees(v.x()), (float) Math.toDegrees(v.y()), (float) Math.toDegrees(v.z()));
    }

    public static Vector3f qToYXZ(Quaternionf q) {
        float r2 = q.w * q.w, i2 = q.x * q.x, j2 = q.y * q.y, k2 = q.z * q.z;
        float sum = r2 + i2 + j2 + k2;
        float s = 2.0F * q.w * q.x - 2.0F * q.y * q.z;
        float mid = (float) Math.asin(s / sum);
        return Math.abs(s) > 0.999F * sum
                ? new Vector3f(mid, 2.0F * (float) Math.atan2(q.y, q.w), 0.0F)
                : new Vector3f(mid, (float) Math.atan2(2.0F * q.x * q.z + 2.0F * q.y * q.w, r2 - i2 - j2 + k2),
                        (float) Math.atan2(2.0F * q.x * q.y + 2.0F * q.w * q.z, r2 - i2 + j2 - k2));
    }

    public static Vector3f qToYXZDegrees(Quaternionf q) {
        Vector3f v = qToYXZ(q);
        return new Vector3f((float) Math.toDegrees(v.x()), (float) Math.toDegrees(v.y()), (float) Math.toDegrees(v.z()));
    }

    /** {@code this = this * o} (Hamilton product), the 1.19.2 body. */
    public static void qMul(Quaternionf q, Quaternionf o) {
        float i = q.x, j = q.y, k = q.z, r = q.w;
        float oi = o.x, oj = o.y, ok = o.z, or = o.w;
        q.x = r * oi + i * or + j * ok - k * oj;
        q.y = r * oj - i * ok + j * or + k * oi;
        q.z = r * ok + i * oj - j * oi + k * or;
        q.w = r * or - i * oi - j * oj - k * ok;
    }

    public static void qMul(Quaternionf q, float f) {
        q.x *= f;
        q.y *= f;
        q.z *= f;
        q.w *= f;
    }

    public static void qConj(Quaternionf q) {
        q.x = -q.x;
        q.y = -q.y;
        q.z = -q.z;
    }

    public static void qSet(Quaternionf q, float i, float j, float k, float r) {
        q.x = i;
        q.y = j;
        q.z = k;
        q.w = r;
    }

    public static void qNormalize(Quaternionf q) {
        float sq = q.x * q.x + q.y * q.y + q.z * q.z + q.w * q.w;
        if (sq > 1.0E-6F) {
            float inv = fastInvSqrt(sq);
            q.x *= inv;
            q.y *= inv;
            q.z *= inv;
            q.w *= inv;
        } else {
            q.x = 0.0F;
            q.y = 0.0F;
            q.z = 0.0F;
            q.w = 0.0F;
        }
    }

    /** 1.19.2 never implemented it. */
    public static void qSlerp(Quaternionf q, Quaternionf o, float t) {
        throw new UnsupportedOperationException();
    }

    /** 1.19.2's {@code Mth.fastInvSqrt(float)} (one Newton step over the bit trick; 1.20 dropped it). */
    static float fastInvSqrt(float f) {
        float half = 0.5F * f;
        int i = Float.floatToIntBits(f);
        i = 1597463007 - (i >> 1);
        f = Float.intBitsToFloat(i);
        return f * (1.5F - half * f * f);
    }

    private static float cos(float f) {
        return (float) Math.cos(f);
    }

    private static float sin(float f) {
        return (float) Math.sin(f);
    }

    // ------------------------------------------------------------------ Matrix4f

    /** {@code new Matrix4f()} of 1.19.2 is all zero (JOML's is the identity). */
    public static Matrix4f m4New() {
        return new Matrix4f().zero();
    }

    public static Matrix4f m4Copy(Matrix4f m) {
        return new Matrix4f(m);
    }

    /** {@code new Matrix4f(Quaternion)}: the rotation matrix of the 1.19.2 formula (not normalised). */
    public static Matrix4f m4FromQuaternion(Quaternionf q) {
        float[] a = new float[16];
        float i = q.x, j = q.y, k = q.z, r = q.w;
        float ii = 2.0F * i * i, jj = 2.0F * j * j, kk = 2.0F * k * k;
        a[0] = 1.0F - jj - kk;
        a[5] = 1.0F - kk - ii;
        a[10] = 1.0F - ii - jj;
        a[15] = 1.0F;
        float ij = i * j, jk = j * k, ki = k * i, ir = i * r, jr = j * r, kr = k * r;
        a[4] = 2.0F * (ij + kr);
        a[1] = 2.0F * (ij - kr);
        a[8] = 2.0F * (ki - jr);
        a[2] = 2.0F * (ki + jr);
        a[9] = 2.0F * (jk + ir);
        a[6] = 2.0F * (jk - ir);
        Matrix4f m = new Matrix4f();
        store(m, a);
        return m;
    }

    /** {@code new Matrix4f(float[])} (Forge): row-major values. */
    public static Matrix4f m4FromArray(float[] values) {
        Matrix4f m = new Matrix4f();
        store(m, values.clone());
        return m;
    }

    public static boolean m4IsInteger(Matrix4f m) {
        float[] w = new float[16];
        w[12] = 1.0F;
        w[13] = 1.0F;
        w[14] = 1.0F;
        float[] a = multiply(rows(m), w);
        return isInteger(a[0] / a[3]) && isInteger(a[4] / a[7]) && isInteger(a[8] / a[11]) && isInteger(a[1] / a[3]) && isInteger(a[5] / a[7])
                && isInteger(a[9] / a[11]) && isInteger(a[2] / a[3]) && isInteger(a[6] / a[7]) && isInteger(a[10] / a[11]);
    }

    private static boolean isInteger(float f) {
        return (double) Math.abs(f - (float) Math.round(f)) <= 1.0E-5;
    }

    public static void m4Load(Matrix4f m, FloatBuffer b) {
        m4Load(m, b, false);
    }

    public static void m4LoadTransposed(Matrix4f m, FloatBuffer b) {
        m4Load(m, b, true);
    }

    /** Absolute indices from 0: column-major ({@code col * 4 + row}), or row-major when transposed. */
    public static void m4Load(Matrix4f m, FloatBuffer b, boolean transposed) {
        float[] a = new float[16];
        for (int r = 0; r < 4; r++) for (int c = 0; c < 4; c++) a[r * 4 + c] = b.get(transposed ? r * 4 + c : c * 4 + r);
        store(m, a);
    }

    public static void m4Load(Matrix4f m, Matrix4f from) {
        m.set(from);
    }

    public static void m4Store(Matrix4f m, FloatBuffer b) {
        m4Store(m, b, false);
    }

    public static void m4StoreTransposed(Matrix4f m, FloatBuffer b) {
        m4Store(m, b, true);
    }

    public static void m4Store(Matrix4f m, FloatBuffer b, boolean transposed) {
        float[] a = rows(m);
        for (int r = 0; r < 4; r++) for (int c = 0; c < 4; c++) b.put(transposed ? r * 4 + c : c * 4 + r, a[r * 4 + c]);
    }

    public static void m4SetIdentity(Matrix4f m) {
        m.identity();
    }

    public static float m4AdjugateAndDet(Matrix4f m) {
        float[] a = rows(m);
        float det = adjugateAndDet(a);
        store(m, a);
        return det;
    }

    /** The 1.19.2 body: {@code a} becomes the adjugate (transposed cofactors), the determinant is returned. */
    static float adjugateAndDet(float[] a) {
        float m00 = a[0], m01 = a[1], m02 = a[2], m03 = a[3], m10 = a[4], m11 = a[5], m12 = a[6], m13 = a[7];
        float m20 = a[8], m21 = a[9], m22 = a[10], m23 = a[11], m30 = a[12], m31 = a[13], m32 = a[14], m33 = a[15];
        float f0 = m00 * m11 - m01 * m10, f1 = m00 * m12 - m02 * m10, f2 = m00 * m13 - m03 * m10;
        float f3 = m01 * m12 - m02 * m11, f4 = m01 * m13 - m03 * m11, f5 = m02 * m13 - m03 * m12;
        float f6 = m20 * m31 - m21 * m30, f7 = m20 * m32 - m22 * m30, f8 = m20 * m33 - m23 * m30;
        float f9 = m21 * m32 - m22 * m31, f10 = m21 * m33 - m23 * m31, f11 = m22 * m33 - m23 * m32;
        a[0] = m11 * f11 - m12 * f10 + m13 * f9;
        a[4] = -m10 * f11 + m12 * f8 - m13 * f7;
        a[8] = m10 * f10 - m11 * f8 + m13 * f6;
        a[12] = -m10 * f9 + m11 * f7 - m12 * f6;
        a[1] = -m01 * f11 + m02 * f10 - m03 * f9;
        a[5] = m00 * f11 - m02 * f8 + m03 * f7;
        a[9] = -m00 * f10 + m01 * f8 - m03 * f6;
        a[13] = m00 * f9 - m01 * f7 + m02 * f6;
        a[2] = m31 * f5 - m32 * f4 + m33 * f3;
        a[6] = -m30 * f5 + m32 * f2 - m33 * f1;
        a[10] = m30 * f4 - m31 * f2 + m33 * f0;
        a[14] = -m30 * f3 + m31 * f1 - m32 * f0;
        a[3] = -m21 * f5 + m22 * f4 - m23 * f3;
        a[7] = m20 * f5 - m22 * f2 + m23 * f1;
        a[11] = -m20 * f4 + m21 * f2 - m23 * f0;
        a[15] = m20 * f3 - m21 * f1 + m22 * f0;
        return f0 * f11 - f1 * f10 + f2 * f9 + f3 * f8 - f4 * f7 + f5 * f6;
    }

    public static void m4Transpose(Matrix4f m) {
        m.transpose();
    }

    /** The 1.19.2 body: adjugate times the determinant (what the old code did; callers that needed a true inverse normalised afterwards). */
    public static boolean m4Invert(Matrix4f m) {
        float[] a = rows(m);
        float det = adjugateAndDet(a);
        store(m, a);
        if (Math.abs(det) > 1.0E-6F) {
            m4Multiply(m, det);
            return true;
        }
        return false;
    }

    static float[] multiply(float[] a, float[] b) {
        float[] o = new float[16];
        for (int r = 0; r < 4; r++) {
            for (int c = 0; c < 4; c++) {
                o[r * 4 + c] = a[r * 4] * b[c] + a[r * 4 + 1] * b[4 + c] + a[r * 4 + 2] * b[8 + c] + a[r * 4 + 3] * b[12 + c];
            }
        }
        return o;
    }

    /** {@code this = this * o}. */
    public static void m4Multiply(Matrix4f m, Matrix4f o) {
        store(m, multiply(rows(m), rows(o)));
    }

    public static void m4Multiply(Matrix4f m, Quaternionf q) {
        m4Multiply(m, m4FromQuaternion(q));
    }

    public static void m4Multiply(Matrix4f m, float f) {
        float[] a = rows(m);
        for (int i = 0; i < 16; i++) a[i] *= f;
        store(m, a);
    }

    /** {@code multiplyBackward} (Forge): {@code this = o * this}. */
    public static void m4MultiplyBackward(Matrix4f m, Matrix4f o) {
        store(m, multiply(rows(o), rows(m)));
    }

    public static void m4Add(Matrix4f m, Matrix4f o) {
        float[] a = rows(m), b = rows(o);
        for (int i = 0; i < 16; i++) a[i] += b[i];
        store(m, a);
    }

    public static void m4Subtract(Matrix4f m, Matrix4f o) {
        float[] a = rows(m), b = rows(o);
        for (int i = 0; i < 16; i++) a[i] -= b[i];
        store(m, a);
    }

    public static float m4Trace(Matrix4f m) {
        return m.m00() + m.m11() + m.m22() + m.m33();
    }

    public static Matrix4f perspective(double fovDegrees, float aspect, float near, float far) {
        float f = (float) (1.0 / Math.tan(fovDegrees * (float) (Math.PI / 180.0) / 2.0));
        float[] a = new float[16];
        a[0] = f / aspect;
        a[5] = f;
        a[10] = (far + near) / (near - far);
        a[14] = -1.0F;
        a[11] = 2.0F * far * near / (near - far);
        Matrix4f m = new Matrix4f();
        store(m, a);
        return m;
    }

    public static Matrix4f orthographic(float width, float height, float near, float far) {
        float[] a = new float[16];
        a[0] = 2.0F / width;
        a[5] = 2.0F / height;
        float depth = far - near;
        a[10] = -2.0F / depth;
        a[15] = 1.0F;
        a[3] = -1.0F;
        a[7] = 1.0F;
        a[11] = -(far + near) / depth;
        Matrix4f m = new Matrix4f();
        store(m, a);
        return m;
    }

    public static Matrix4f orthographic(float left, float right, float bottom, float top, float near, float far) {
        float[] a = new float[16];
        float w = right - left, h = bottom - top, d = far - near;
        a[0] = 2.0F / w;
        a[5] = 2.0F / h;
        a[10] = -2.0F / d;
        a[3] = -(right + left) / w;
        a[7] = -(bottom + top) / h;
        a[11] = -(far + near) / d;
        a[15] = 1.0F;
        Matrix4f m = new Matrix4f();
        store(m, a);
        return m;
    }

    public static void m4Translate(Matrix4f m, Vector3f v) {
        m.m30(m.m30() + v.x());
        m.m31(m.m31() + v.y());
        m.m32(m.m32() + v.z());
    }

    public static void m4MultiplyWithTranslation(Matrix4f m, float x, float y, float z) {
        float[] a = rows(m);
        a[3] = a[0] * x + a[1] * y + a[2] * z + a[3];
        a[7] = a[4] * x + a[5] * y + a[6] * z + a[7];
        a[11] = a[8] * x + a[9] * y + a[10] * z + a[11];
        a[15] = a[12] * x + a[13] * y + a[14] * z + a[15];
        store(m, a);
    }

    /** {@code setTranslation} (Forge): the last column of the old row-major matrix. */
    public static void m4SetTranslation(Matrix4f m, float x, float y, float z) {
        m.m30(x);
        m.m31(y);
        m.m32(z);
    }

    public static void m4Set(Matrix4f m, Matrix4f o) {
        m.set(o);
    }

    public static Matrix4f createScaleMatrix(float x, float y, float z) {
        float[] a = new float[16];
        a[0] = x;
        a[5] = y;
        a[10] = z;
        a[15] = 1.0F;
        Matrix4f m = new Matrix4f();
        store(m, a);
        return m;
    }

    public static Matrix4f createTranslateMatrix(float x, float y, float z) {
        float[] a = new float[16];
        a[0] = 1.0F;
        a[5] = 1.0F;
        a[10] = 1.0F;
        a[15] = 1.0F;
        a[3] = x;
        a[7] = y;
        a[11] = z;
        Matrix4f m = new Matrix4f();
        store(m, a);
        return m;
    }

    // old public fields mRC (Forge made them public): row R, column C is JOML's mCR
    public static float m4Get00(Matrix4f m) { return m.m00(); }
    public static float m4Get01(Matrix4f m) { return m.m10(); }
    public static float m4Get02(Matrix4f m) { return m.m20(); }
    public static float m4Get03(Matrix4f m) { return m.m30(); }
    public static float m4Get10(Matrix4f m) { return m.m01(); }
    public static float m4Get11(Matrix4f m) { return m.m11(); }
    public static float m4Get12(Matrix4f m) { return m.m21(); }
    public static float m4Get13(Matrix4f m) { return m.m31(); }
    public static float m4Get20(Matrix4f m) { return m.m02(); }
    public static float m4Get21(Matrix4f m) { return m.m12(); }
    public static float m4Get22(Matrix4f m) { return m.m22(); }
    public static float m4Get23(Matrix4f m) { return m.m32(); }
    public static float m4Get30(Matrix4f m) { return m.m03(); }
    public static float m4Get31(Matrix4f m) { return m.m13(); }
    public static float m4Get32(Matrix4f m) { return m.m23(); }
    public static float m4Get33(Matrix4f m) { return m.m33(); }
    public static void m4Put00(Matrix4f m, float v) { m.m00(v); }
    public static void m4Put01(Matrix4f m, float v) { m.m10(v); }
    public static void m4Put02(Matrix4f m, float v) { m.m20(v); }
    public static void m4Put03(Matrix4f m, float v) { m.m30(v); }
    public static void m4Put10(Matrix4f m, float v) { m.m01(v); }
    public static void m4Put11(Matrix4f m, float v) { m.m11(v); }
    public static void m4Put12(Matrix4f m, float v) { m.m21(v); }
    public static void m4Put13(Matrix4f m, float v) { m.m31(v); }
    public static void m4Put20(Matrix4f m, float v) { m.m02(v); }
    public static void m4Put21(Matrix4f m, float v) { m.m12(v); }
    public static void m4Put22(Matrix4f m, float v) { m.m22(v); }
    public static void m4Put23(Matrix4f m, float v) { m.m32(v); }
    public static void m4Put30(Matrix4f m, float v) { m.m03(v); }
    public static void m4Put31(Matrix4f m, float v) { m.m13(v); }
    public static void m4Put32(Matrix4f m, float v) { m.m23(v); }
    public static void m4Put33(Matrix4f m, float v) { m.m33(v); }

    // ------------------------------------------------------------------ Matrix3f

    /** {@code new Matrix3f()} of 1.19.2 is all zero. */
    public static Matrix3f m3New() {
        return new Matrix3f().zero();
    }

    public static Matrix3f m3Copy(Matrix3f m) {
        return new Matrix3f(m);
    }

    /** {@code new Matrix3f(Quaternion)}: the 1.19.2 formula (not normalised). */
    public static Matrix3f m3FromQuaternion(Quaternionf q) {
        float i = q.x, j = q.y, k = q.z, r = q.w;
        float ii = 2.0F * i * i, jj = 2.0F * j * j, kk = 2.0F * k * k;
        float[] a = new float[9];
        a[0] = 1.0F - jj - kk;
        a[4] = 1.0F - kk - ii;
        a[8] = 1.0F - ii - jj;
        float ij = i * j, jk = j * k, ki = k * i, ir = i * r, jr = j * r, kr = k * r;
        a[3] = 2.0F * (ij + kr);
        a[1] = 2.0F * (ij - kr);
        a[6] = 2.0F * (ki - jr);
        a[2] = 2.0F * (ki + jr);
        a[7] = 2.0F * (jk + ir);
        a[5] = 2.0F * (jk - ir);
        Matrix3f m = new Matrix3f();
        store(m, a);
        return m;
    }

    /** {@code new Matrix3f(Matrix4f)}: the upper left 3x3. */
    public static Matrix3f m3FromMatrix4f(Matrix4f m) {
        return new Matrix3f(m);
    }

    public static Matrix3f createScaleMatrix3(float x, float y, float z) {
        Matrix3f m = new Matrix3f().zero();
        m.m00 = x;
        m.m11 = y;
        m.m22 = z;
        return m;
    }

    public static void m3Transpose(Matrix3f m) {
        m.transpose();
    }

    public static void m3Load(Matrix3f m, FloatBuffer b) {
        m3Load(m, b, false);
    }

    public static void m3LoadTransposed(Matrix3f m, FloatBuffer b) {
        m3Load(m, b, true);
    }

    public static void m3Load(Matrix3f m, FloatBuffer b, boolean transposed) {
        float[] a = new float[9];
        for (int r = 0; r < 3; r++) for (int c = 0; c < 3; c++) a[r * 3 + c] = b.get(transposed ? r * 3 + c : c * 3 + r);
        store(m, a);
    }

    public static void m3Load(Matrix3f m, Matrix3f from) {
        m.set(from);
    }

    public static void m3Store(Matrix3f m, FloatBuffer b) {
        m3Store(m, b, false);
    }

    public static void m3StoreTransposed(Matrix3f m, FloatBuffer b) {
        m3Store(m, b, true);
    }

    public static void m3Store(Matrix3f m, FloatBuffer b, boolean transposed) {
        float[] a = rows(m);
        for (int r = 0; r < 3; r++) for (int c = 0; c < 3; c++) b.put(transposed ? r * 3 + c : c * 3 + r, a[r * 3 + c]);
    }

    public static void m3SetIdentity(Matrix3f m) {
        m.identity();
    }

    /** The 1.19.2 body: the matrix becomes its adjugate, the determinant is returned. */
    public static float m3AdjugateAndDet(Matrix3f m) {
        float[] a = rows(m);
        float m00 = a[0], m01 = a[1], m02 = a[2], m10 = a[3], m11 = a[4], m12 = a[5], m20 = a[6], m21 = a[7], m22 = a[8];
        float c00 = m11 * m22 - m12 * m21, c01 = -(m10 * m22 - m12 * m20), c02 = m10 * m21 - m11 * m20;
        float c10 = -(m01 * m22 - m02 * m21), c11 = m00 * m22 - m02 * m20, c12 = -(m00 * m21 - m01 * m20);
        float c20 = m01 * m12 - m02 * m11, c21 = -(m00 * m12 - m02 * m10), c22 = m00 * m11 - m01 * m10;
        float det = m00 * c00 + m01 * c01 + m02 * c02;
        store(m, new float[] {c00, c10, c20, c01, c11, c21, c02, c12, c22});
        return det;
    }

    /** The 1.19.2 body: adjugate times the determinant, as {@link #m4Invert}. */
    public static boolean m3Invert(Matrix3f m) {
        float det = m3AdjugateAndDet(m);
        if (Math.abs(det) > 1.0E-6F) {
            m3Mul(m, det);
            return true;
        }
        return false;
    }

    /** {@code set(row, column, value)}. */
    public static void m3Set(Matrix3f m, int row, int column, float value) {
        // the old body: any row or column past 1 is the last one
        int r = row == 0 ? 0 : row == 1 ? 1 : 2, c = column == 0 ? 0 : column == 1 ? 1 : 2;
        float[] a = rows(m);
        a[r * 3 + c] = value;
        store(m, a);
    }

    public static void m3Set(Matrix3f m, Matrix3f o) {
        m.set(o);
    }

    public static void m3Mul(Matrix3f m, Matrix3f o) {
        float[] a = rows(m), b = rows(o), out = new float[9];
        for (int r = 0; r < 3; r++) for (int c = 0; c < 3; c++) out[r * 3 + c] = a[r * 3] * b[c] + a[r * 3 + 1] * b[3 + c] + a[r * 3 + 2] * b[6 + c];
        store(m, out);
    }

    public static void m3Mul(Matrix3f m, Quaternionf q) {
        m3Mul(m, m3FromQuaternion(q));
    }

    public static void m3Mul(Matrix3f m, float f) {
        float[] a = rows(m);
        for (int i = 0; i < 9; i++) a[i] *= f;
        store(m, a);
    }

    /** {@code multiplyBackward} (Forge): {@code this = o * this}. */
    public static void m3MultiplyBackward(Matrix3f m, Matrix3f o) {
        Matrix3f copy = new Matrix3f(o);
        m3Mul(copy, m);
        m.set(copy);
    }

    public static void m3Add(Matrix3f m, Matrix3f o) {
        float[] a = rows(m), b = rows(o);
        for (int i = 0; i < 9; i++) a[i] += b[i];
        store(m, a);
    }

    public static void m3Sub(Matrix3f m, Matrix3f o) {
        float[] a = rows(m), b = rows(o);
        for (int i = 0; i < 9; i++) a[i] -= b[i];
        store(m, a);
    }

    public static float m3Trace(Matrix3f m) {
        return m.m00 + m.m11 + m.m22;
    }

    // old public fields mRC of Matrix3f: JOML's public fields mCR
    public static float m3Get00(Matrix3f m) { return m.m00; }
    public static float m3Get01(Matrix3f m) { return m.m10; }
    public static float m3Get02(Matrix3f m) { return m.m20; }
    public static float m3Get10(Matrix3f m) { return m.m01; }
    public static float m3Get11(Matrix3f m) { return m.m11; }
    public static float m3Get12(Matrix3f m) { return m.m21; }
    public static float m3Get20(Matrix3f m) { return m.m02; }
    public static float m3Get21(Matrix3f m) { return m.m12; }
    public static float m3Get22(Matrix3f m) { return m.m22; }
    public static void m3Put00(Matrix3f m, float v) { m.m00 = v; }
    public static void m3Put01(Matrix3f m, float v) { m.m10 = v; }
    public static void m3Put02(Matrix3f m, float v) { m.m20 = v; }
    public static void m3Put10(Matrix3f m, float v) { m.m01 = v; }
    public static void m3Put11(Matrix3f m, float v) { m.m11 = v; }
    public static void m3Put12(Matrix3f m, float v) { m.m21 = v; }
    public static void m3Put20(Matrix3f m, float v) { m.m02 = v; }
    public static void m3Put21(Matrix3f m, float v) { m.m12 = v; }
    public static void m3Put22(Matrix3f m, float v) { m.m22 = v; }

    // ------------------------------------------------------------------ Vector3d (public fields in both)

    public static void v3dSet(Vector3d v, Vector3d o) {
        v.x = o.x;
        v.y = o.y;
        v.z = o.z;
    }

    public static void v3dSet(Vector3d v, double x, double y, double z) {
        v.x = x;
        v.y = y;
        v.z = z;
    }

    public static void v3dScale(Vector3d v, double f) {
        v.x *= f;
        v.y *= f;
        v.z *= f;
    }

    public static void v3dAdd(Vector3d v, Vector3d o) {
        v.x += o.x;
        v.y += o.y;
        v.z += o.z;
    }

    /** For tests: the old row-major elements of a 4x4 matrix. */
    static List<Float> rowList(Matrix4f m) {
        float[] a = rows(m);
        Float[] boxed = new Float[16];
        for (int i = 0; i < 16; i++) boxed[i] = a[i];
        return List.of(boxed);
    }

    /** Forge 1.19.2's {@code Transformation.push(poseStack)}: push, then translate, left rotation, scale, right rotation. */
    public static void transformationPush(com.mojang.math.Transformation t, com.mojang.blaze3d.vertex.PoseStack stack) {
        stack.pushPose();
        Vector3f translation = t.getTranslation();
        stack.translate(translation.x(), translation.y(), translation.z());
        stack.mulPose(t.getLeftRotation());
        Vector3f scale = t.getScale();
        stack.scale(scale.x(), scale.y(), scale.z());
        stack.mulPose(t.getRightRotation());
    }
}
