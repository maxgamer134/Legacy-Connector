package legacyconnector.v1_12_2.net.minecraft.world.gen.structure;

import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12 village doors: acacia for style 2 (savanna), spruce for style 3 (taiga), oak otherwise. */
class VillageDoor1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static final class Piece extends StructureVillagePieces.Village {
        @Override
        public boolean addComponentParts(World worldIn, Random randomIn, StructureBoundingBox box) {
            return false;
        }
    }

    @Test
    void theDoorFollowsTheVillageStyle() {
        var piece = new Piece();
        var expected = new Object[] {Blocks.OAK_DOOR, Blocks.OAK_DOOR, Blocks.ACACIA_DOOR, Blocks.SPRUCE_DOOR};
        for (int type = 0; type < expected.length; type++) {
            piece.structureType = type;
            assertSame(expected[type], piece.biomeDoor(), "style " + type);
        }
    }
}
