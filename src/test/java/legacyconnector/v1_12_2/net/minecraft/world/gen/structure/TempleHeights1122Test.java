package legacyconnector.v1_12_2.net.minecraft.world.gen.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.Cavern1122;

/**
 * How high 1.12.2's temples stand (ComponentScatteredFeaturePieces, its bytecode): the desert temple stays at 64 and never asks for the ground; jungle temple and
 * hut stand on the average height of the ground under them, not below the world's own ground level (64).
 */
class TempleHeights1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** Flat land of this height. */
    private static Cavern1122 land(int height) {
        return new Cavern1122(5L) {
            @Override
            public BlockPos getTopSolidOrLiquidBlock(BlockPos pos) {
                return new BlockPos(pos.getX(), height, pos.getZ());
            }
        };
    }

    private static final StructureBoundingBox ALL = new StructureBoundingBox(-64, 0, -64, 63, 255, 63);

    /** "old box / modern box / height it settled on", after it was asked to build itself (there is no level to build in here). */
    private static String built(ComponentScatteredFeaturePieces.Feature temple, int ground) {
        temple.addComponentParts(land(ground), new Random(1), ALL);
        var piece = temple.mcc$modern.get(0);
        return temple.getBoundingBox().minY + " / " + piece.getBoundingBox().minY() + " / " + piece.createTag(null).getInt("HPos");
    }

    @Test
    void theDesertTempleStaysAt64() {
        assertEquals("64 / 64 / 0", built(new ComponentScatteredFeaturePieces.DesertPyramid(new Random(9), 16, -32), 40));
        assertEquals("64 / 64 / 0", built(new ComponentScatteredFeaturePieces.DesertPyramid(new Random(9), 16, -32), 90));
    }

    @Test
    void theOthersStandOnTheGround() {
        assertEquals("90 / 90 / 90", built(new ComponentScatteredFeaturePieces.JunglePyramid(new Random(9), 16, -32), 90));
        assertEquals("64 / 64 / 64", built(new ComponentScatteredFeaturePieces.JunglePyramid(new Random(9), 16, -32), 40));
        assertEquals("71 / 71 / 71", built(new ComponentScatteredFeaturePieces.SwampHut(new Random(9), 16, -32), 71));
        assertEquals("64 / 64 / 64", built(new ComponentScatteredFeaturePieces.SwampHut(new Random(9), 16, -32), 62));
    }

    /** The next chunk finds the height the first one settled on. */
    @Test
    void theHeightIsLookedForOnce() {
        var hut = new ComponentScatteredFeaturePieces.SwampHut(new Random(9), 16, -32);
        assertEquals("71 / 71 / 71", built(hut, 71));
        assertEquals("71 / 71 / 71", built(hut, 100));
    }

    @Test
    void aTempleOutsideTheChunkIsLeftOut() {
        var hut = new ComponentScatteredFeaturePieces.SwampHut(new Random(9), 160, -32);
        assertFalse(hut.addComponentParts(land(71), new Random(1), ALL));
        assertEquals(64, hut.getBoundingBox().minY);
    }

    /** Saved by a build that left the height to the modern piece: the rest of the building goes where its first half stands. */
    @Test
    void aTempleHalfBuiltBeforeStaysWhereItIs() {
        var temple = new ComponentScatteredFeaturePieces.JunglePyramid(new Random(9), 16, -32);
        var piece = temple.mcc$modern.get(0);
        piece.move(0, 3, 0);
        var saved = piece.createTag(null);
        saved.putInt("HPos", 67);
        temple.mcc$modern.set(0, piece.getType().load(null, saved));
        assertEquals("67 / 67 / 67", built(temple, 90));
    }
}
