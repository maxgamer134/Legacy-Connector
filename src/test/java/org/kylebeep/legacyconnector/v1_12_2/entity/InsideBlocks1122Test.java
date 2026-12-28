package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.InsideBlocks1122;

/** {@code onInsideBlock}: asked for each block an entity stands in, by the host's check and by the old one a mod calls. */
class InsideBlocks1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    @Test
    void theHostsAskTheMod() throws ReflectiveOperationException {
        for (var type : new Class<?>[] {EntityHost1122.class, MobHost1122.class, ItemHost1122.class, ProjectileHost1122.class}) {
            var host = (net.minecraft.world.entity.Entity) org.kylebeep.legacyconnector.Allocated.of(type);
            var legacy = new InsideBlocks1122(host);
            org.kylebeep.legacyconnector.Allocated.set(host, type, "legacy", legacy);
            var asked = type.getDeclaredMethod("onInsideBlock", BlockState.class);
            asked.setAccessible(true);
            asked.invoke(host, Blocks.STONE.defaultBlockState());
            assertEquals(1, legacy.seen.size(), type.getName());
            assertSame(legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE, legacy.seen.get(0).getBlock());
        }
    }

    @Test
    void theOldCheckAsksForEveryBlock() throws ReflectiveOperationException {
        var pig = new Pig(EntityType.PIG, BlocksLevel.of(Map.of(new BlockPos(0, 64, 0), Blocks.STONE.defaultBlockState())));
        pig.setPos(0.5, 64, 0.5);
        var legacy = new InsideBlocks1122(pig);
        legacy.look();
        assertEquals(1, legacy.seen.size());
        assertSame(legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE, legacy.seen.get(0).getBlock());
    }
}
