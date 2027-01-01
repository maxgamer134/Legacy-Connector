package org.kylebeep.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.vb1_7_3.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** Beta marked a block to be drawn again at any height without harm; a chunk holder of today throws outside the world, here -64..320. */
class UpdateOutsideWorldB173Test {
    @BeforeAll
    static void boot() {
        GameForTests.living();
    }

    @Test
    void aBlockUpdateOutsideTheWorldSendsNothing() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withServer();
        level.writes = true;
        var world = Allocated.of(World.class);
        Allocated.set(world, World.class, "mcc$level", level);
        for (int y : new int[] {-100, -65, 320, 1000}) {
            world.blockUpdateEvent(5, y, 5);
            world.setBlockDirty(5, y, 5);
        }
        assertEquals(List.of(), level.told);
        var inside = new ArrayList<BlockPos>();
        for (int y : new int[] {-64, 70, 319}) {
            world.blockUpdateEvent(5, y, 5);
            inside.add(new BlockPos(5, y, 5));
        }
        assertEquals(inside, level.told);
    }
}
