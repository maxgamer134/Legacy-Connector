package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.client.EventPoseGuard;

/** The pose of a level stage for a mod with GL programs of its own: 1.20.1's pose and 1.20.1's model view while its listener runs. */
class StageModelView1201Test {
    private static final Matrix4f VIEW = new Matrix4f().rotationX(0.4F).rotateY(2);

    private static java.lang.reflect.Field renderThread() throws ReflectiveOperationException {
        var field = RenderSystem.class.getDeclaredField("renderThread");
        field.setAccessible(true);
        return field;
    }

    private Object otherRenderThread;
    private Runnable otherFlush;
    private final List<Matrix4f> flushed = new ArrayList<>();

    @BeforeEach
    void turned() throws ReflectiveOperationException {
        GameForTests.boot();
        otherRenderThread = renderThread().get(null);
        renderThread().set(null, Thread.currentThread());
        otherFlush = StageModelView1201.flush;
        StageModelView1201.flush = () -> flushed.add(new Matrix4f(RenderSystem.getModelViewMatrix()));
        RenderSystem.getModelViewStack().pushMatrix().mul(VIEW);
        RenderSystem.applyModelViewMatrix();
    }

    @AfterEach
    void back() throws ReflectiveOperationException {
        RenderSystem.getModelViewStack().popMatrix();
        RenderSystem.applyModelViewMatrix();
        StageModelView1201.flush = otherFlush;
        renderThread().set(null, otherRenderThread);
    }

    private static RenderLevelStageEvent event() {
        return new RenderLevelStageEvent(RenderLevelStageEvent.Stage.AFTER_PARTICLES, null, new PoseStack(), VIEW, new Matrix4f(), 0, null, null, null);
    }

    private static void near(Matrix4f expected, Matrix4f actual) {
        assertTrue(expected.equals(actual, 1.0E-5F), () -> expected + " but was " + actual);
    }

    /** What a listener does between the two calls every translated listener is wrapped in. */
    private static void listener(RenderLevelStageEvent event, Runnable body) {
        Object[] state = EventPoseGuard.before(event);
        try {
            body.run();
        } finally {
            EventPoseGuard.after(state, "testmod", event);
        }
    }

    @Test
    void theRotationIsInThePoseAndNotInTheModelView() {
        RenderLevelStageEvent event = event();
        listener(event, () -> {
            PoseStack pose = StageModelView1201.pose(event);
            near(VIEW, pose.last().pose());
            near(new Matrix4f(), RenderSystem.getModelViewMatrix());
            near(new Matrix4f(), new Matrix4f(RenderSystem.getModelViewStack()));
            assertSame(pose, StageModelView1201.pose(event));
            near(VIEW, new Matrix4f(pose.last().normal()));
        });
        near(VIEW, RenderSystem.getModelViewMatrix());
        near(VIEW, new Matrix4f(RenderSystem.getModelViewStack()));
        // what waited was drawn with the rotation, what the mod left with its own
        assertEquals(2, flushed.size());
        near(VIEW, flushed.get(0));
        near(new Matrix4f(), flushed.get(1));
    }

    @Test
    void theNextListenerFindsTheStageAsItWas() {
        RenderLevelStageEvent event = event();
        listener(event, () -> StageModelView1201.pose(event));
        listener(event, () -> near(new Matrix4f(), legacyconnector.v1_20_1.ForgeApiTailClient1201.levelStagePose(event).last().pose()));
        listener(event, () -> near(VIEW, StageModelView1201.pose(event).last().pose()));
        assertEquals(4, flushed.size());
        near(VIEW, RenderSystem.getModelViewMatrix());
    }

    @Test
    void aListenerThatThrowsLeavesNothingBehind() {
        RenderLevelStageEvent event = event();
        try {
            listener(event, () -> {
                StageModelView1201.pose(event);
                throw new IllegalStateException();
            });
        } catch (IllegalStateException expected) {
        }
        near(VIEW, RenderSystem.getModelViewMatrix());
    }

    @Test
    void aStagePostedByAListenerHasItsOwn() {
        RenderLevelStageEvent outer = event(), inner = event();
        listener(outer, () -> {
            listener(inner, () -> near(VIEW, StageModelView1201.pose(inner).last().pose()));
            near(VIEW, RenderSystem.getModelViewMatrix());
            near(VIEW, StageModelView1201.pose(outer).last().pose());
        });
        near(VIEW, RenderSystem.getModelViewMatrix());
    }

    /** Nothing would put the model view back after the event. */
    @Test
    void outsideAListenerNothingIsChanged() {
        near(new Matrix4f(), StageModelView1201.pose(event()).last().pose());
        near(VIEW, RenderSystem.getModelViewMatrix());
        assertTrue(flushed.isEmpty());
    }

    /** The sky and the time after the level: the rotation is in the pose already. */
    @Test
    void whereRenderSystemHoldsNothingThePoseIsTheUsualOne() {
        RenderSystem.getModelViewStack().pushMatrix().identity();
        RenderSystem.applyModelViewMatrix();
        try {
            RenderLevelStageEvent event = event();
            listener(event, () -> {
                PoseStack pose = StageModelView1201.pose(event);
                assertSame(legacyconnector.v1_20_1.ForgeApiTailClient1201.levelStagePose(event), pose);
                near(VIEW, pose.last().pose());
            });
            assertTrue(flushed.isEmpty());
        } finally {
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }
}
