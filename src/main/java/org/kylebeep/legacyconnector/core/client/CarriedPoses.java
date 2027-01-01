package org.kylebeep.legacyconnector.core.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayDeque;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * What a legacy {@code RenderLivingEvent.Pre} handler did to the GL matrix (pushed, then turned, moved or scaled) held for the model drawn after it, until
 * the mod's {@code Post} handler popped it: a villager laid down, a shrunk mob. The matrix the handlers left goes onto the modern pose stack between the
 * two events. Every draw of a living entity is opened and closed around the renderer's own method, so a draw inside another one (the same mob too) and
 * one that any mod cancels each end their own. A player has two such pairs, {@code RenderPlayerEvent} around the living one: what the outer handlers left is
 * still there in the inner events. Render thread only.
 */
public final class CarriedPoses {
    /** The matrix of a legacy frame at one moment. */
    public record Frame(Matrix4f pose, Matrix3f normal) {
        public static Frame of(PoseStack stack) {
            return new Frame(new Matrix4f(stack.last().pose()), new Matrix3f(stack.last().normal()));
        }

        /** Makes the stack's current matrix this one. */
        public void put(PoseStack stack) {
            stack.last().pose().set(pose);
            stack.last().normal().set(normal);
        }
    }

    /** A carried matrix: the entity's own before it, and the legacy frame as the handlers left it. */
    public record Held(Matrix4f own, Frame left) {}

    private static final class Draw {
        final PoseStack stack;
        final Object entity;
        Held held;

        Draw(PoseStack stack, Object entity) {
            this.stack = stack;
            this.entity = entity;
        }
    }

    private static final ArrayDeque<Draw> OPEN = new ArrayDeque<>();

    private CarriedPoses() {}

    /** A living entity's draw begins. The answer goes to {@link #close}. */
    public static Object open(PoseStack stack) {
        return open(stack, null);
    }

    /** {@link #open(PoseStack)} for one that may be a part of the draw of the same {@code entity} begun before (a player's living renderer). */
    public static Object open(PoseStack stack, Object entity) {
        var draw = new Draw(stack, entity);
        OPEN.push(draw);
        return draw;
    }

    /**
     * Pushes onto the entity's pose stack what the handlers changed between {@code before} and {@code left} (both in the legacy frame, whose origin is
     * the camera); nothing when they changed nothing, or when the event was not posted by a draw that is open.
     */
    public static void carry(PoseStack stack, Frame before, Frame left) {
        var draw = OPEN.peek();
        if (draw == null || draw.stack != stack || draw.held != null || left.pose().equals(before.pose(), 1e-5F)) return;
        var own = new Matrix4f(stack.last().pose());
        var pose = new Matrix4f(left.pose()).mul(new Matrix4f(before.pose()).invert()).mul(own);
        var normal = new Matrix3f(left.normal()).mul(new Matrix3f(before.normal()).invert()).mul(stack.last().normal());
        stack.pushPose();
        new Frame(pose, normal).put(stack);
        draw.held = new Held(own, left);
    }

    /** What is carried on this stack at the moment, or null. Of an entity's two draws: its place before the outer one, and the matrix as left last. */
    public static Held held(PoseStack stack) {
        var draw = OPEN.peek();
        if (draw == null || draw.stack != stack) return null;
        if (draw.entity == null) return draw.held;
        Held top = null, outer = null;
        for (var d : OPEN) { // the newest first
            if (d.stack != stack || d.entity != draw.entity) break;
            if (d.held == null) continue;
            if (top == null) top = d.held;
            outer = d.held;
        }
        return top == outer ? top : new Held(outer.own, top.left);
    }

    /** The entity's model is drawn: its pose stack is as it was before {@link #carry}. */
    public static void drop(PoseStack stack) {
        var draw = OPEN.peek();
        if (draw == null || draw.stack != stack || draw.held == null) return;
        draw.held = null;
        stack.popPose();
    }

    /** The draw is over, drawn, cancelled or failed; what it still carries goes. */
    public static void close(Object draw) {
        while (!OPEN.isEmpty()) {
            var top = OPEN.pop();
            if (top != draw) continue;
            if (top.held != null) top.stack.popPose();
            return;
        }
    }
}
