package legacyconnector.v1_12_2.net.minecraft.world.gen.feature;

import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.block.BlockDoublePlant.EnumPlantType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12's tall plant generator keeps the plant type it is given and places that plant. */
class DoublePlantType1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static Object plant(WorldGenDoublePlant gen) throws ReflectiveOperationException {
        var field = WorldGenDoublePlant.class.getDeclaredField("mcc$plant");
        field.setAccessible(true);
        return field.get(gen);
    }

    @Test
    void eachTypeIsItsPlant() throws Exception {
        var gen = new WorldGenDoublePlant();
        var types = new EnumPlantType[] {EnumPlantType.SUNFLOWER, EnumPlantType.SYRINGA, EnumPlantType.GRASS, EnumPlantType.FERN, EnumPlantType.ROSE,
            EnumPlantType.PAEONIA};
        var plants = new Block[] {Blocks.SUNFLOWER, Blocks.LILAC, Blocks.TALL_GRASS, Blocks.LARGE_FERN, Blocks.ROSE_BUSH, Blocks.PEONY};
        for (int i = 0; i < types.length; i++) {
            gen.setPlantType(types[i]);
            assertSame(plants[i], plant(gen), types[i].toString());
        }
    }
}
