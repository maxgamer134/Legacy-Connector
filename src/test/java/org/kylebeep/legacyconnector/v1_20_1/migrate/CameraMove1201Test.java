package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/** 1.16.5 to 1.20.1: {@code Camera.move} went {@code forwards * x + up * y + left * z}, with (0, 0, 1), (0, 1, 0) and (1, 0, 0) at yaw 0. */
class CameraMove1201Test {
    private static Vec3 moved(float yaw, double forward, double up, double left) throws ReflectiveOperationException {
        var camera = new Camera();
        var turn = Camera.class.getDeclaredMethod("setRotation", float.class, float.class);
        turn.setAccessible(true);
        turn.invoke(camera, yaw, 0.0F);
        Round7ClientCompat.cameraMove(camera, forward, up, left);
        return camera.getPosition();
    }

    private static void at(double x, double y, double z, Vec3 is) {
        assertArrayEquals(new double[] {x, y, z}, new double[] {is.x, is.y, is.z}, 1e-5);
    }

    @Test
    void theLastNumberGoesToTheLeft() throws ReflectiveOperationException {
        at(3, 2, 1, moved(0, 1, 2, 3)); // looking south, the left is east
        at(-1, 2, 3, moved(90, 1, 2, 3)); // looking west, the left is south
    }

    @Test
    void aMixinOnTheCallSeesTheOldNumbers() {
        assertEquals(-3.0D, MixinTargetCompat.rightToLeft(3.0F));
        assertEquals(0.0D, MixinTargetCompat.rightToLeft(0.0F));
        Object[] passed = new Object[4];
        MixinTargetCompat.moveByFloats(a -> {
            System.arraycopy(a, 0, passed, 0, 4);
            return null;
        }).call("camera", 1.0D, 2.0D, 3.0D);
        assertArrayEquals(new Object[] {"camera", 1.0F, 2.0F, -3.0F}, passed);
    }

    @Test
    void aWrappedTurnKeepsTheRoll() {
        Object[] passed = new Object[4];
        MixinTargetCompat.turnKeepingRoll(a -> {
            System.arraycopy(a, 0, passed, 0, 4);
            return null;
        }, 7.0F).call("camera", 1.0F, 2.0F);
        assertArrayEquals(new Object[] {"camera", 1.0F, 2.0F, 7.0F}, passed);
    }

    /** What the table's rows for hooks on the call rely on: the view and the view from the front are turned with the roll, the sleeper's without. */
    @Test
    void theGameTurnsTheCameraInTheOldOrder() throws java.io.IOException {
        var node = new org.objectweb.asm.tree.ClassNode();
        try (var in = Camera.class.getResourceAsStream("Camera.class")) {
            new org.objectweb.asm.ClassReader(in).accept(node, 0);
        }
        var calls = new java.util.ArrayList<String>();
        for (var m : node.methods) if (m.name.equals("setup")) for (var i : m.instructions)
            if (i instanceof org.objectweb.asm.tree.MethodInsnNode c && c.owner.equals(node.name) && c.name.equals("setRotation")) calls.add(c.desc);
        assertEquals(java.util.List.of("(FFF)V", "(FFF)V", "(FF)V"), calls);
    }
}
