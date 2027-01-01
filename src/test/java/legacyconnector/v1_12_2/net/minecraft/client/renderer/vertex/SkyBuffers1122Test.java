package legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderGlobal;
import org.junit.jupiter.api.Test;

/** A mod's sky renderer finds vanilla's sky meshes in the world renderer, as buffers it can bind and draw. */
class SkyBuffers1122Test {
    @Test
    void theWorldRendererHoldsTheSkysBuffers() {
        RenderGlobal renderer = new RenderGlobal(null);
        check(renderer.skyVBO, 10816, 16.0);
        check(renderer.sky2VBO, 10816, -16.0);
        check(renderer.starVBO, 3120, 69.8477);
        // with buffers in use 1.12.2 leaves the lists unset
        assertEquals(-1, renderer.glSkyList);
        assertEquals(-1, renderer.glSkyList2);
        assertEquals(-1, renderer.starGLCallList);
    }

    private static void check(VertexBuffer buffer, int vertices, double firstY) {
        buffer.bindBuffer();
        var draw = buffer.mcc$decoded(7);
        assertEquals(vertices, draw.vertices().size());
        assertEquals(firstY, draw.vertices().get(0)[1], 1.0E-3);
    }
}
