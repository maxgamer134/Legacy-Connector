package legacyconnector.v1_7_10.net.minecraft.world.gen.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager;
import legacyconnector.v1_7_10.net.minecraft.world.storage.MapStorage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import testmod1710.Broken1710;

/** A village that a mod's generator has laid out is kept in the world, as 1.7.10 kept it. */
class SavedVillage1710Test {
    @BeforeAll
    static void game() {
        org.kylebeep.legacyconnector.GameForTests.boot();
        desert = new Desert();
    }

    private static final class Desert extends WorldChunkManager {
        @Override
        public BiomeGenBase getBiomeGenAt(int x, int z) {
            return BiomeGenBase.desert;
        }
    }

    private static WorldChunkManager desert;

    private static World world() {
        return new Broken1710.Yard() {
            @Override
            public WorldChunkManager getWorldChunkManager() {
                return desert;
            }
        };
    }

    // the game's own generator counts as the overworld's in a world without a level, so this is a mod's
    private static final class Villages extends MapGenVillage {
        Villages(World world, MapStorage storage) {
            this.worldObj = world;
            this.rand = new Random(5);
            mcc$load(world, storage);
        }
    }

    /** The names of 1.7.10's StructureVillagePieces.registerVillagePieces. */
    @Test
    void everyPieceHasTheNameItIsSavedBy() {
        Map<String, StructureComponent> pieces = new TreeMap<>(Map.of("ViBH", new StructureVillagePieces.House1(), "ViDF", new StructureVillagePieces.Field1(),
                "ViF", new StructureVillagePieces.Field2(), "ViPH", new StructureVillagePieces.Hall(), "ViSH", new StructureVillagePieces.House4Garden(),
                "ViSmH", new StructureVillagePieces.WoodHut(), "ViST", new StructureVillagePieces.Church(), "ViS", new StructureVillagePieces.House2(),
                "ViStart", new StructureVillagePieces.Start(), "ViSR", new StructureVillagePieces.Path()));
        pieces.put("ViL", new StructureVillagePieces.Torch());
        pieces.put("ViTRH", new StructureVillagePieces.House3());
        pieces.put("ViW", new StructureVillagePieces.Well());
        Map<String, String> names = new TreeMap<>();
        pieces.forEach((name, piece) -> names.put(name, String.valueOf(MapGenStructureIO.func_143036_a(piece))));
        for (var e : names.entrySet()) assertEquals(e.getKey(), e.getValue());
    }

    /** Half of a village is built when the world is left: the rest goes on from the save, on the same ground and with its villagers counted. */
    @Test
    void aVillageGoesOnWhereItWasLeft() {
        var storage = new MapStorage((net.minecraft.world.level.storage.DimensionDataStorage) null);
        World world = world();
        Villages before = new Villages(world, storage);
        StructureStart start = before.getStructureStart(3, 5);
        assertTrue(start.getComponents().size() > 1, "a well and its streets");
        var well = (StructureVillagePieces.Start) start.getComponents().get(0);
        assertTrue(well.mcc$legacyLayout());
        well.field_143015_k = 71;
        well.getBoundingBox().offset(0, 9, 0);
        before.func_143026_a(3, 5, start);

        Villages after = new Villages(world, storage);
        var read = (StructureStart) MapGenStructure.mcc$structureMap(after).get(legacyconnector.v1_7_10.net.minecraft.world.ChunkCoordIntPair.chunkXZ2Int(3, 5));
        assertNotNull(read, "the village was not saved");
        assertEquals(text(start.getComponents()), text(read.getComponents()));
        var again = (StructureVillagePieces.Start) read.getComponents().get(0);
        assertEquals(71, again.field_143015_k);
        assertSame(desert, again.getWorldChunkManager());
        assertSame(BiomeGenBase.desert, again.biome);
        assertTrue(again.inDesert);
        for (Object o : read.getComponents()) {
            var piece = (StructureVillagePieces.Village) o;
            assertTrue(piece.mcc$legacyLayout(), "built as the piece of an old village still");
            assertSame(again, piece.mcc$startPiece());
            assertEquals(1, piece.func_143010_b().getByte("Desert"));
        }
    }

    /** The layer saves every piece of a village by itself: read back without its start, a house still gets its villager. */
    @Test
    void aPieceReadBackAloneIsStillOfAnOldVillage() {
        World world = world();
        StructureStart start = new Villages(world, new MapStorage((net.minecraft.world.level.storage.DimensionDataStorage) null)).getStructureStart(3, 5);
        for (Object o : start.getComponents()) {
            var piece = (StructureVillagePieces.Village) o;
            for (int save = 0; save < 2; save++) { // and is saved again
                piece = (StructureVillagePieces.Village) MapGenStructureIO.func_143032_b(piece.func_143010_b(), world);
                assertTrue(piece.mcc$legacyLayout(), piece.getClass().getSimpleName());
            }
        }
        var field = new StructureVillagePieces.Field1();
        field.boundingBox = new StructureBoundingBox(0, 60, 0, 5, 65, 5);
        var modern = MapGenStructureIO.func_143032_b(field.func_143010_b(), world);
        org.junit.jupiter.api.Assertions.assertFalse(((StructureVillagePieces.Village) modern).mcc$legacyLayout(), "a stand-in for a modern village");
    }

    private static List<String> text(List<?> pieces) {
        return pieces.stream().map(o -> {
            var piece = (StructureComponent) o;
            var tag = piece.func_143010_b();
            return piece.getClass().getSimpleName() + piece.getBoundingBox() + tag.getInteger("O") + " " + tag.getInteger("GD") + " " + tag.getInteger("Length");
        }).toList();
    }
}
