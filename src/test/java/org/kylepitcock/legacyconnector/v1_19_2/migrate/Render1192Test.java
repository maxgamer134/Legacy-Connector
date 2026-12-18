package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.blaze3d.vertex.VertexSorting;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

/** 1.19.2's one-argument {@code RenderSystem.setProjectionMatrix}: the sorting 1.19.4 asks for comes from the kind of projection. */
class Render1192Test {
    @Test
    void orthographicProjectionsSortByDepthPerspectiveOnesByDistance() {
        assertSame(VertexSorting.ORTHOGRAPHIC_Z, Render1192.sortingFor(new Matrix4f().setOrtho(0, 320, 240, 0, 1000, 3000)));
        assertSame(VertexSorting.ORTHOGRAPHIC_Z, Render1192.sortingFor(new Matrix4f()));
        assertSame(VertexSorting.DISTANCE_TO_ORIGIN, Render1192.sortingFor(new Matrix4f().setPerspective((float) Math.toRadians(70), 16 / 9F, 0.05F, 256)));
    }
}
