package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 1.16's {@code begin(int glMode, format)} took every primitive of GL 1.x; 1.17's enum has fewer. */
class DrawModes1165Test {
    private static final int QUAD_STRIP = 8, POLYGON = 9;

    @Test
    void everyPrimitiveOfGlIsDrawn() {
        for (int mode = 0; mode <= POLYGON; mode++) assertNotNull(Render1165.mode(mode, DefaultVertexFormat.POSITION_COLOR), "GL mode " + mode);
    }

    /** Three quads in a row: GL's quad i is 2i, 2i+1, 2i+3, 2i+2. The area and the winding of the triangles are the same. */
    @Test
    void aQuadStripCoversItsQuads() {
        double[][] v = {{0, 0}, {0, 1}, {2, 0}, {2, 1}, {3, -1}, {3, 2}, {5, 0}, {5, 1}};
        List<Double> quads = new ArrayList<>(), drawn = new ArrayList<>();
        for (int i = 0; i + 3 < v.length; i += 2) quads.add(area(v, i, i + 1, i + 3, i + 2));
        for (int i = 0; i + 3 < v.length; i += 2) drawn.add(triangle(v, i) + triangle(v, i + 1));
        assertEquals(VertexFormat.Mode.TRIANGLE_STRIP, Render1165.mode(QUAD_STRIP, DefaultVertexFormat.POSITION_COLOR));
        assertEquals(quads, drawn);
    }

    /** Triangle i of a strip; every second one is turned round, as GL does. */
    private static double triangle(double[][] v, int i) {
        return (i & 1) == 0 ? area(v, i, i + 1, i + 2) : area(v, i + 1, i, i + 2);
    }

    @Test
    void aPolygonIsAFanOfItsFirstCorner() {
        double[][] v = {{0, 0}, {3, 0}, {4, 2}, {2, 4}, {-1, 2}};
        double fan = 0;
        for (int i = 1; i + 1 < v.length; i++) fan += area(v, 0, i, i + 1);
        assertEquals(VertexFormat.Mode.TRIANGLE_FAN, Render1165.mode(POLYGON, DefaultVertexFormat.POSITION_COLOR));
        assertEquals(area(v, 0, 1, 2, 3, 4), fan);
    }

    /** Signed: the sign is the winding. */
    private static double area(double[][] v, int... corners) {
        double sum = 0;
        for (int i = 0; i < corners.length; i++) {
            double[] a = v[corners[i]], b = v[corners[(i + 1) % corners.length]];
            sum += a[0] * b[1] - b[0] * a[1];
        }
        return sum / 2;
    }
}
