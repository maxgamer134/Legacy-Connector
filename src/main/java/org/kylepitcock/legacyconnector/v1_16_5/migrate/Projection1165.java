package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.util.ArrayDeque;
import java.util.Deque;
import org.joml.Matrix4f;

/**
 * The GL projection matrix of 1.16 ({@code matrixMode(GL_PROJECTION)}, then {@code pushMatrix}, {@code loadIdentity}, {@code ortho}, ...,
 * {@code popMatrix}), as 1.21.1's {@code RenderSystem} projection matrix and its vertex sorting. A projection built with {@code ortho} sorts along Z (as
 * the game's own orthographic projections do); a pop restores the sorting that was pushed. 1.16 called these on the render thread only.
 */
public final class Projection1165 {
    private Projection1165() {}

    private record Saved(Matrix4f matrix, VertexSorting sorting) {}

    private static final Deque<Saved> STACK = new ArrayDeque<>();

    static void push() {
        if (STACK.size() >= 64) return; // GL's projection stack is 2 to 4 deep; a mod that never pops must not grow this without bound
        STACK.push(new Saved(new Matrix4f(RenderSystem.getProjectionMatrix()), RenderSystem.getVertexSorting()));
    }

    static void pop() {
        Saved s = STACK.poll();
        if (s != null) RenderSystem.setProjectionMatrix(s.matrix, s.sorting);
    }

    static void identity() {
        RenderSystem.setProjectionMatrix(new Matrix4f(), RenderSystem.getVertexSorting());
    }

    static void mul(Matrix4f m) {
        mul(m, RenderSystem.getVertexSorting());
    }

    private static void mul(Matrix4f m, VertexSorting sorting) {
        RenderSystem.setProjectionMatrix(new Matrix4f(RenderSystem.getProjectionMatrix()).mul(m), sorting);
    }

    /** {@code RenderSystem.ortho(left, right, bottom, top, near, far)}: {@code glOrtho} multiplies the current matrix (usually the projection). */
    public static void ortho(double left, double right, double bottom, double top, double near, double far) {
        Matrix4f ortho = orthoMatrix(left, right, bottom, top, near, far);
        if (Render1165.projection()) mul(ortho, VertexSorting.ORTHOGRAPHIC_Z);
        else Render1165.multMatrix(ortho);
    }

    /** {@code glOrtho}'s matrix (OpenGL clip space, depth -1 to 1). */
    static Matrix4f orthoMatrix(double left, double right, double bottom, double top, double near, double far) {
        return new Matrix4f().setOrtho((float) left, (float) right, (float) bottom, (float) top, (float) near, (float) far);
    }
}
