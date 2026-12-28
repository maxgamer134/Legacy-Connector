package legacyconnector.v1_7_10.net.minecraft.world.gen.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.structures.DesertPyramidPiece;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import testmod1710.Broken1710;

/** A mod's generator that extends the game's stronghold or temple generator and says where: it gets the game's structure to place. */
class OwnGenerators1710Test {
    @BeforeAll
    static void game() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    private static class Strongholds extends MapGenStronghold {
        Strongholds() {
            this.rand = new Random(3);
            this.worldObj = new Broken1710.Yard();
        }
    }

    private static class Temples extends MapGenScatteredFeature {
        Temples() {
            this.rand = new Random(3);
            this.worldObj = new Broken1710.Yard(); // plains everywhere
        }
    }

    @Test
    void aStrongholdWithItsPortalRoomBelowTheSea() {
        StructureStart start = new Strongholds().getStructureStart(4, -7);
        var first = assertInstanceOf(StructureStrongholdPieces.Stairs2.class, start.getComponents().get(0));
        assertNotNull(first.strongholdPortalRoom);
        assertTrue(start.getBoundingBox().maxY < 63 - 10 || start.getBoundingBox().getYSize() >= 53, "top at " + start.getBoundingBox().maxY);
        assertEquals("Stronghold", start.func_143021_a(4, -7).getString("id"));
        assertNull(new MapGenStronghold().getStructureStart(4, -7), "the game's own are the modern ones");
    }

    @Test
    void aTempleByTheBiome() {
        StructureStart start = new Temples().getStructureStart(2, 5);
        assertEquals(1, start.getComponents().size());
        var temple = assertInstanceOf(ComponentScatteredFeaturePieces.DesertPyramid.class, start.getComponents().get(0));
        var box = temple.getBoundingBox();
        assertEquals("32 64 80 52 78 100", box.minX + " " + box.minY + " " + box.minZ + " " + box.maxX + " " + box.maxY + " " + box.maxZ);
        assertNull(new MapGenScatteredFeature().getStructureStart(2, 5));
    }

    @Test
    void theModernPieceStandsWhereTheOldOneDoesAndIsReadBack() {
        var temple = new ComponentScatteredFeaturePieces.DesertPyramid(new Random(9), 160, -32);
        NBTTagCompound saved = temple.func_143010_b();
        assertEquals("TeDP", saved.getString("id"));
        assertEquals(-1, saved.getInteger("HPos"));
        var piece = new DesertPyramidPiece(saved.mcc$modern());
        assertEquals(new BoundingBox(160, 64, -32, 180, 78, -12), piece.getBoundingBox());
        assertEquals(temple.coordBaseMode, piece.getOrientation().get2DDataValue());
        piece.move(0, 7, 0);
        temple.mcc$built(piece);
        assertEquals(71, temple.getBoundingBox().minY);
        assertEquals(21, temple.scatteredFeatureSizeX);
    }

    @Test
    void theHutIsLongerThanWide() {
        for (int seed = 0; seed < 8; seed++) {
            var hut = new ComponentScatteredFeaturePieces.SwampHut(new Random(seed), 0, 0);
            var box = hut.getBoundingBox();
            boolean alongZ = hut.coordBaseMode % 2 == 0;
            assertEquals(alongZ ? 7 : 9, box.getXSize());
            assertEquals(5, box.getYSize());
            assertEquals(alongZ ? 9 : 7, box.getZSize());
        }
    }

    /** The original's desert temple stands at 64 whatever the ground is; only the other two look for it. */
    @Test
    void theDesertTempleDoesNotLookForTheGround() {
        var temple = new ComponentScatteredFeaturePieces.DesertPyramid(new Random(9), 160, -32);
        assertTrue(temple.mcc$settled(null, null));
        var saved = new NBTTagCompound();
        temple.writeStructureToNBT(saved);
        var tag = saved.mcc$modern().copy();
        tag.putIntArray("BB", new int[] {160, 64, -32, 180, 78, -12});
        temple.mcc$modern(tag);
        assertEquals(0, tag.getIntOr("HPos", 0));
    }

    @Test
    void aBiomeAModTookOutGetsNoStronghold() {
        var plains = legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.plains;
        assertTrue(MapGenStronghold.mcc$biomes().contains(plains));
        var out = legacyconnector.v1_7_10.net.minecraftforge.common.BiomeManager.strongHoldBiomesBlackList;
        out.add(plains);
        try {
            assertEquals(false, MapGenStronghold.mcc$biomes().contains(plains));
        } finally {
            out.remove(plains);
        }
    }
}
