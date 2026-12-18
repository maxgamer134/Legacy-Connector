package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

/** The 1.19.2 {@code com.mojang.math} behaviour on JOML (stage C rows send old calls to {@link MathFacade1192}). */
class MathFacade1192Test {
    private static final float EPS = 1.0E-5F;

    private static Matrix4f sample() {
        Matrix4f m = MathFacade1192.m4New();
        float v = 1;
        for (int r = 0; r < 4; r++) {
            for (int c = 0; c < 4; c++) {
                float[] a = MathFacade1192.rows(m);
                a[r * 4 + c] = v * v - 3 * v + (r == c ? 7 : 0);
                MathFacade1192.store(m, a);
                v++;
            }
        }
        return m;
    }

    private static void assertMatrix(Matrix4f expected, Matrix4f actual) {
        assertArrayEquals(MathFacade1192.rows(expected), MathFacade1192.rows(actual), 1.0E-3F);
    }

    @Test
    void oldConstructorsStartAtZero() {
        assertArrayEquals(new float[16], MathFacade1192.rows(MathFacade1192.m4New()));
        assertArrayEquals(new float[9], MathFacade1192.rows(MathFacade1192.m3New()));
        Vector4f v = MathFacade1192.v4New();
        assertEquals(0, v.x);
        assertEquals(0, v.w, "1.19.2 new Vector4f() was (0, 0, 0, 0); JOML's is (0, 0, 0, 1)");
        assertEquals(1, MathFacade1192.v4FromV3(new Vector3f(1, 2, 3)).w);
    }

    @Test
    void oldFieldsAreRowColumn() {
        Matrix4f m = MathFacade1192.m4New();
        MathFacade1192.m4Put01(m, 5);
        MathFacade1192.m4Put30(m, 7);
        assertEquals(5, m.m10(), "old m01 (row 0, column 1) is JOML m10 (column 1, row 0)");
        assertEquals(7, m.m03());
        assertEquals(5, MathFacade1192.m4Get01(m));
        assertEquals(5, MathFacade1192.rows(m)[1]);
        Matrix3f n = MathFacade1192.m3New();
        MathFacade1192.m3Put12(n, 4);
        assertEquals(4, n.m21);
        assertEquals(4, MathFacade1192.m3Get12(n));
    }

    @Test
    void multiplyMatchesJoml() {
        Matrix4f a = sample(), b = MathFacade1192.m4FromQuaternion(new Quaternionf().rotationXYZ(0.3F, -0.7F, 1.1F));
        Matrix4f expected = new Matrix4f(a).mul(b);
        MathFacade1192.m4Multiply(a, b);
        assertMatrix(expected, a);
        Matrix4f c = sample();
        Matrix4f back = new Matrix4f(b).mul(c);
        MathFacade1192.m4MultiplyBackward(c, b);
        assertMatrix(back, c);
    }

    @Test
    void quaternionMatrixMatchesJomlRotation() {
        Quaternionf q = new Quaternionf().rotationXYZ(0.4F, 1.2F, -0.5F);
        assertMatrix(new Matrix4f().rotation(q), MathFacade1192.m4FromQuaternion(q));
        Matrix3f m3 = MathFacade1192.m3FromQuaternion(q);
        Matrix3f expected = new Matrix3f().rotation(q);
        assertArrayEquals(MathFacade1192.rows(expected), MathFacade1192.rows(m3), EPS);
    }

    @Test
    void invertIsAdjugateTimesDeterminantAsIn1192() {
        // a rotation has determinant 1: the old result is the inverse
        Matrix4f r = MathFacade1192.m4FromQuaternion(new Quaternionf().rotationXYZ(0.2F, 0.9F, -1.3F));
        Matrix4f inv = MathFacade1192.m4Copy(r);
        assertTrue(MathFacade1192.m4Invert(inv));
        assertMatrix(new Matrix4f(r).invert(), inv);
        // a scale of 2 (det 8): 1.19.2 multiplied the adjugate (det * inverse) by det again, so the result is det^2 * inverse
        Matrix4f s = MathFacade1192.createScaleMatrix(2, 2, 2);
        assertTrue(MathFacade1192.m4Invert(s));
        assertArrayEquals(new float[] {32, 0, 0, 0, 0, 32, 0, 0, 0, 0, 32, 0, 0, 0, 0, 64}, MathFacade1192.rows(s), EPS);
        assertFalse(MathFacade1192.m4Invert(MathFacade1192.m4New()), "a singular matrix stays and answers false");
    }

    @Test
    void transformsMatchJoml() {
        Quaternionf q = new Quaternionf().rotationXYZ(0.1F, 0.2F, 0.3F);
        Vector3f v = new Vector3f(1, 2, 3);
        Vector3f expected = q.transform(new Vector3f(v));
        MathFacade1192.v3Transform(v, q);
        assertEquals(expected.x, v.x, EPS);
        assertEquals(expected.y, v.y, EPS);
        assertEquals(expected.z, v.z, EPS);
        Matrix4f m = MathFacade1192.createTranslateMatrix(1, 2, 3);
        Vector4f p = new Vector4f(1, 1, 1, 1);
        MathFacade1192.v4Transform(p, m);
        assertEquals(2, p.x, EPS);
        assertEquals(3, p.y, EPS);
        assertEquals(4, p.z, EPS);
    }

    @Test
    void axisAngleAndEulerConstructors() {
        Quaternionf deg = MathFacade1192.qAxisAngle(new Vector3f(0, 1, 0), 90, true);
        Quaternionf joml = new Quaternionf().rotationAxis((float) Math.toRadians(90), 0, 1, 0);
        assertEquals(joml.x, deg.x, EPS);
        assertEquals(joml.y, deg.y, EPS);
        assertEquals(joml.w, deg.w, EPS);
        Quaternionf rot = MathFacade1192.v3RotationDegrees(new Vector3f(1, 0, 0), 45);
        assertEquals(new Quaternionf().rotationX((float) Math.toRadians(45)).x, rot.x, EPS);
        // fromXYZ multiplied the x, y and z rotations in that order, as JOML's rotationXYZ does
        Quaternionf e = MathFacade1192.fromXYZ(0.3F, -0.2F, 0.6F);
        Quaternionf xyz = new Quaternionf().rotationXYZ(0.3F, -0.2F, 0.6F);
        assertEquals(xyz.x, e.x, EPS);
        assertEquals(xyz.y, e.y, EPS);
        assertEquals(xyz.z, e.z, EPS);
        assertEquals(xyz.w, e.w, EPS);
        assertEquals(new Vector3f(), MathFacade1192.qToXYZ(new Quaternionf()));
        assertThrows(UnsupportedOperationException.class, () -> MathFacade1192.qSlerp(new Quaternionf(), new Quaternionf(), 0.5F));
    }

    @Test
    void normalizeAndOldInverseSquareRoot() {
        Vector3f zero = new Vector3f();
        assertFalse(MathFacade1192.v3Normalize(zero), "a zero vector is not normalised");
        Vector3f v = new Vector3f(3, 0, 4);
        assertTrue(MathFacade1192.v3Normalize(v));
        assertEquals(0.6F, v.x, 1.0E-3F);
        assertEquals(1 / (float) Math.sqrt(2), MathFacade1192.fastInvSqrt(2), 2.0E-3F);
    }

    @Test
    void matrix3SetClampsLikeTheOldSwitch() {
        Matrix3f m = MathFacade1192.m3New();
        MathFacade1192.m3Set(m, 0, 2, 9);
        assertEquals(9, MathFacade1192.m3Get02(m));
        MathFacade1192.m3Set(m, 2, 1, 4);
        assertEquals(4, MathFacade1192.m3Get21(m));
        MathFacade1192.m3Set(m, 7, 9, 1);
        assertEquals(1, MathFacade1192.m3Get22(m), "an index past 1 is the last row and column");
    }

    @Test
    void vectorMutatorsChangeInPlace() {
        Vector3f v = new Vector3f(1, 2, 3);
        MathFacade1192.v3Add(v, 1, 1, 1);
        MathFacade1192.v3Mul(v, 2);
        assertEquals(new Vector3f(4, 6, 8), v);
        MathFacade1192.v3Cross(v, new Vector3f(0, 0, 1));
        assertEquals(new Vector3f(6, -4, 0), v);
        assertEquals(6 * 6 + 16, MathFacade1192.v3Dot(v, v), EPS);
        Vector3f c = MathFacade1192.v3Copy(v);
        MathFacade1192.v3Set(c, 0, 0, 0);
        assertEquals(6, v.x, "copy is a new vector");
        MathFacade1192.v3Clamp(v, 0, 5);
        assertEquals(new Vector3f(5, 0, 0), v);
    }

    @Test
    void componentSettersWriteOneComponent() {
        Vector3f v = new Vector3f(1, 2, 3);
        MathFacade1192.v3SetX(v, 4);
        MathFacade1192.v3SetY(v, 5);
        MathFacade1192.v3SetZ(v, 6);
        assertEquals(new Vector3f(4, 5, 6), v);
        MathFacade1192.v3SetArray(v, new float[] {7, 8, 9, 10});
        assertEquals(new Vector3f(7, 8, 9), v);
        Vector4f w = new Vector4f(1, 2, 3, 4);
        MathFacade1192.v4SetX(w, 5);
        MathFacade1192.v4SetY(w, 6);
        MathFacade1192.v4SetZ(w, 7);
        MathFacade1192.v4SetW(w, 8);
        assertEquals(new Vector4f(5, 6, 7, 8), w);
        MathFacade1192.v4SetArray(w, new float[] {9, 10, 11, 12});
        assertEquals(new Vector4f(9, 10, 11, 12), w);
    }
}
