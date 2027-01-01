package org.kylebeep.legacyconnector.v1_17_1.world.structure;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What 1.16.5's {@code StructureStart.createTag(int, int)} wrote: the keys read in its bytecode, and one tag per piece. */
class StartTag1165Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    static class Start extends StructureStart1171<NoneFeatureConfiguration> {
        Start() { super(null, new ChunkPos(3, 4), 2, 0L); }
    }

    static class Piece extends StructurePiece {
        Piece() { super(StructurePieceType.DESERT_PYRAMID_PIECE, 5, new BoundingBox(1, 2, 3, 4, 5, 6)); }

        @Override protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) { tag.putString("own", "kept"); }

        @Override public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pos) {}
    }

    @Test
    void aStartWithAPiece() {
        Start start = new Start();
        start.addPiece(new Piece());
        CompoundTag tag = start.createTag(3, 4);
        assertEquals(Set.of("id", "ChunkX", "ChunkZ", "references", "BB", "Children"), tag.getAllKeys());
        assertEquals(3, tag.getInt("ChunkX"));
        assertEquals(4, tag.getInt("ChunkZ"));
        assertEquals(2, tag.getInt("references"));
        assertArrayEquals(new int[] {1, 2, 3, 4, 5, 6}, tag.getIntArray("BB"));
        CompoundTag piece = tag.getList("Children", 10).getCompound(0);
        assertEquals(Set.of("id", "BB", "O", "GD", "own"), piece.getAllKeys());
        assertEquals(5, piece.getInt("GD"));
    }

    @Test
    void anEmptyStartIsInvalid() {
        CompoundTag tag = new Start().createTag(3, 4);
        assertEquals(Set.of("id"), tag.getAllKeys());
        assertEquals("INVALID", tag.getString("id"));
    }
}
