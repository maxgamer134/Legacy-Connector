package org.kylebeep.legacyconnector.v1_17_1.world.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Up to 1.16 the box of a structure start is a field the start keeps, moves and changes itself; 1.17 works it out from the pieces. */
class StartBox1165Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class Piece extends StructurePiece {
        Piece(int y) {
            super(StructurePieceType.SWAMPLAND_HUT, 0, new BoundingBox(0, y, 0, 9, y + 4, 9));
        }

        @Override
        public void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {}

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox box, ChunkPos chunk,
                BlockPos pos) {
            move(0, 1, 0); // a piece that settles on the ground as it is placed
        }
    }

    private static class Of116 extends StructureStart1171<NoneFeatureConfiguration> {
        Of116(BoundingBox box) {
            super(null, 0, 0, box, 0, 0L);
        }
    }

    private static class Of117 extends StructureStart1171<NoneFeatureConfiguration> {
        Of117() {
            super(null, new ChunkPos(0, 0), 0, 0L);
        }
    }

    private static List<Integer> heights(BoundingBox box) {
        return List.of(box.minY(), box.maxY());
    }

    @Test
    void theBoxIsTheOneGivenUntilTheStartWorksItOut() {
        var start = new Of116(new BoundingBox(1, 2, 3, 4, 5, 6));
        start.pieces.add(new Piece(60));
        assertEquals(List.of(2, 5), heights(start.getBoundingBox()));
        start.pieces.add(new Piece(70));
        start.calculateBoundingBox();
        assertEquals(List.of(60, 74), heights(start.boundingBox));
        assertEquals(start.boundingBox, start.getBoundingBox());
        start.pieces.clear();
        start.calculateBoundingBox();
        assertTrue(start.boundingBox.maxX() < start.boundingBox.minX(), "nothing is inside the box of no pieces");
    }

    @Test
    void theBoxMovesWithThePieces() {
        var start = new Of116(null);
        start.pieces.add(new Piece(60));
        start.calculateBoundingBox();
        start.moveInsideHeights(new Random(1), 10, 10);
        assertEquals(List.of(10, 14), heights(start.boundingBox));
        assertEquals(List.of(10, 14), heights(start.pieces.get(0).getBoundingBox()));
    }

    @Test
    void aStartThatMakesItsBoxLargerKeepsIt() {
        var start = new Of116(null) {
            @Override
            public void calculateBoundingBox() {
                super.calculateBoundingBox();
                this.boundingBox = this.boundingBox.inflatedBy(12);
            }
        };
        start.pieces.add(new Piece(60));
        start.calculateBoundingBox();
        assertEquals(List.of(48, 76), heights(start.getBoundingBox()));
    }

    /** What a mod reads in its own {@code placeInChunk} after the super call, to fill the ground below its walls. */
    @Test
    void afterPlacingTheBoxIsAroundThePiecesAsTheyLie() {
        var start = new Of116(null);
        start.pieces.add(new Piece(60));
        start.calculateBoundingBox();
        start.placeInChunk(null, null, null, new Random(), new BoundingBox(0, 0, 0, 15, 255, 15), new ChunkPos(0, 0));
        assertEquals(List.of(61, 65), heights(start.boundingBox));
    }

    @Test
    void aStartOf117AsksThePiecesEachTime() {
        var start = new Of117();
        start.pieces.add(new Piece(60));
        assertEquals(List.of(60, 64), heights(start.getBoundingBox()));
        assertEquals(List.of(60, 64), heights(start.boundingBox));
        start.pieces.add(new Piece(70));
        assertEquals(List.of(60, 74), heights(start.getBoundingBox()));
    }

    /** 1.16 made every start with the box that holds nothing. */
    @Test
    void aStartBeginsWithTheEmptyBox() {
        List<BoundingBox> given = new ArrayList<>();
        StructureStartFactory1171<NoneFeatureConfiguration> factory = new StructureStartFactory1171<>() {
            @Override
            public StructureStart1171<NoneFeatureConfiguration> create(StructureFeature1171<NoneFeatureConfiguration> feature, int x, int z, BoundingBox box,
                    int references, long seed) {
                given.add(box);
                return new Of116(box);
            }
        };
        factory.create(null, new ChunkPos(0, 0), 0, 0L);
        BoundingBox box = given.get(0);
        assertEquals(List.of(Integer.MAX_VALUE, Integer.MIN_VALUE), List.of(box.minX(), box.maxX()));
        assertNotNull(StructureStart1171.INVALID_START.boundingBox);
    }

    static class City extends EndCityFeature1171.EndCityStart {
        FeatureConfiguration asked;

        City() {
            super(null, 0, 0, null, 0, 0L);
        }

        public void generatePieces(RegistryAccess registries, ChunkGenerator generator, StructureTemplateManager templates, int x, int z, Biome biome,
                NoneFeatureConfiguration config) {
            asked = config;
        }
    }

    static class Mansion extends WoodlandMansionFeature1171.WoodlandMansionStart {
        FeatureConfiguration asked;

        Mansion() {
            super(null, 0, 0, null, 0, 0L);
        }

        public void generatePieces(RegistryAccess registries, ChunkGenerator generator, StructureTemplateManager templates, int x, int z, Biome biome,
                NoneFeatureConfiguration config) {
            asked = config;
        }
    }

    static class Hut extends SwamplandHutFeature1171.FeatureStart {
        FeatureConfiguration asked;

        Hut() {
            super(null, 0, 0, null, 0, 0L);
        }

        public void generatePieces(RegistryAccess registries, ChunkGenerator generator, StructureTemplateManager templates, int x, int z, Biome biome,
                NoneFeatureConfiguration config) {
            asked = config;
        }
    }

    /** A mod's start of a city, a mansion or a hut overrides the form with the empty configuration, and calls that form of its parent. */
    @Test
    void theStartsOfCitiesMansionsAndHutsHaveTheirOwnForm() throws Exception {
        FeatureConfiguration config = NoneFeatureConfiguration.INSTANCE;
        var city = new City();
        var mansion = new Mansion();
        var hut = new Hut();
        for (StructureStart1171<FeatureConfiguration> start : List.<StructureStart1171<FeatureConfiguration>>of(city, mansion, hut)) {
            assertNotNull(start.getClass().getSuperclass().getDeclaredMethod("generatePieces", RegistryAccess.class, ChunkGenerator.class,
                    StructureTemplateManager.class, int.class, int.class, Biome.class, NoneFeatureConfiguration.class));
            start.generatePieces(null, null, null, 0, 0, null, config);
        }
        assertEquals(List.of(config, config, config), List.of(city.asked, mansion.asked, hut.asked));
    }
}
