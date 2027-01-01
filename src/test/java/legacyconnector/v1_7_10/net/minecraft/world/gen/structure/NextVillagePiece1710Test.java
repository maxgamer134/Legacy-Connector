package legacyconnector.v1_7_10.net.minecraft.world.gen.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.junit.jupiter.api.Test;

/** 1.7.10's choice of the next village building, as mods with a village layout of their own call it. */
class NextVillagePiece1710Test {
    private static final class Unfit extends StructureVillagePieces.Village {
        @Override
        public boolean addComponentParts(World world, Random rand, StructureBoundingBox box) {
            return true;
        }
    }

    private static StructureVillagePieces.Start start(StructureVillagePieces.PieceWeight... weights) {
        return new StructureVillagePieces.Start(null, 0, new Random(1), 0, 0, new ArrayList<>(List.of(weights)), 0);
    }

    private static StructureVillagePieces.Village next(StructureVillagePieces.Start start, List<Object> pieces) {
        return StructureVillagePieces.getNextVillageComponent(start, pieces, new Random(1), 40, 64, 40, 0, 1);
    }

    @Test
    void aLampPostStandsWhereNothingFits() {
        List<Object> pieces = new ArrayList<>();
        var lamp = assertInstanceOf(StructureVillagePieces.Torch.class, next(start(new StructureVillagePieces.PieceWeight(Unfit.class, 5, 1)), pieces));
        assertEquals(List.of(), pieces); // the caller adds it
        pieces.add(lamp);
        assertNull(next(start(new StructureVillagePieces.PieceWeight(Unfit.class, 5, 1)), pieces));
    }

    @Test
    void nothingComesWhenNoPieceIsLeft() {
        var full = new StructureVillagePieces.PieceWeight(Unfit.class, 5, 1);
        full.villagePiecesSpawned = 1;
        assertNull(next(start(full), new ArrayList<>()));
        assertNull(next(start(), new ArrayList<>()));
    }
}
