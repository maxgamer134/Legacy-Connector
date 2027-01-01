package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.flatten.VanillaFlattening;

/** Where two old blocks are one block today, a 1.7.10 mod reads the one the table of old blocks names, whichever of the two was made first. */
class SharedModernBlocks1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** The bush of a desert is block 32; tall grass with metadata 0 only looks like it. */
    @Test
    void aDeadBushIsTheDeadBush() throws ReflectiveOperationException {
        var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(BlocksLevel.of(Map.of(new BlockPos(0, 64, 0), Blocks.DEAD_BUSH.defaultBlockState(),
                new BlockPos(1, 64, 0), Blocks.SHORT_GRASS.defaultBlockState())).withWorldData().withServer());
        assertSame(legacyconnector.v1_7_10.net.minecraft.init.Blocks.deadbush, world.getBlock(0, 64, 0));
        assertEquals(0, world.getBlockMetadata(0, 64, 0));
        assertSame(legacyconnector.v1_7_10.net.minecraft.init.Blocks.tallgrass, world.getBlock(1, 64, 0));
        assertEquals(1, world.getBlockMetadata(1, 64, 0));
    }

    @Test
    void everyBlockReadsAsTheTableSays() {
        var other = new ArrayList<String>();
        int asked = 0;
        for (var block : BuiltInRegistries.BLOCK) {
            var state = block.defaultBlockState();
            int key = VanillaFlattening.legacyKey(state);
            if (key < 0 || state.isAir() || VanillaFlattening.splitsAcrossIds(block)) continue;
            // 1.7.10 ends at 175 and has no 165 to 169: what came later reads by its own name
            if (key >> 4 > 175 || key >> 4 >= 165 && key >> 4 <= 169) continue;
            asked++;
            int id = legacyconnector.v1_7_10.net.minecraft.block.Block.getIdFromBlock(BlockBridge.legacyBlock(state));
            // what flowed (8, 10) is the still block once it is settled
            if (id != VanillaFlattening.settledKey(key) >> 4) other.add(BuiltInRegistries.BLOCK.getKey(block) + " reads as " + id + ", the table has " + (key >> 4));
        }
        assertTrue(asked > 300, "asked " + asked);
        System.out.println("SHARED " + asked + " blocks asked; other than the table: " + other);
        assertEquals(List.of(), other);
    }
}
