package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Camera;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** 1.20.1's camera looked along its own +Z with +X to the left, today's looks along -Z with -X to the left; old code keeps its frame, the game keeps its own. */
class OldCameraFrameTest {
    private static final float RADIANS = (float) (Math.PI / 180.0);

    /** What 1.20.1's Camera.setRotation(yaw, pitch) put into the field. */
    private static Quaternionf old(float yaw, float pitch) {
        return new Quaternionf().rotationYXZ(-yaw * RADIANS, pitch * RADIANS, 0.0F);
    }

    /** What 1.20.1's GameRenderer.renderLevel turned the level by: the event's roll, then the two angles. */
    private static Matrix4f oldView(float yaw, float pitch, float roll) {
        return new Matrix4f().rotateZ(roll * RADIANS).rotateX(pitch * RADIANS).rotateY((yaw + 180.0F) * RADIANS);
    }

    private static Matrix4f view(Camera camera) {
        return new Matrix4f().rotation(OldCameraFrame.view(camera).conjugate(new Quaternionf()));
    }

    private static void same(Matrix4f is, Matrix4f should, String what) {
        assertTrue(is.equals(should, 1e-5F), () -> what + "\n" + is + "should be\n" + should);
    }

    /** A hosted mixin in Camera.setup, as a guided weapon's: every field by hand, the rotation in place. */
    private static void byHand(Camera camera, float yaw, float pitch) {
        OldCameraFrame.setXRot(camera, pitch);
        OldCameraFrame.setYRot(camera, yaw);
        Quaternionf rotation = OldCameraFrame.rotation(camera);
        rotation.rotationYXZ(-yaw * RADIANS, pitch * RADIANS, 0.0F);
        camera.getLookVector().set(0, 0, 1).rotate(rotation);
        camera.getUpVector().set(0, 1, 0).rotate(rotation);
        camera.getLeftVector().set(1, 0, 0).rotate(rotation);
    }

    @Test
    void aViewWrittenByHandIsTheOldGames() {
        for (int yaw = -180; yaw <= 180; yaw += 30) for (int pitch = -90; pitch <= 90; pitch += 15) {
            String at = yaw + " " + pitch;
            Camera camera = new Camera();
            camera.setRotation(17, -4);
            byHand(camera, yaw, pitch);
            same(view(camera), oldView(yaw, pitch, 0), at);
            // the game's own field holds the same: what faces the camera, and native mods
            same(new Matrix4f().rotation(camera.rotation.conjugate(new Quaternionf())), oldView(yaw, pitch, 0), at);
            // and the vectors are the ones the game would have made for that view
            Camera turned = new Camera();
            turned.setRotation(yaw, pitch);
            for (Vector3f[] v : new Vector3f[][] {{camera.getLookVector(), turned.getLookVector()}, {camera.getUpVector(), turned.getUpVector()},
                    {camera.getLeftVector(), turned.getLeftVector()}}) assertTrue(v[0].equals(v[1], 1e-5F), at + " " + v[0] + " " + v[1]);
        }
    }

    @Test
    void thereAndBackIsTheSameValueWithRoll() {
        for (int yaw = -180; yaw <= 180; yaw += 30) for (int pitch = -90; pitch <= 90; pitch += 15) for (int roll = -180; roll <= 180; roll += 45) {
            Quaternionf real = OldCameraFrame.ofAngles(yaw, pitch, roll), was = new Quaternionf(real);
            same(new Matrix4f().rotation(real.conjugate(new Quaternionf())), oldView(yaw, pitch, roll), yaw + " " + pitch + " " + roll);
            Quaternionf old = OldCameraFrame.toOld(real, new Quaternionf());
            // its own frame: forward +Z, left +X, up +Y stand where today's -Z, -X and +Y do
            for (float[] a : new float[][] {{0, 0, 1}, {1, 0, 0}, {0, 1, 0}}) {
                assertTrue(new Vector3f(a).rotate(old).equals(new Vector3f(-a[0], a[1], -a[2]).rotate(real), 1e-5F));
            }
            if (roll == 0) assertTrue(new Matrix4f().rotation(old).equals(new Matrix4f().rotation(old(yaw, pitch)), 1e-5F), yaw + " " + pitch);
            assertTrue(OldCameraFrame.toReal(old, old).equals(was), "exact");
        }
    }

    @Test
    void aChangeInPlaceReachesTheGameAndAKeptReferenceFollows() {
        Camera camera = new Camera();
        camera.setRotation(40, 10);
        Quaternionf kept = OldCameraFrame.rotation(camera);
        assertSame(kept, OldCameraFrame.rotation(camera));
        kept.rotateZ(0.5F);
        OldCameraFrame.settle(camera);
        assertTrue(new Matrix4f().rotation(camera.rotation).equals(new Matrix4f().rotation(OldCameraFrame.toReal(old(40, 10).rotateZ(0.5F), new Quaternionf())), 1e-5F));
        // 1.20.1 built the view from the angles: the rotation alone turned only what faces the camera
        same(view(camera), oldView(40, 10, 0), "the angles");

        camera.setRotation(-70, 25);
        OldCameraFrame.turned(camera);
        assertTrue(new Matrix4f().rotation(kept).equals(new Matrix4f().rotation(old(-70, 25)), 1e-5F));
        assertSame(camera.rotation, OldCameraFrame.view(camera));
    }

    @Test
    void aTurnByTheGameEndsWhatWasWritten() {
        Camera camera = new Camera();
        byHand(camera, 90, 30);
        camera.setRotation(-20, 5);
        OldCameraFrame.turned(camera); // the hook in setRotation
        assertFalse(OldCameraFrame.byHand(camera));
        same(view(camera), oldView(-20, 5, 0), "the game's");
    }

    @Test
    void theAnglesAloneTurnTheView() {
        Camera camera = new Camera();
        camera.setRotation(0, 0);
        Quaternionf facing = new Quaternionf(camera.rotation);
        OldCameraFrame.setAngles(camera, 120, -35);
        same(view(camera), oldView(120, -35, 0), "the angles");
        assertEquals(facing, camera.rotation, "what faces the camera kept its rotation");
    }

    @Test
    void aNativeModsChangeStays() {
        Camera camera = new Camera();
        camera.setRotation(10, 20);
        OldCameraFrame.rotation(camera);
        camera.rotation.rotateZ(0.3F);
        Quaternionf native_ = new Quaternionf(camera.rotation);
        assertEquals(native_, OldCameraFrame.view(camera));
        assertEquals(OldCameraFrame.toOld(native_, new Quaternionf()), OldCameraFrame.rotation(camera));
        // a camera no old code asked about is left alone
        Camera other = new Camera();
        OldCameraFrame.settle(other);
        OldCameraFrame.turned(other);
        assertSame(other.rotation, OldCameraFrame.view(other));
    }

    private static List<String> calls(Class<?> owner, String method) throws IOException {
        ClassNode node = new ClassNode();
        try (var in = owner.getResourceAsStream(owner.getSimpleName() + ".class")) {
            new ClassReader(in).accept(node, 0);
        }
        List<String> calls = new ArrayList<>();
        for (var m : node.methods) if ((m.name + m.desc).startsWith(method)) for (var i : m.instructions) if (i instanceof MethodInsnNode c) calls.add(c.owner + "." + c.name + c.desc);
        return calls;
    }

    /** What the two mixins hook into: the one write of the field, and the one read that turns the level. */
    @Test
    void theGameTurnsAndReadsTheRotationWhereTheHooksAre() throws IOException {
        assertEquals(1, calls(Camera.class, "setRotation(FFF)V").stream().filter("org/joml/Quaternionf.rotationYXZ(FFF)Lorg/joml/Quaternionf;"::equals).count());
        assertEquals(1, calls(net.minecraft.client.renderer.GameRenderer.class, "renderLevel(").stream()
                .filter("net/minecraft/client/Camera.rotation()Lorg/joml/Quaternionf;"::equals).count());
        String config = new String(OldCameraFrameTest.class.getResourceAsStream("/legacyconnector.mixins.json").readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(config.contains("\"CameraOldFrameMixin\"") && config.contains("\"GameRendererOldFrameMixin\""));
    }
}
