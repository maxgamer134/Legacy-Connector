package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Which faces of an old mod's block model are lit corner by corner: those that do not lie flat against a side of the cube. */
class CornerLight1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static int packed(float x, float y, float z) {
        return (Math.round(x * 127) & 0xFF) | (Math.round(y * 127) & 0xFF) << 8 | (Math.round(z * 127) & 0xFF) << 16;
    }

    /** A face with these corners and normals (0: the model gives none). */
    private static BakedQuad face(Direction side, float[][] at, int... normals) {
        int[] v = new int[32];
        for (int i = 0; i < 4; i++) {
            for (int a = 0; a < 3; a++) v[i * 8 + a] = Float.floatToRawIntBits(at[i][a]);
            v[i * 8 + 7] = normals.length == 0 ? 0 : normals[i % normals.length];
        }
        return new BakedQuad(v, -1, side, null, true);
    }

    private static final float[][] UP = {{0, 1, 0}, {0, 1, 1}, {1, 1, 1}, {1, 1, 0}};
    /** Rises from the west's lower edge to the east's upper one. */
    private static final float[][] RAMP = {{0, 0, 0}, {0, 0, 1}, {1, 1, 1}, {1, 1, 0}};

    @Test
    void facesOfACubeStayWithTheGame() {
        assertFalse(CornerLight1122.slanted(face(Direction.UP, UP, packed(0, 1, 0))));
        assertFalse(CornerLight1122.slanted(face(Direction.UP, UP)), "no normal given: the face's own");
        assertFalse(CornerLight1122.slanted(face(Direction.WEST, new float[][] {{0, 1, 0}, {0, 0, 0}, {0, 0, 1}, {0, 1, 1}}, packed(-1, 0, 0))));
        assertFalse(CornerLight1122.slanted(face(Direction.WEST, new float[][] {{0, 1, 0}, {0, 0, 0}, {0, 0, 1}, {0, 1, 1}})));
    }

    @Test
    void slantedAndRoundFacesDoNot() {
        assertTrue(CornerLight1122.slanted(face(Direction.UP, RAMP, packed(-0.707F, 0.707F, 0))));
        assertTrue(CornerLight1122.slanted(face(Direction.UP, RAMP)), "no normal given: the face's own");
        assertTrue(CornerLight1122.slanted(face(Direction.UP, UP, packed(0.38F, 0.92F, 0), packed(-0.38F, 0.92F, 0))), "a flat piece of a round side");
        assertTrue(CornerLight1122.slanted(face(Direction.DOWN, UP, packed(0, 1, 0))), "said to be on the other side");
    }

    @Test
    void theGameLightsCornersByTheirOrder() {
        for (Direction side : Direction.values()) {
            float[][] box = new float[4][];
            var order = net.minecraft.client.renderer.FaceInfo.fromFacing(side);
            for (int i = 0; i < 4; i++) {
                var c = order.getVertexInfo(i);
                box[i] = new float[] {c.xFace == Direction.EAST.ordinal() ? 0.75F : 0.25F, c.yFace == Direction.UP.ordinal() ? 1 : 0, c.zFace == Direction.SOUTH.ordinal() ? 1 : 0.5F};
            }
            assertTrue(CornerLight1122.cornersInOrder(face(side, box)), side + ": as the game bakes it");
            assertFalse(CornerLight1122.cornersInOrder(face(side, new float[][] {box[1], box[2], box[3], box[0]})), side + ": begins at another corner");
            assertFalse(CornerLight1122.cornersInOrder(face(side, new float[][] {box[0], box[1], box[2], box[2]})), side + ": a triangle");
            assertFalse(CornerLight1122.cornersInOrder(face(side, new float[][] {box[0], box[2], box[3], box[3]})), side + ": the other triangle");
        }
        assertTrue(CornerLight1122.cornersInOrder(face(Direction.UP, UP)));
    }

    @Test
    void aFaceInsideTheCubeIsLitByItsPlace() {
        assertFalse(CornerLight1122.setBack(face(Direction.UP, UP)));
        assertTrue(CornerLight1122.setBack(face(Direction.UP, new float[][] {{0, 0.6F, 0}, {0, 0.6F, 1}, {1, 0.6F, 1}, {1, 0.6F, 0}})));
        assertFalse(CornerLight1122.setBack(face(Direction.WEST, new float[][] {{0, 1, 0}, {0, 0, 0}, {0, 0, 1}, {0, 1, 1}})));
        assertTrue(CornerLight1122.setBack(face(Direction.WEST, new float[][] {{0.3F, 1, 0}, {0.3F, 0, 0}, {0.3F, 0, 1}, {0.3F, 1, 1}})));
    }

    /** The base below its overlay: with one of them drawn here and the other by the game afterwards, the base would hide the overlay. */
    @Test
    void oneFaceThatDiffersTakesTheWholeListAlong() {
        BakedQuad base = face(Direction.UP, UP), turned = face(Direction.UP, new float[][] {UP[1], UP[2], UP[3], UP[0]}), ramp = face(Direction.UP, RAMP);
        assertFalse(CornerLight1122.needed(List.of(base, base), true));
        assertTrue(CornerLight1122.needed(List.of(base, turned), true));
        assertTrue(CornerLight1122.needed(List.of(turned, base), true));
        assertFalse(CornerLight1122.needed(List.of(base, turned), false), "without smooth light the order of the corners doesn't matter");
        assertTrue(CornerLight1122.needed(List.of(base, ramp), false));
    }

    @Test
    void aModelOfSeveralPartsGivesAListOfItsOwnKind() {
        BakedQuad base = face(Direction.UP, UP), ramp = face(Direction.UP, RAMP);
        List<BakedQuad> parts = net.neoforged.neoforge.common.util.ConcatenatedListView.of(List.of(List.of(base, base), List.of(ramp)));
        assertTrue(CornerLight1122.needed(parts, true));
    }

    @Test
    void aFaceWithoutAreaIsLeftAlone() {
        assertTrue(CornerLight1122.cornersInOrder(face(Direction.UP, new float[4][3])));
        assertFalse(CornerLight1122.slanted(face(Direction.UP, new float[4][3])));
    }

    @Test
    void theGamesOwnBlocksAreNotTouched() {
        List<BakedQuad> quads = List.of(face(Direction.UP, RAMP));
        assertSame(quads, CornerLight1122.draw(quads, true, null, Blocks.STONE.defaultBlockState(), null, null, null, 0));
    }

    @Test
    void onlyModsWhoseForgeHadItOn() {
        assertEquals(Set.of("old", "older"), CornerLight1122.inPlace("old=1.14.4,older=1.13.2,mid=1.15.2,late=1.16.5,new=1.20.1"));
        assertEquals(Set.of(), CornerLight1122.inPlace(""));
    }
}
