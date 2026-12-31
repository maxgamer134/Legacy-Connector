package legacyconnector.v1_12_2.net.minecraft.block;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.VanillaSubclasses1122;

/** The heights of BlockCrops, BlockCarrot and BlockPotato of 1.12.2 (their AABB arrays). */
class CropOutline1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static double top(BlockCrops crop, int age) {
        return crop.getBoundingBox(crop.withAge(age), null, new BlockPos(0, 64, 0)).maxY;
    }

    @Test
    void carrotsAndPotatoesAreLowerThanWheat() {
        for (int age = 0; age <= 7; age++) {
            assertEquals((age + 2) / 16.0D, top(new BlockCarrot(), age));
            assertEquals((age + 2) / 16.0D, top(new BlockPotato(), age));
        }
    }

    @Test
    void theHeightGoesByTheAgeNotByTheHighestAge() {
        assertEquals(0.5D, top(new VanillaSubclasses1122.ShortCrop(), 3));
    }
}
