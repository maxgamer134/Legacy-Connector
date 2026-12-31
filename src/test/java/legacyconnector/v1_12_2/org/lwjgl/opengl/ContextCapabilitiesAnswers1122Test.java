package legacyconnector.v1_12_2.org.lwjgl.opengl;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** LWJGL 2 fills each extension flag from the driver; every context the game runs on (3.2 core) has multisample textures. */
class ContextCapabilitiesAnswers1122Test {
    @Test
    void multisampleTexturesAreThere() throws Exception {
        // read through reflection: javac would copy a constant field's value into the test instead of reading the object's
        assertTrue(ContextCapabilities.class.getField("GL_ARB_texture_multisample").getBoolean(GLContext.getCapabilities()));
    }
}
