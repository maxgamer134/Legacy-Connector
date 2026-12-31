package legacyconnector.v1_12_2.net.minecraft.world.gen.structure;

import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Forge asks a village piece for a profession; one that only knows the numbered question of vanilla still answers through it. */
class VillageProfession1122Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    public static class House extends StructureVillagePieces.Village {
        @Override
        public boolean addComponentParts(World world, Random random, StructureBoundingBox box) {
            return true;
        }
    }

    /** The second villager of this one is a priest, the others are what they were. */
    public static final class Church extends House {
        @Override
        public int chooseProfession(int count, int profession) {
            return count == 1 ? 2 : profession;
        }
    }

    @Test
    void theNumberedAnswerCounts() {
        var butcher = VillagerRegistry.getById(4);
        assertSame(butcher, new House().chooseForgeProfession(0, butcher));
        assertSame(butcher, new Church().chooseForgeProfession(0, butcher));
        assertSame(VillagerRegistry.getById(2), new Church().chooseForgeProfession(1, butcher));
    }

    /** All of its villagers are butchers. */
    public static final class Butchery extends House {
        @Override
        public int chooseProfession(int count, int profession) {
            return 4;
        }
    }

    /** 1.12.2 sets the piece's answer whatever it is, also when the villager happened to be just that already. */
    @Test
    void theAnswerCountsWhateverTheVillagerWasBefore() {
        var all = VillagerRegistry.mcc$professions();
        boolean same = false;
        for (int seed = 0; seed < 50; seed++) {
            var before = all.get(new Random(seed * 7919L * 1000003L).nextInt(all.size()));
            same |= before == VillagerRegistry.getById(4);
            assertSame(VillagerRegistry.getById(4), new Butchery().mcc$professionOf(0, new Random(seed * 7919L * 1000003L)));
            assertSame(before, new House().mcc$professionOf(0, new Random(seed * 7919L * 1000003L)));
        }
        org.junit.jupiter.api.Assertions.assertTrue(same, "none of the seeds gave a butcher");
    }

    @Test
    void aZombieVillagesPieceIsToldOfAFarmer() {
        var house = new House();
        house.isZombieInfested = true;
        assertSame(VillagerRegistry.getById(0), house.mcc$professionOf(0, new Random(1)));
    }
}
