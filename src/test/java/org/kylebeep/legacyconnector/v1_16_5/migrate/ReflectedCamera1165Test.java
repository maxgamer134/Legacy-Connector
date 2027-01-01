package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.invoke.MethodHandles;
import legacyconnector.v1_20_1.Early1201;
import net.minecraft.client.Camera;
import org.joml.Quaternionf;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.client.OldCameraFrame;

/** The camera's angles and rotation looked up by name: what old code reads and writes that way goes where a direct access goes. */
class ReflectedCamera1165Test {
    @Test
    void anAngleWrittenByNameTurnsTheView() throws Throwable {
        Camera camera = new Camera();
        camera.setRotation(10, 20);
        var yaw = ReflectedFields1165.accessorField(Camera.class, "yRot");
        assertEquals(10.0F, Early1201.fieldGetFloat(yaw, camera));
        Early1201.fieldSetFloat(yaw, camera, 75.0F);
        assertEquals(75.0F, camera.yRot);
        assertTrue(OldCameraFrame.byHand(camera));
        var pitch = ReflectedFields1165.accessorField(Camera.class, "xRot");
        ReflectedFields1165.unreflectSetter(MethodHandles.lookup(), pitch).invoke(camera, -30.0F);
        assertEquals(-30.0F, (float) ReflectedFields1165.unreflectGetter(MethodHandles.lookup(), pitch).invoke(camera));
        Camera turned = new Camera();
        turned.setRotation(75, -30);
        assertTrue(OldCameraFrame.view(camera).equals(turned.rotation, 1e-6F));
    }

    @Test
    void theRotationByNameIsTheOldFramesOwn() throws Throwable {
        Camera camera = new Camera();
        camera.setRotation(10, 20);
        var rotation = ReflectedFields1165.accessorField(Camera.class, "rotation");
        assertSame(OldCameraFrame.rotation(camera), Early1201.fieldGet(rotation, camera));
        Early1201.fieldSet(rotation, camera, new Quaternionf());
        assertTrue(camera.rotation.equals(new Quaternionf(0, 1, 0, 0), 0.0F), "looking south: half a turn in today's frame");
    }

    /** A field that is no stand-in keeps Java's own way. */
    @Test
    void anotherFieldIsReadAndWrittenItself() throws Throwable {
        var field = Camera.class.getDeclaredField("eyeHeight");
        Camera camera = new Camera();
        Early1201.fieldSetFloat(field, camera, 1.5F);
        assertEquals(1.5F, Early1201.fieldGetFloat(field, camera));
    }
}
