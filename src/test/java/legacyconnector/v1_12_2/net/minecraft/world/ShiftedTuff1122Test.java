package legacyconnector.v1_12_2.net.minecraft.world;

import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.HashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/** A 1.12.2 generator run again for the land below 0 asks for stone: tuff answers as deepslate does, or the mod leaves out every ore of its own there. */
class ShiftedTuff1122Test {
    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    private static legacyconnector.v1_12_2.net.minecraft.block.Block read(Block below) throws ReflectiveOperationException {
        var region = GenRegionForTests.modernHeights();
        region.blocks = new HashMap<>();
        for (int y = -64; y < 0; y++) region.blocks.put(new BlockPos(3, y, 3), below.defaultBlockState());
        var world = WorldBridge1122.wrap(region);
        World.mcc$enterShifted(-64);
        try {
            return world.getBlockState(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(3, 20, 3)).getBlock();
        } finally {
            World.mcc$leaveShifted();
        }
    }

    @Test
    void theRockDownThereIsStone() throws ReflectiveOperationException {
        assertSame(legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE, read(Blocks.DEEPSLATE));
        assertSame(legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE, read(Blocks.TUFF));
    }

    @Test
    void otherBlocksStayWhatTheyAre() throws ReflectiveOperationException {
        assertNotSame(legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE, read(Blocks.DIRT));
        assertNotSame(legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE, read(Blocks.CAVE_AIR));
    }
}
