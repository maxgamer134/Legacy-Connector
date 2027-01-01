package org.kylebeep.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePieceAccessor;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Misc1165;

/** 1.16's {@code addChildren(start, pieces, random)}: the list is the structure's own, which a piece reads and changes while the structure grows. */
class PiecesBuiltFromALiveList1165Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    /** A hall that asks the first piece how deep the building lies, grows one room and takes back a room that hits another. */
    private static class Hall extends StructurePiece {
        final int depth;

        Hall(int depth, int x) {
            super(StructurePieceType.JIGSAW, depth, new BoundingBox(x, 0, 0, x + 4, 4, 4));
            this.depth = depth;
        }

        Hall(CompoundTag tag) {
            super(StructurePieceType.JIGSAW, tag);
            this.depth = 0;
        }

        /** As the loader leaves a mod's override: 1.17's method asks the list. */
        @Override
        public void addChildren(StructurePiece start, StructurePieceAccessor accessor, RandomSource random) {
            grow(start, Structures1165.pieceList(accessor), random);
        }

        void grow(StructurePiece start, List<StructurePiece> pieces, RandomSource random) {
            assertSame(start, pieces.get(0), "the first piece is there when the next are made");
            if (depth == 2) return;
            Hall next = new Hall(depth + 1, depth * 10 + 10);
            pieces.add(next);
            Structures1165.addChildren(next, start, pieces, new java.util.Random(1));
            StructurePiece tooMuch = new Hall(9, 0);
            pieces.add(tooMuch);
            pieces.remove(tooMuch);
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox box, ChunkPos chunk,
                BlockPos pos) {
        }
    }

    @Test
    void aModsOwnListIsHandedOn() {
        List<StructurePiece> pieces = new ArrayList<>();
        Hall first = new Hall(0, 0);
        pieces.add(first);
        Structures1165.addChildren(first, first, pieces, new java.util.Random(1));
        assertEquals(3, pieces.size());
        assertSame(pieces, Structures1165.pieceList(Structures1165.accessor(pieces)));
    }

    @Test
    void theGamesBuilderGivesItsOwnList() {
        StructurePiecesBuilder builder = new StructurePiecesBuilder();
        Hall first = new Hall(0, 0);
        builder.addPiece(first);
        first.addChildren(first, builder, RandomSource.create(1));
        assertEquals(3, builder.build().pieces().size());
    }

    @Test
    void aPieceWithoutABoxIsNoNeighbour() {
        List<StructurePiece> pieces = new ArrayList<>(List.of(new Hall(0, 0) {
            @Override
            public BoundingBox getBoundingBox() {
                return null;
            }
        }));
        assertNull(Structures1165.findCollisionPiece(pieces, new BoundingBox(0, 0, 0, 9, 9, 9)));
        pieces.add(new Hall(1, 0));
        assertSame(pieces.get(1), Structures1165.findCollisionPiece(pieces, new BoundingBox(0, 0, 0, 9, 9, 9)));
    }

    private static List<Integer> numbers(BoundingBox b) {
        return List.of(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ());
    }

    @Test
    void aBoxUpsideDownStaysSoInANewAndInASavedPiece() {
        assertEquals(List.of(1, 9, 3, 4, 2, 6), numbers(Misc1165.boxAsGiven(1, 9, 3, 4, 2, 6)));
        assertEquals(List.of(2, 11, 6, 5, 4, 9), numbers(Misc1165.moved(Misc1165.boxAsGiven(1, 9, 3, 4, 2, 6), 1, 2, 3)));
        CompoundTag tag = new CompoundTag();
        tag.putIntArray("BB", new int[] {1, 9, 3, 4, 2, 6});
        CompoundTag ordered = Structures1165.withBox(tag);
        assertEquals(List.of(1, 2, 3, 4, 9, 6), numbers(new BoundingBox(1, 2, 3, 4, 9, 6)));
        int[] given = ordered.getIntArray("BB");
        assertEquals(List.of(1, 2, 3, 4, 9, 6), java.util.Arrays.stream(given).boxed().toList(), "what 1.17's piece accepts");
        assertEquals(List.of(1, 9, 3, 4, 2, 6), numbers(Structures1165.ownBox(ordered)), "what the piece gets back");
        assertEquals(List.of(1, 9, 3, 4, 2, 6), java.util.Arrays.stream(tag.getIntArray("BB")).boxed().toList(), "the saved tag stays");
    }
}
