package org.kylebeep.legacyconnector.v1_14_4.client.model;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.math.Transformation;
import java.util.Optional;
import javax.vecmath.Vector3f;
import javax.vecmath.Vector4f;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Forge 28's transformations and quads on Minecraft's. */
class Models1144Test {
    private static void near(float x, float y, float z, Vector4f v) {
        assertArrayEquals(new float[] {x, y, z}, new float[] {v.x, v.y, v.z}, 1.0E-5F);
    }

    @Test
    void aBlockRotationTurnsAboutTheBlocksCentre() {
        TRSRTransformation1144 t = TRSRTransformation1144.from(BlockModelRotation.X0_Y90);
        Vector4f corner = new Vector4f(0, 0, 0, 1);
        t.transformPosition(corner);
        near(1, 0, 0, corner);   // north west goes to north east
        assertEquals(Direction.EAST, t.rotateTransform(Direction.NORTH));
        assertEquals(Direction.EAST, TRSRTransformation1144.from(Direction.EAST).rotateTransform(Direction.NORTH));
    }

    @Test
    void minecraftsRotationComesBackFromTheForgeState() {
        for (BlockModelRotation r : BlockModelRotation.values()) {
            BasicState1144 state = new BasicState1144(TRSRTransformation1144.from(r), false);
            assertTrue(new org.joml.Matrix4f(r.transformation().getMatrixCopy()).equals(new org.joml.Matrix4f(state.getRotation().getMatrixCopy()), 1.0E-5F), r.name());
            Transformation direct = r.transformation();
            assertTrue(new org.joml.Matrix4f(States1144.getRotation(state).transformation().getMatrixCopy())
                    .equals(new org.joml.Matrix4f(direct.getMatrixCopy()), 1.0E-4F), r.name());
        }
    }

    /** Forge patched IModelState onto ModelRotation: the enum constant arrives where the interface is expected, which the verifier lets through. */
    @Test
    void theForgeViewOfAMinecraftStateHasItsRotation() {
        Optional<TRSRTransformation1144> root = States1144.apply(States1144.getState(BlockModelRotation.X0_Y180), Optional.empty());
        Vector4f p = new Vector4f(0, 0, 0, 1);
        root.orElseThrow().transformPosition(p);
        near(1, 0, 1, p);
    }

    @Test
    void anglesComeBackFromTheRotation() {
        Vector3f angles = TRSRTransformation1144.toXYZDegrees(TRSRTransformation1144.quatFromXYZDegrees(new Vector3f(30, 45, -20)));
        assertArrayEquals(new float[] {30, 45, -20}, new float[] {angles.x, angles.y, angles.z}, 1.0E-3F);
    }

    /** Top face, counter-clockwise seen from above. */
    private static final float[][] TOP = {{0, 1, 0}, {0, 1, 1}, {1, 1, 1}, {1, 1, 0}};

    @Test
    void aQuadOfSevenIntsGetsTheBlockLayoutAndANormal() {
        int[] old = new int[28];
        for (int v = 0; v < 4; v++) {
            for (int i = 0; i < 3; i++) old[v * 7 + i] = Float.floatToRawIntBits(TOP[v][i]);
            old[v * 7 + 3] = 0xFF112233;
            old[v * 7 + 4] = Float.floatToRawIntBits(0.25F);
            old[v * 7 + 5] = Float.floatToRawIntBits(0.5F);
            old[v * 7 + 6] = 0x00F000F0;
        }
        BakedQuad quad = Quads1144.create(old, 2, null, null, true, DefaultVertexFormat.BLOCK);
        assertEquals(32, quad.getVertices().length);
        assertEquals(Direction.UP, quad.direction());
        assertEquals(0xFF112233, quad.getVertices()[8 + 3]);
        assertEquals(0x00F000F0, quad.getVertices()[8 + 6]);
        assertEquals(127 << 8, quad.getVertices()[8 + 7]);
    }

    @Test
    void itemFormatDataIsPackedInTheOldOrderAndRead() {
        int[] data = new int[28];
        var item = DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL;
        float[][] values = new float[item.getElements().size()][];
        for (int v = 0; v < 4; v++) {
            for (int e = 0; e < values.length; e++) {
                var element = item.getElements().get(e);
                float[] value = switch (element.usage()) {
                    case POSITION -> new float[] {TOP[v][0], TOP[v][1], TOP[v][2], 1};
                    case COLOR -> new float[] {1, 0, 0, 1};
                    case NORMAL -> new float[] {0, 1, 0, 0};
                    default -> new float[] {0.25F, 0.75F, 0, 1};
                };
                values[e] = value;
                Quads1144.pack(value, data, item, v, e);
            }
        }
        assertEquals(0xFF0000FF, data[3]);   // the colour follows the position, as in Forge 28's ITEM
        assertEquals(0.25F, Float.intBitsToFloat(data[4]));
        float[] back = new float[4];
        for (int e = 0; e < values.length; e++) {
            Quads1144.unpack(data, back, item, 3, e);
            int count = item.getElements().get(e).count();
            for (int i = 0; i < count; i++) assertEquals(values[e][i], back[i], 1.0E-2F);
        }
        BakedQuad quad = Quads1144.create(data, -1, Direction.UP, null, true, item);
        assertEquals(127, quad.getVertices()[7] >> 8 & 0xFF);
        assertEquals(0, quad.getVertices()[6]);
    }
}
